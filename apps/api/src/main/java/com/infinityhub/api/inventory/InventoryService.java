package com.infinityhub.api.inventory;

import com.infinityhub.api.common.ApiException;
import com.infinityhub.api.security.AuthenticatedPrincipal;
import com.infinityhub.api.security.TenantContext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

@Service
public class InventoryService {

    private final ProductRepository productRepository;
    private final InventoryRepository inventoryRepository;
    private final CategoryRepository categoryRepository;
    private final SupplierRepository supplierRepository;
    private final PurchaseRepository purchaseRepository;
    private final StockLedgerRepository stockLedgerRepository;

    public InventoryService(
            ProductRepository productRepository,
            InventoryRepository inventoryRepository,
            CategoryRepository categoryRepository,
            SupplierRepository supplierRepository,
            PurchaseRepository purchaseRepository,
            StockLedgerRepository stockLedgerRepository) {
        this.productRepository = productRepository;
        this.inventoryRepository = inventoryRepository;
        this.categoryRepository = categoryRepository;
        this.supplierRepository = supplierRepository;
        this.purchaseRepository = purchaseRepository;
        this.stockLedgerRepository = stockLedgerRepository;
    }

    @Transactional(readOnly = true)
    public List<ProductEntity> listProducts() {
        return productRepository.findAll();
    }

    @Transactional(readOnly = true)
    public List<ProductEntity> listLowStockProducts() {
        return productRepository.findAll().stream()
                .filter(p -> p.getStockQuantity() <= p.getMinimumStock())
                .toList();
    }

    @Transactional
    public ProductEntity createProduct(ProductRequest req, AuthenticatedPrincipal actor) {
        String tenantId = TenantContext.requireTenantId();
        if (productRepository.findBySkuAndTenantId(req.sku().trim(), tenantId).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "SKU already exists for this tenant: " + req.sku());
        }

        CategoryEntity category = categoryRepository.findById(req.categoryId()).orElse(null);

        ProductEntity product = new ProductEntity();
        product.setId("prod-" + UUID.randomUUID().toString().substring(0, 8));
        product.setTenantId(tenantId);
        product.setName(req.name().trim());
        product.setSku(req.sku().trim());
        product.setBarcode(req.barcode() != null && !req.barcode().isBlank() ? req.barcode().trim() : req.sku().trim());
        product.setHsnCode(req.hsnCode());
        product.setCategoryId(req.categoryId());
        product.setCategoryName(category != null ? category.getName() : req.categoryName());
        product.setDescription(req.description());
        product.setCostPrice(req.costPrice() != null ? req.costPrice() : BigDecimal.ZERO);
        product.setSellingPrice(req.sellingPrice() != null ? req.sellingPrice() : BigDecimal.ZERO);
        product.setMrp(req.mrp() != null ? req.mrp() : product.getSellingPrice());
        product.setTaxRate(req.taxRate() != null ? req.taxRate() : new BigDecimal("5.00"));
        int opening = req.stockQuantity() != null ? Math.max(0, req.stockQuantity()) : 0;
        product.setStockQuantity(opening);
        product.setMinimumStock(req.minimumStock() != null ? req.minimumStock() : 5);
        product.setUnit(req.unit() != null && !req.unit().isBlank() ? req.unit() : "pcs");
        product.setImagePath(req.imagePath());
        product.setStatus(req.status() != null ? req.status() : "active");
        productRepository.save(product);

        InventoryEntity inv = new InventoryEntity();
        inv.setId("inv-" + UUID.randomUUID().toString().substring(0, 8));
        inv.setTenantId(tenantId);
        inv.setProductId(product.getId());
        inv.setWarehouseCode("MAIN");
        inv.setOnHandQuantity(opening);
        inv.setReorderThreshold(product.getMinimumStock());
        inventoryRepository.save(inv);

        if (opening > 0) {
            appendLedger(product, StockLedgerEntity.MovementType.ADJUSTMENT,
                    opening, 0, opening, "Opening stock", product.getId(), actor);
        }

