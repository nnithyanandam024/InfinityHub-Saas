package com.infinityhub.api.pos;

import com.infinityhub.api.common.ApiException;
import com.infinityhub.api.inventory.InventoryService;
import com.infinityhub.api.inventory.ProductEntity;
import com.infinityhub.api.inventory.ProductRepository;
import com.infinityhub.api.inventory.StockLedgerEntity;
import com.infinityhub.api.security.AuthenticatedPrincipal;
import com.infinityhub.api.security.TenantContext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.*;

@Service
public class PosCheckoutService {

    private final PosOrderRepository orderRepository;
    private final InvoiceRepository invoiceRepository;
    private final RegisterShiftRepository shiftRepository;
    private final ProductRepository productRepository;
    private final InventoryService inventoryService;

    public PosCheckoutService(
            PosOrderRepository orderRepository,
            InvoiceRepository invoiceRepository,
            RegisterShiftRepository shiftRepository,
            ProductRepository productRepository,
            InventoryService inventoryService) {
        this.orderRepository = orderRepository;
        this.invoiceRepository = invoiceRepository;
        this.shiftRepository = shiftRepository;
        this.productRepository = productRepository;
        this.inventoryService = inventoryService;
    }

    @Transactional
    public CheckoutResponse checkout(CheckoutRequest req, AuthenticatedPrincipal actor) {
        String tenantId = TenantContext.requireTenantId();
        String clientUuid = (req.clientUuid() != null && !req.clientUuid().isBlank())
                ? req.clientUuid().trim()
                : UUID.randomUUID().toString();

        // Idempotency guard for retried offline POS bills
        Optional<PosOrderEntity> existingOrder = orderRepository.findByClientUuidAndTenantId(clientUuid, tenantId);
        if (existingOrder.isPresent()) {
            PosOrderEntity existing = existingOrder.get();
            InvoiceEntity inv = invoiceRepository.findByOrderId(existing.getId())
                    .orElseThrow(() -> new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Missing invoice for order"));
            return new CheckoutResponse(existing, inv, true);
        }

        if (req.items() == null || req.items().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cart cannot be empty");
        }
        if (req.payments() == null || req.payments().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "At least one payment record is required");
        }

        PosOrderEntity order = new PosOrderEntity();
        order.setId("ord-" + UUID.randomUUID().toString().substring(0, 8));
        order.setTenantId(tenantId);
        order.setClientUuid(clientUuid);
        String seq = String.valueOf(System.currentTimeMillis()).substring(7);
        order.setOrderNumber("ORD-" + seq);
        order.setInvoiceNumber("INV-" + seq);
        order.setCashierId(actor.userId());
        order.setCashierName(actor.name());
        order.setCustomerName(req.customerName() != null && !req.customerName().isBlank()
                ? req.customerName().trim() : "Walk-in Customer");
        order.setCustomerPhone(req.customerPhone());
        order.setNotes(req.notes());

        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal totalDiscount = req.billDiscount() != null ? req.billDiscount().max(BigDecimal.ZERO) : BigDecimal.ZERO;
        BigDecimal totalTax = BigDecimal.ZERO;

        List<PosOrderItemEntity> orderItems = new ArrayList<>();
        for (CheckoutItemRequest line : req.items()) {
            if (line.quantity() <= 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Quantity must be positive");
            }
            ProductEntity product = productRepository.findById(line.productId())
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Product not found: " + line.productId()));

            BigDecimal unitPrice = line.unitPrice() != null ? line.unitPrice() : product.getSellingPrice();
            BigDecimal lineGross = unitPrice.multiply(BigDecimal.valueOf(line.quantity()));
            BigDecimal lineDiscount = line.discountAmount() != null ? line.discountAmount().max(BigDecimal.ZERO) : BigDecimal.ZERO;
            BigDecimal lineTaxable = lineGross.subtract(lineDiscount).max(BigDecimal.ZERO);
            BigDecimal taxRate = product.getTaxRate() != null ? product.getTaxRate() : new BigDecimal("5.00");
            BigDecimal lineTax = lineTaxable.multiply(taxRate)
                    .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
            BigDecimal lineTotal = lineTaxable.add(lineTax);

            subtotal = subtotal.add(lineGross);
            totalDiscount = totalDiscount.add(lineDiscount);
            totalTax = totalTax.add(lineTax);

            PosOrderItemEntity itemEntity = new PosOrderItemEntity();
            itemEntity.setId("oi-" + UUID.randomUUID().toString().substring(0, 8));
            itemEntity.setTenantId(tenantId);
            itemEntity.setOrder(order);
            itemEntity.setProductId(product.getId());
            itemEntity.setProductName(product.getName());
            itemEntity.setSku(product.getSku());
            itemEntity.setUnitPrice(unitPrice);
            itemEntity.setQuantity(line.quantity());
            itemEntity.setDiscountAmount(lineDiscount);
            itemEntity.setTaxRate(taxRate);
            itemEntity.setTaxAmount(lineTax);
            itemEntity.setLineTotal(lineTotal);
            orderItems.add(itemEntity);

            // Optimistically locked stock deduction + immutable stock_ledger audit row
            inventoryService.applyStockDelta(
                    product.getId(),
                    -line.quantity(),
                    StockLedgerEntity.MovementType.SALE_OUT,
                    "POS Sale " + order.getInvoiceNumber(),
                    order.getId(),
                    actor.userId(),
                    actor.name()
            );
        }

        BigDecimal taxableAmount = subtotal.subtract(totalDiscount).max(BigDecimal.ZERO);
        BigDecimal cgst = totalTax.divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);
        BigDecimal sgst = totalTax.subtract(cgst);
        BigDecimal rawTotal = taxableAmount.add(totalTax);
        BigDecimal grandTotal = rawTotal.setScale(0, RoundingMode.HALF_UP);
        BigDecimal roundOff = grandTotal.subtract(rawTotal);

