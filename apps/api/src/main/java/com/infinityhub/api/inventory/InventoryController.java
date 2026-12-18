package com.infinityhub.api.inventory;

import com.infinityhub.api.common.ApiException;
import com.infinityhub.api.platform.TenantEntity;
import com.infinityhub.api.platform.TenantRepository;
import com.infinityhub.api.security.AuthenticatedPrincipal;
import com.infinityhub.api.security.TenantContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/inventory")
public class InventoryController {

    private final InventoryService inventoryService;
    private final CategoryRepository categoryRepository;
    private final SupplierRepository supplierRepository;
    private final PurchaseRepository purchaseRepository;
    private final StockLedgerRepository stockLedgerRepository;
    private final TenantRepository tenantRepository;

    public InventoryController(
            InventoryService inventoryService,
            CategoryRepository categoryRepository,
            SupplierRepository supplierRepository,
            PurchaseRepository purchaseRepository,
            StockLedgerRepository stockLedgerRepository,
            TenantRepository tenantRepository) {
        this.inventoryService = inventoryService;
        this.categoryRepository = categoryRepository;
        this.supplierRepository = supplierRepository;
        this.purchaseRepository = purchaseRepository;
        this.stockLedgerRepository = stockLedgerRepository;
        this.tenantRepository = tenantRepository;
    }

    public record AdjustStockRequest(
            @NotBlank String productId,
            @NotNull Integer newStock,
            String reason
    ) {}

    public record CategoryRequest(@NotBlank String name, String description, String status) {}

    public record SupplierRequest(
            @NotBlank String name,
            @NotBlank String companyName,
            @NotBlank String phone,
            @NotBlank String email,
            String address,
            String taxNumber,
            String status
    ) {}

    @GetMapping("/data")
    @Transactional(readOnly = true)
    public Map<String, Object> getStoreData() {
        String tenantId = TenantContext.requireTenantId();
        TenantEntity tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Tenant not found"));

        return Map.of(
                "tenant", tenant,
                "products", inventoryService.listProducts(),
                "categories", categoryRepository.findAll(),
                "suppliers", supplierRepository.findAll(),
                "purchases", purchaseRepository.findAllByOrderByCreatedAtDesc(),
                "stockMovements", stockLedgerRepository.findAllByOrderByCreatedAtDesc()
        );
    }

    @GetMapping("/products")
    @Transactional(readOnly = true)
    public List<ProductEntity> listProducts() {
        return inventoryService.listProducts();
    }

    @GetMapping("/products/low-stock")
    @Transactional(readOnly = true)
    public List<ProductEntity> lowStockProducts() {
        return inventoryService.listLowStockProducts();
    }

    @PostMapping("/products")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('TENANT_OWNER', 'MANAGER')")
    public ProductEntity createProduct(
            @RequestBody InventoryService.ProductRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return inventoryService.createProduct(request, principal);
    }

    @PutMapping("/products/{id}")
    @PreAuthorize("hasAnyRole('TENANT_OWNER', 'MANAGER')")
    public ProductEntity updateProduct(
            @PathVariable String id,
            @RequestBody InventoryService.ProductRequest request) {
        return inventoryService.updateProduct(id, request);
    }

    @DeleteMapping("/products/{id}")
    @PreAuthorize("hasAnyRole('TENANT_OWNER', 'MANAGER')")
    public Map<String, Object> deleteProduct(@PathVariable String id) {
        inventoryService.deleteProduct(id);
        return Map.of("success", true);
    }

    @GetMapping("/categories")
    @Transactional(readOnly = true)
    public List<CategoryEntity> listCategories() {
        return categoryRepository.findAll();
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('TENANT_OWNER', 'MANAGER')")
    @Transactional
    public CategoryEntity createCategory(@Valid @RequestBody CategoryRequest request) {
        CategoryEntity cat = new CategoryEntity();
        cat.setId("cat-" + UUID.randomUUID().toString().substring(0, 8));
        cat.setTenantId(TenantContext.requireTenantId());
        cat.setName(request.name().trim());
        cat.setDescription(request.description());
        cat.setStatus(request.status() != null ? request.status() : "active");
        return categoryRepository.save(cat);
    }

    @GetMapping("/suppliers")
    @Transactional(readOnly = true)
    public List<SupplierEntity> listSuppliers() {
        return supplierRepository.findAll();
    }

    @PostMapping("/suppliers")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('TENANT_OWNER', 'MANAGER')")
    @Transactional
    public SupplierEntity createSupplier(@Valid @RequestBody SupplierRequest request) {
        SupplierEntity sup = new SupplierEntity();
        sup.setId("sup-" + UUID.randomUUID().toString().substring(0, 8));
        sup.setTenantId(TenantContext.requireTenantId());
        sup.setName(request.name().trim());
        sup.setCompanyName(request.companyName().trim());
        sup.setPhone(request.phone().trim());
        sup.setEmail(request.email().trim());
        sup.setAddress(request.address());
        sup.setTaxNumber(request.taxNumber());
        sup.setStatus(request.status() != null ? request.status() : "active");
        sup.setUpdatedAt(Instant.now());
        return supplierRepository.save(sup);
    }

    @GetMapping("/purchases")
    @Transactional(readOnly = true)
    public List<PurchaseEntity> listPurchases() {
        return purchaseRepository.findAllByOrderByCreatedAtDesc();
    }

    @PostMapping("/purchases")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('TENANT_OWNER', 'MANAGER')")
    public PurchaseEntity createPurchase(
            @RequestBody InventoryService.PurchaseRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return inventoryService.recordPurchase(request, principal);
    }

    @PostMapping("/stock/adjust")
    @PreAuthorize("hasAnyRole('TENANT_OWNER', 'MANAGER')")
    public InventoryService.StockAdjustResult adjustStock(
            @Valid @RequestBody AdjustStockRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return inventoryService.adjustStockToTarget(
                request.productId(),
                request.newStock(),
                request.reason(),
                principal
        );
    }

    @GetMapping("/stock/movements")
    @Transactional(readOnly = true)
    public List<StockLedgerEntity> getStockMovements(
            @RequestParam(required = false) String productId) {
        if (productId != null && !productId.isBlank()) {
            return stockLedgerRepository.findByProductIdOrderByCreatedAtDesc(productId);
        }
        return stockLedgerRepository.findAllByOrderByCreatedAtDesc();
    }

    @GetMapping("/reports/valuation")
    @PreAuthorize("hasAnyRole('TENANT_OWNER', 'MANAGER')")
    public Map<String, Object> valuationReport() {
        return inventoryService.getValuationSummary();
    }
}