        return product;
    }

    @Transactional
    public ProductEntity updateProduct(String productId, ProductRequest req) {
        ProductEntity product = productRepository.findById(productId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Product not found"));

        if (req.name() != null) product.setName(req.name().trim());
        if (req.sku() != null) product.setSku(req.sku().trim());
        if (req.barcode() != null) product.setBarcode(req.barcode().trim());
        if (req.hsnCode() != null) product.setHsnCode(req.hsnCode());
        if (req.categoryId() != null) {
            product.setCategoryId(req.categoryId());
            categoryRepository.findById(req.categoryId())
                    .ifPresent(cat -> product.setCategoryName(cat.getName()));
        }
        if (req.description() != null) product.setDescription(req.description());
        if (req.costPrice() != null) product.setCostPrice(req.costPrice());
        if (req.sellingPrice() != null) product.setSellingPrice(req.sellingPrice());
        if (req.mrp() != null) product.setMrp(req.mrp());
        if (req.taxRate() != null) product.setTaxRate(req.taxRate());
        if (req.minimumStock() != null) product.setMinimumStock(req.minimumStock());
        if (req.unit() != null) product.setUnit(req.unit());
        if (req.imagePath() != null) product.setImagePath(req.imagePath());
        if (req.status() != null) product.setStatus(req.status());
        product.setUpdatedAt(Instant.now());

        return productRepository.save(product);
    }

    @Transactional
    public void deleteProduct(String productId) {
        ProductEntity product = productRepository.findById(productId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Product not found"));
        productRepository.delete(product);
    }

    @Transactional
    public StockAdjustResult adjustStockToTarget(
            String productId,
            int newStock,
            String reason,
            AuthenticatedPrincipal actor) {
        if (newStock < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Stock quantity cannot be negative");
        }
        ProductEntity product = productRepository.findById(productId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Product not found"));

        int previous = product.getStockQuantity();
        int delta = newStock - previous;
        product.setStockQuantity(newStock);
        product.setUpdatedAt(Instant.now());
        productRepository.saveAndFlush(product);

        syncInventoryRow(product, newStock);

        StockLedgerEntity entry = appendLedger(
                product,
                StockLedgerEntity.MovementType.ADJUSTMENT,
                delta,
                previous,
                newStock,
                reason != null && !reason.isBlank() ? reason : "Manual stock adjustment",
                product.getId(),
                actor
        );
        return new StockAdjustResult(product, entry);
    }

    /**
     * Optimistically-locked stock delta mutation used by purchases, POS sales, and returns.
     */
    @Transactional
    public StockLedgerEntity applyStockDelta(
            String productId,
            int quantityDelta,
            StockLedgerEntity.MovementType movementType,
            String reason,
            String referenceId,
            String actorId,
            String actorName) {
        ProductEntity product = productRepository.findById(productId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Product not found: " + productId));

        int previous = product.getStockQuantity();
        int next = previous + quantityDelta;
        if (next < 0) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Insufficient stock for " + product.getName() + " (available: " + previous + ")");
        }

        product.setStockQuantity(next);
        product.setUpdatedAt(Instant.now());
        productRepository.saveAndFlush(product);

        syncInventoryRow(product, next);

        return saveLedgerRow(product, movementType, quantityDelta, previous, next,
                reason, referenceId, actorId, actorName);
    }

    @Transactional
    public PurchaseEntity recordPurchase(PurchaseRequest req, AuthenticatedPrincipal actor) {
        String tenantId = TenantContext.requireTenantId();
        SupplierEntity supplier = supplierRepository.findById(req.supplierId())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Supplier not found"));

        PurchaseEntity purchase = new PurchaseEntity();
        purchase.setId("pur-" + UUID.randomUUID().toString().substring(0, 8));
        purchase.setTenantId(tenantId);
        purchase.setInvoiceNumber(req.invoiceNumber() != null && !req.invoiceNumber().isBlank()
                ? req.invoiceNumber().trim()
                : "PO-" + System.currentTimeMillis());
        purchase.setSupplierId(supplier.getId());
        purchase.setSupplierName(supplier.getCompanyName());
        purchase.setDiscount(req.discount() != null ? req.discount() : BigDecimal.ZERO);
        purchase.setTax(req.tax() != null ? req.tax() : BigDecimal.ZERO);
        purchase.setNotes(req.notes());
        purchase.setStatus("completed");

        BigDecimal subtotal = BigDecimal.ZERO;
        List<PurchaseItemEntity> itemEntities = new ArrayList<>();

        for (PurchaseItemRequest itemReq : req.items()) {
            ProductEntity product = productRepository.findById(itemReq.productId())
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST,
                            "Product not found: " + itemReq.productId()));

            BigDecimal lineCost = itemReq.unitCost().multiply(BigDecimal.valueOf(itemReq.quantity()));
            subtotal = subtotal.add(lineCost);

            PurchaseItemEntity item = new PurchaseItemEntity();
            item.setId("pi-" + UUID.randomUUID().toString().substring(0, 8));
            item.setTenantId(tenantId);
            item.setPurchase(purchase);
            item.setProductId(product.getId());
            item.setProductName(product.getName());
            item.setSku(product.getSku());
            item.setQuantity(itemReq.quantity());
            item.setUnitCost(itemReq.unitCost());
            item.setTotalCost(lineCost);
            itemEntities.add(item);

            applyStockDelta(
                    product.getId(),
                    itemReq.quantity(),
                    StockLedgerEntity.MovementType.PURCHASE_IN,
                    "Purchase " + purchase.getInvoiceNumber(),
                    purchase.getId(),
                    actor.userId(),
                    actor.name()
            );
        }

        purchase.setItems(itemEntities);
        purchase.setSubtotal(subtotal);
        purchase.setTotalAmount(subtotal.add(purchase.getTax()).subtract(purchase.getDiscount()));
        return purchaseRepository.save(purchase);
    }

    @Transactional
    public CategoryEntity updateCategory(String categoryId, String name, String description, String status) {
        CategoryEntity cat = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Category not found"));
        if (name != null && !name.isBlank()) cat.setName(name.trim());
        if (description != null) cat.setDescription(description);
        if (status != null && !status.isBlank()) cat.setStatus(status.trim());
        cat.setUpdatedAt(Instant.now());
        return categoryRepository.save(cat);
    }

    @Transactional
    public void deleteCategory(String categoryId) {
        CategoryEntity cat = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Category not found"));
        categoryRepository.delete(cat);
    }

    @Transactional
    public SupplierEntity updateSupplier(
            String supplierId,
            String name,
            String companyName,
            String phone,
            String email,
            String address,
            String taxNumber,
            String status) {
        SupplierEntity sup = supplierRepository.findById(supplierId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Supplier not found"));
        if (name != null && !name.isBlank()) sup.setName(name.trim());
        if (companyName != null && !companyName.isBlank()) sup.setCompanyName(companyName.trim());
        if (phone != null && !phone.isBlank()) sup.setPhone(phone.trim());
        if (email != null && !email.isBlank()) sup.setEmail(email.trim());
        if (address != null) sup.setAddress(address);
        if (taxNumber != null) sup.setTaxNumber(taxNumber);
        if (status != null && !status.isBlank()) sup.setStatus(status.trim());
        sup.setUpdatedAt(Instant.now());
        return supplierRepository.save(sup);
    }

    @Transactional
    public void deleteSupplier(String supplierId) {
        SupplierEntity sup = supplierRepository.findById(supplierId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Supplier not found"));
        supplierRepository.delete(sup);
    }

    @Transactional
    public void deletePurchase(String purchaseId, AuthenticatedPrincipal actor) {
        PurchaseEntity purchase = purchaseRepository.findById(purchaseId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Purchase not found"));
        for (PurchaseItemEntity item : purchase.getItems()) {
            applyStockDelta(
                    item.getProductId(),
                    -item.getQuantity(),
                    StockLedgerEntity.MovementType.ADJUSTMENT,
                    "Reversed deleted purchase " + purchase.getInvoiceNumber(),
                    purchase.getId(),
                    actor.userId(),
                    actor.name()
            );
        }
        purchaseRepository.delete(purchase);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getValuationSummary() {
        List<ProductEntity> products = productRepository.findAll();
        BigDecimal costValue = BigDecimal.ZERO;
        BigDecimal retailValue = BigDecimal.ZERO;
        int totalUnits = 0;
        long lowStockCount = 0;

        for (ProductEntity p : products) {
            BigDecimal qty = BigDecimal.valueOf(p.getStockQuantity());
            costValue = costValue.add(p.getCostPrice().multiply(qty));
            retailValue = retailValue.add(p.getSellingPrice().multiply(qty));
            totalUnits += p.getStockQuantity();
            if (p.getStockQuantity() <= p.getMinimumStock()) {
                lowStockCount++;
            }
        }

        return Map.of(
                "totalSkus", products.size(),
                "totalUnits", totalUnits,
                "lowStockCount", lowStockCount,
                "totalCostValuation", costValue,
                "totalRetailValuation", retailValue,
                "projectedProfit", retailValue.subtract(costValue)
        );
    }

    private void syncInventoryRow(ProductEntity product, int qty) {
        inventoryRepository.findByProductIdAndWarehouseCode(product.getId(), "MAIN")
                .ifPresentOrElse(inv -> {
                    inv.setOnHandQuantity(qty);
                    inv.setUpdatedAt(Instant.now());
                    inventoryRepository.saveAndFlush(inv);
                }, () -> {
                    InventoryEntity inv = new InventoryEntity();
                    inv.setId("inv-" + UUID.randomUUID().toString().substring(0, 8));
                    inv.setTenantId(product.getTenantId());
                    inv.setProductId(product.getId());
                    inv.setWarehouseCode("MAIN");
                    inv.setOnHandQuantity(qty);
                    inv.setReorderThreshold(product.getMinimumStock());
                    inventoryRepository.saveAndFlush(inv);
                });
    }

    private StockLedgerEntity appendLedger(
            ProductEntity product,
            StockLedgerEntity.MovementType type,
            int delta,
            int prev,
            int next,
            String reason,
            String refId,
            AuthenticatedPrincipal actor) {
        return saveLedgerRow(product, type, delta, prev, next, reason, refId, actor.userId(), actor.name());
    }

    private StockLedgerEntity saveLedgerRow(
            ProductEntity product,
            StockLedgerEntity.MovementType type,
            int delta,
            int prev,
            int next,
            String reason,
            String refId,
            String actorId,
            String actorName) {
        StockLedgerEntity entry = new StockLedgerEntity();
        entry.setId("led-" + UUID.randomUUID().toString().substring(0, 10));
        entry.setTenantId(product.getTenantId());
        entry.setProductId(product.getId());
        entry.setProductName(product.getName());
        entry.setMovementType(type);
        entry.setQuantityChange(delta);
        entry.setPreviousQuantity(prev);
        entry.setNewQuantity(next);
        entry.setReason(reason);
        entry.setReferenceId(refId);
        entry.setPerformedByUserId(actorId);
        entry.setPerformedByUserName(actorName);
        return stockLedgerRepository.save(entry);
    }

    public record ProductRequest(
            String name,
            String sku,
            String barcode,
            String hsnCode,
            String categoryId,
            String categoryName,
            String description,
            BigDecimal costPrice,
            BigDecimal sellingPrice,
            BigDecimal mrp,
            BigDecimal taxRate,
            Integer stockQuantity,
            Integer minimumStock,
            String unit,
            String imagePath,
            String status
    ) {}

    public record PurchaseItemRequest(String productId, int quantity, BigDecimal unitCost) {}

    public record PurchaseRequest(
            String invoiceNumber,
            String supplierId,
            BigDecimal tax,
            BigDecimal discount,
            String notes,
            List<PurchaseItemRequest> items
    ) {}

    public record StockAdjustResult(ProductEntity product, StockLedgerEntity movement) {}
}