        BigDecimal totalPaid = BigDecimal.ZERO;
        List<PaymentEntity> paymentEntities = new ArrayList<>();
        for (PaymentRequest p : req.payments()) {
            if (p.amount() == null || p.amount().compareTo(BigDecimal.ZERO) <= 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Payment amount must be positive");
            }
            PaymentEntity.PaymentMethod method = parsePaymentMethod(p.method());
            totalPaid = totalPaid.add(p.amount());

            PaymentEntity pe = new PaymentEntity();
            pe.setId("pay-" + UUID.randomUUID().toString().substring(0, 8));
            pe.setTenantId(tenantId);
            pe.setOrder(order);
            pe.setPaymentMethod(method);
            pe.setAmount(p.amount());
            pe.setReferenceNumber(p.referenceNumber());
            paymentEntities.add(pe);
        }

        if (totalPaid.compareTo(grandTotal) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Total paid (" + totalPaid + ") is less than grand total (" + grandTotal + ")");
        }

        RegisterShiftEntity openShift = shiftRepository.findFirstByStatusOrderByStartTimeDesc("open").orElse(null);
        if (openShift != null) {
            order.setShiftId(openShift.getId());
            for (PaymentEntity pe : paymentEntities) {
                switch (pe.getPaymentMethod()) {
                    case CASH -> openShift.setCashSales(openShift.getCashSales().add(pe.getAmount()));
                    case UPI -> openShift.setUpiSales(openShift.getUpiSales().add(pe.getAmount()));
                    case CARD -> openShift.setCardSales(openShift.getCardSales().add(pe.getAmount()));
                    default -> {}
                }
            }
            openShift.setExpectedCashInDrawer(openShift.getStartingFloat().add(openShift.getCashSales()));
            openShift.setTotalTransactions(openShift.getTotalTransactions() + 1);
            shiftRepository.save(openShift);
        }

        order.setItems(orderItems);
        order.setPayments(paymentEntities);
        order.setSubtotal(subtotal.setScale(2, RoundingMode.HALF_UP));
        order.setTotalDiscount(totalDiscount.setScale(2, RoundingMode.HALF_UP));
        order.setTaxableAmount(taxableAmount.setScale(2, RoundingMode.HALF_UP));
        order.setTotalCgst(cgst);
        order.setTotalSgst(sgst);
        order.setTotalTax(totalTax);
        order.setRoundingAdjustment(roundOff);
        order.setGrandTotal(grandTotal);
        order.setTenderedAmount(totalPaid);
        order.setChangeDue(totalPaid.subtract(grandTotal).max(BigDecimal.ZERO));
        orderRepository.save(order);

        InvoiceEntity invoice = new InvoiceEntity();
        invoice.setId("inv-" + UUID.randomUUID().toString().substring(0, 8));
        invoice.setTenantId(tenantId);
        invoice.setOrderId(order.getId());
        invoice.setClientUuid(clientUuid);
        invoice.setInvoiceNumber(order.getInvoiceNumber());
        invoice.setGrandTotal(grandTotal);
        invoice.setStatus("paid");
        invoice.setSignatureHash(computeSignature(tenantId, order.getInvoiceNumber(), grandTotal, clientUuid));
        invoiceRepository.save(invoice);

        return new CheckoutResponse(order, invoice, false);
    }

    @Transactional
    public RegisterShiftEntity openShift(OpenShiftRequest req, AuthenticatedPrincipal actor) {
        shiftRepository.findFirstByStatusOrderByStartTimeDesc("open").ifPresent(existing -> {
            throw new ApiException(HttpStatus.CONFLICT, "A register shift is already open: " + existing.getId());
        });

        RegisterShiftEntity shift = new RegisterShiftEntity();
        shift.setId("shift-" + UUID.randomUUID().toString().substring(0, 8));
        shift.setTenantId(TenantContext.requireTenantId());
        shift.setRegisterId(req.registerId() != null ? req.registerId() : "REG-01");
        shift.setCashierId(actor.userId());
        shift.setCashierName(actor.name());
        shift.setStatus("open");
        BigDecimal floatAmt = req.startingFloat() != null ? req.startingFloat() : BigDecimal.ZERO;
        shift.setStartingFloat(floatAmt);
        shift.setExpectedCashInDrawer(floatAmt);
        shift.setNotes(req.notes());
        return shiftRepository.save(shift);
    }

    @Transactional
    public RegisterShiftEntity closeShift(String shiftId, CloseShiftRequest req) {
        RegisterShiftEntity shift = shiftRepository.findById(shiftId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Shift not found"));
        if ("closed".equalsIgnoreCase(shift.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "Shift is already closed");
        }

        BigDecimal expected = shift.getStartingFloat().add(shift.getCashSales());
        BigDecimal actual = req.actualCashCounted() != null ? req.actualCashCounted() : BigDecimal.ZERO;
        shift.setStatus("closed");
        shift.setExpectedCashInDrawer(expected);
        shift.setActualCashCounted(actual);
        shift.setCashVariance(actual.subtract(expected));
        shift.setEndTime(Instant.now());
        if (req.notes() != null) shift.setNotes(req.notes());
        return shiftRepository.save(shift);
    }

    @Transactional
    public Map<String, Object> voidInvoice(String invoiceId, String reason, AuthenticatedPrincipal manager) {
        InvoiceEntity invoice = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Invoice not found"));
        if ("voided".equalsIgnoreCase(invoice.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "Invoice already voided");
        }

        PosOrderEntity order = orderRepository.findById(invoice.getOrderId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found"));

        for (PosOrderItemEntity item : order.getItems()) {
            inventoryService.applyStockDelta(
                    item.getProductId(),
                    item.getQuantity(),
                    StockLedgerEntity.MovementType.RETURN,
                    "Void " + invoice.getInvoiceNumber() + (reason != null ? ": " + reason : ""),
                    invoice.getId(),
                    manager.userId(),
                    manager.name()
            );
        }

        invoice.setStatus("voided");
        invoiceRepository.save(invoice);
        order.setOrderStatus("voided");
        orderRepository.save(order);

        return Map.of("success", true, "invoiceNumber", invoice.getInvoiceNumber(), "status", "voided");
    }

    private PaymentEntity.PaymentMethod parsePaymentMethod(String method) {
        if (method == null) return PaymentEntity.PaymentMethod.CASH;
        return switch (method.trim().toUpperCase()) {
            case "UPI" -> PaymentEntity.PaymentMethod.UPI;
            case "CARD" -> PaymentEntity.PaymentMethod.CARD;
            case "CUSTOMER_CREDIT", "CREDIT_KHATA" -> PaymentEntity.PaymentMethod.CUSTOMER_CREDIT;
            default -> PaymentEntity.PaymentMethod.CASH;
        };
    }

    private String computeSignature(String tenantId, String invoiceNo, BigDecimal total, String clientUuid) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            String raw = tenantId + "|" + invoiceNo + "|" + total.toPlainString() + "|" + clientUuid;
            return HexFormat.of().formatHex(md.digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            return UUID.randomUUID().toString();
        }
    }

    public record CheckoutItemRequest(String productId, int quantity, BigDecimal unitPrice, BigDecimal discountAmount) {}
    public record PaymentRequest(String method, BigDecimal amount, String referenceNumber) {}
    public record CheckoutRequest(
            String clientUuid,
            String customerName,
            String customerPhone,
            BigDecimal billDiscount,
            List<CheckoutItemRequest> items,
            List<PaymentRequest> payments,
            String notes
    ) {}
    public record CheckoutResponse(PosOrderEntity order, InvoiceEntity invoice, boolean idempotentReplay) {}
    public record OpenShiftRequest(String registerId, BigDecimal startingFloat, String notes) {}
    public record CloseShiftRequest(String shiftId, BigDecimal actualCashCounted, String notes) {}
}
