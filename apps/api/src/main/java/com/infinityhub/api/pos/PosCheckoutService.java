package com.infinityhub.api.pos;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.infinityhub.api.common.ApiException;
import com.infinityhub.api.inventory.InventoryService;
import com.infinityhub.api.inventory.ProductEntity;
import com.infinityhub.api.inventory.ProductRepository;
import com.infinityhub.api.inventory.StockLedgerEntity;
import com.infinityhub.api.platform.TenantEntity;
import com.infinityhub.api.platform.TenantRepository;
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
    private final PosCustomerRepository customerRepository;
    private final CustomerCreditTransactionRepository creditTxRepository;
    private final CashDrawerMovementRepository drawerMovementRepository;
    private final PosReturnRepository returnRepository;
    private final TenantRepository tenantRepository;
    private final ObjectMapper objectMapper;

    public PosCheckoutService(
            PosOrderRepository orderRepository,
            InvoiceRepository invoiceRepository,
            RegisterShiftRepository shiftRepository,
            ProductRepository productRepository,
            InventoryService inventoryService,
            PosCustomerRepository customerRepository,
            CustomerCreditTransactionRepository creditTxRepository,
            CashDrawerMovementRepository drawerMovementRepository,
            PosReturnRepository returnRepository,
            TenantRepository tenantRepository,
            ObjectMapper objectMapper) {
        this.orderRepository = orderRepository;
        this.invoiceRepository = invoiceRepository;
        this.shiftRepository = shiftRepository;
        this.productRepository = productRepository;
        this.inventoryService = inventoryService;
        this.customerRepository = customerRepository;
        this.creditTxRepository = creditTxRepository;
        this.drawerMovementRepository = drawerMovementRepository;
        this.returnRepository = returnRepository;
        this.tenantRepository = tenantRepository;
        this.objectMapper = objectMapper;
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
            TenantEntity tenant = tenantRepository.findById(tenantId).orElse(null);
            return new CheckoutResponse(existing, toInvoiceView(inv, existing, tenant), true);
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
        BigDecimal khataCharge = BigDecimal.ZERO;
        for (PaymentEntity pe : paymentEntities) {
            if (pe.getPaymentMethod() == PaymentEntity.PaymentMethod.CUSTOMER_CREDIT) {
                khataCharge = khataCharge.add(pe.getAmount());
            }
        }
        if (openShift != null) {
            order.setShiftId(openShift.getId());
            for (PaymentEntity pe : paymentEntities) {
                switch (pe.getPaymentMethod()) {
                    case CASH -> openShift.setCashSales(openShift.getCashSales().add(pe.getAmount()));
                    case UPI -> openShift.setUpiSales(openShift.getUpiSales().add(pe.getAmount()));
                    case CARD -> openShift.setCardSales(openShift.getCardSales().add(pe.getAmount()));
                    case CUSTOMER_CREDIT -> openShift.setCreditKhataSales(openShift.getCreditKhataSales().add(pe.getAmount()));
                }
            }
            openShift.setExpectedCashInDrawer(
                    openShift.getStartingFloat()
                            .add(openShift.getCashSales())
                            .add(openShift.getCashIn())
                            .subtract(openShift.getCashOut())
            );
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

        if (khataCharge.compareTo(BigDecimal.ZERO) > 0 && req.customerId() != null && !req.customerId().isBlank()) {
            BigDecimal finalKhata = khataCharge;
            customerRepository.findById(req.customerId()).ifPresent(cust -> {
                cust.setCurrentBalance(cust.getCurrentBalance().add(finalKhata));
                cust.setTotalPurchases(cust.getTotalPurchases().add(grandTotal));
                cust.setUpdatedAt(Instant.now());
                customerRepository.save(cust);

                CustomerCreditTransactionEntity tx = new CustomerCreditTransactionEntity();
                tx.setId("ctx-" + UUID.randomUUID().toString().substring(0, 8));
                tx.setTenantId(tenantId);
                tx.setCustomerId(cust.getId());
                tx.setInvoiceId(invoice.getId());
                tx.setType("credit_sale");
                tx.setAmount(finalKhata);
                tx.setBalanceAfter(cust.getCurrentBalance());
                tx.setPaymentMethod("credit_khata");
                tx.setReference(invoice.getInvoiceNumber());
                creditTxRepository.save(tx);
            });
        }

        TenantEntity tenant = tenantRepository.findById(tenantId).orElse(null);
        return new CheckoutResponse(order, toInvoiceView(invoice, order, tenant), false);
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

        BigDecimal expected = shift.getStartingFloat()
                .add(shift.getCashSales())
                .add(shift.getCashIn())
                .subtract(shift.getCashOut());
        BigDecimal actual = req.actualCashCounted() != null ? req.actualCashCounted() : BigDecimal.ZERO;
        shift.setStatus("closed");
        shift.setExpectedCashInDrawer(expected);
        shift.setActualCashCounted(actual);
        shift.setCashVariance(actual.subtract(expected));
        shift.setEndTime(Instant.now());
        if (req.closedBy() != null) shift.setClosedBy(req.closedBy());
        if (req.notes() != null) shift.setNotes(req.notes());
        return shiftRepository.save(shift);
    }

    @Transactional
    public Map<String, Object> recordDrawerMovement(DrawerMovementRequest req, AuthenticatedPrincipal actor) {
        String tenantId = TenantContext.requireTenantId();
        RegisterShiftEntity shift = shiftRepository.findById(req.shiftId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Shift not found"));
        if (!"open".equalsIgnoreCase(shift.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "Cannot record movement on closed shift");
        }

        String movementType = req.type() != null ? req.type().trim().toLowerCase() : "cash_in";
        BigDecimal amt = req.amount() != null ? req.amount().max(BigDecimal.ZERO) : BigDecimal.ZERO;
        if ("cash_in".equals(movementType)) {
            shift.setCashIn(shift.getCashIn().add(amt));
        } else if ("cash_out".equals(movementType)) {
            shift.setCashOut(shift.getCashOut().add(amt));
        } else if ("drawer_pop_no_sale".equals(movementType)) {
            shift.setNoSaleDrawerPopCount(shift.getNoSaleDrawerPopCount() + 1);
        }
        shift.setExpectedCashInDrawer(
                shift.getStartingFloat()
                        .add(shift.getCashSales())
                        .add(shift.getCashIn())
                        .subtract(shift.getCashOut())
        );
        shiftRepository.save(shift);

        CashDrawerMovementEntity movement = new CashDrawerMovementEntity();
        movement.setId("cdm-" + UUID.randomUUID().toString().substring(0, 8));
        movement.setTenantId(tenantId);
        movement.setShiftId(shift.getId());
        movement.setCashierId(actor.userId());
        movement.setCashierName(req.cashierName() != null && !req.cashierName().isBlank() ? req.cashierName() : actor.name());
        movement.setType(movementType);
        movement.setAmount(amt);
        movement.setReason(req.reason() != null && !req.reason().isBlank() ? req.reason().trim() : movementType);
        movement.setManagerApprovedBy(req.managerApprovedBy());
        drawerMovementRepository.save(movement);

        return Map.of("shift", shift, "movement", movement);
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

        if (order.getShiftId() != null) {
            shiftRepository.findById(order.getShiftId()).ifPresent(shift -> {
                shift.setVoidCount(shift.getVoidCount() + 1);
                shiftRepository.save(shift);
            });
        }

        return Map.of("success", true, "invoiceNumber", invoice.getInvoiceNumber(), "status", "voided");
    }

    @Transactional
    public Map<String, Object> processReturn(String invoiceId, ProcessReturnRequest req, AuthenticatedPrincipal actor) {
        String tenantId = TenantContext.requireTenantId();
        InvoiceEntity invoice = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Invoice not found"));
        if ("voided".equalsIgnoreCase(invoice.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "Cannot return a voided invoice");
        }
        if (req.returnedItems() == null || req.returnedItems().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "At least one returned item is required");
        }

        BigDecimal totalRefund = BigDecimal.ZERO;
        for (ReturnItemRequest item : req.returnedItems()) {
            if (item.quantity() <= 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Return quantity must be positive");
            }
            BigDecimal lineRefund = item.refundAmount() != null
                    ? item.refundAmount()
                    : (item.unitPrice() != null ? item.unitPrice().multiply(BigDecimal.valueOf(item.quantity())) : BigDecimal.ZERO);
            totalRefund = totalRefund.add(lineRefund);

            inventoryService.applyStockDelta(
                    item.productId(),
                    item.quantity(),
                    StockLedgerEntity.MovementType.RETURN,
                    "Sales Return " + invoice.getInvoiceNumber() + (item.reason() != null ? ": " + item.reason() : ""),
                    invoice.getId(),
                    actor.userId(),
                    actor.name()
            );
        }

        String creditNoteNumber = "CN-" + String.valueOf(System.currentTimeMillis()).substring(7);
        PosReturnEntity ret = new PosReturnEntity();
        ret.setId("ret-" + UUID.randomUUID().toString().substring(0, 8));
        ret.setTenantId(tenantId);
        ret.setOriginalInvoiceId(invoice.getId());
        ret.setOriginalInvoiceNumber(invoice.getInvoiceNumber());
        ret.setCreditNoteNumber(creditNoteNumber);
        ret.setCashierId(actor.userId());
        ret.setCashierName(actor.name());
        ret.setManagerApprovedBy(req.managerApprovedBy());
        try {
            ret.setReturnedItemsJson(objectMapper.writeValueAsString(req.returnedItems()));
        } catch (Exception e) {
            ret.setReturnedItemsJson("[]");
        }
        ret.setTotalRefundAmount(totalRefund.setScale(2, RoundingMode.HALF_UP));
        ret.setRefundMethod(req.refundMethod() != null ? req.refundMethod().trim().toLowerCase() : "cash");
        returnRepository.save(ret);

        invoice.setStatus("returned");
        invoiceRepository.save(invoice);

        return Map.of("creditNoteNumber", creditNoteNumber, "posReturn", ret);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listInvoiceViews(String search) {
        String tenantId = TenantContext.requireTenantId();
        TenantEntity tenant = tenantRepository.findById(tenantId).orElse(null);
        List<InvoiceEntity> invoices = invoiceRepository.findAllByOrderByIssuedAtDesc();
        Map<String, PosOrderEntity> orderMap = new HashMap<>();
        orderRepository.findAllByOrderByCreatedAtDesc().forEach(o -> orderMap.put(o.getId(), o));

        String q = search != null ? search.trim().toLowerCase() : "";
        return invoices.stream()
                .map(inv -> toInvoiceView(inv, orderMap.get(inv.getOrderId()), tenant))
                .filter(view -> {
                    if (q.isEmpty()) return true;
                    String invNo = String.valueOf(view.get("invoiceNumber")).toLowerCase();
                    String cust = String.valueOf(view.getOrDefault("customerName", "")).toLowerCase();
                    String phone = String.valueOf(view.getOrDefault("customerPhone", "")).toLowerCase();
                    return invNo.contains(q) || cust.contains(q) || phone.contains(q);
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getInvoiceView(String id) {
        String tenantId = TenantContext.requireTenantId();
        TenantEntity tenant = tenantRepository.findById(tenantId).orElse(null);
        InvoiceEntity inv = invoiceRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Invoice not found"));
        PosOrderEntity order = orderRepository.findById(inv.getOrderId()).orElse(null);
        return toInvoiceView(inv, order, tenant);
    }

    @Transactional(readOnly = true)
    public List<PosCustomerEntity> listCustomers() {
        return customerRepository.findAllByOrderByNameAsc();
    }

    @Transactional
    public PosCustomerEntity createCustomer(CreateCustomerRequest req) {
        String tenantId = TenantContext.requireTenantId();
        PosCustomerEntity c = new PosCustomerEntity();
        c.setId("cust-" + UUID.randomUUID().toString().substring(0, 8));
        c.setTenantId(tenantId);
        c.setName(req.name().trim());
        c.setPhone(req.phone().trim());
        c.setEmail(req.email());
        c.setAddress(req.address());
        c.setGstin(req.gstin());
        c.setStateCode(req.stateCode() != null && !req.stateCode().isBlank() ? req.stateCode() : "33");
        c.setCreditLimit(req.creditLimit() != null ? req.creditLimit() : new BigDecimal("15000.00"));
        c.setCurrentBalance(BigDecimal.ZERO);
        c.setTotalPurchases(BigDecimal.ZERO);
        return customerRepository.save(c);
    }

    @Transactional
    public Map<String, Object> recordCustomerPayment(String customerId, CustomerPaymentRequest req) {
        String tenantId = TenantContext.requireTenantId();
        PosCustomerEntity customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Customer not found"));
        BigDecimal amt = req.amount() != null ? req.amount() : BigDecimal.ZERO;
        if (amt.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Payment amount must be positive");
        }
        BigDecimal nextBal = customer.getCurrentBalance().subtract(amt).max(BigDecimal.ZERO);
        customer.setCurrentBalance(nextBal);
        customer.setUpdatedAt(Instant.now());
        customerRepository.save(customer);

        CustomerCreditTransactionEntity tx = new CustomerCreditTransactionEntity();
        tx.setId("ctx-" + UUID.randomUUID().toString().substring(0, 8));
        tx.setTenantId(tenantId);
        tx.setCustomerId(customer.getId());
        tx.setType("payment_received");
        tx.setAmount(amt);
        tx.setBalanceAfter(nextBal);
        tx.setPaymentMethod(req.paymentMethod() != null ? req.paymentMethod() : "cash");
        tx.setReference(req.reference());
        tx.setNotes(req.notes());
        creditTxRepository.save(tx);

        return Map.of("customer", customer, "transaction", tx);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> buildTaxConfig(TenantEntity tenant) {
        Map<String, Object> settings = new HashMap<>();
        if (tenant != null && tenant.getSettingsJson() != null) {
            try {
                settings.putAll(objectMapper.readValue(tenant.getSettingsJson(), new TypeReference<>() {}));
            } catch (Exception ignored) {}
        }
        Map<String, Object> cfg = new LinkedHashMap<>();
        cfg.put("gstin", settings.getOrDefault("gstin", "33AABCI1001M1Z5"));
        cfg.put("pan", settings.getOrDefault("pan", "AABCI1001M"));
        cfg.put("state", settings.getOrDefault("state", "Tamil Nadu"));
        cfg.put("stateCode", settings.getOrDefault("stateCode", "33"));
        cfg.put("legalName", tenant != null ? tenant.getName() + " Pvt Ltd" : "InfinityHub Store");
        cfg.put("tradeName", tenant != null ? tenant.getName() : "InfinityHub Store");
        cfg.put("address", tenant != null && tenant.getAddress() != null ? tenant.getAddress() : "");
        cfg.put("phone", tenant != null ? tenant.getPhone() : "");
        cfg.put("upiId", settings.getOrDefault("upiId", "infinityhub@upi"));
        cfg.put("currency", settings.getOrDefault("currency", "INR"));
        cfg.put("currencySymbol", settings.getOrDefault("currencySymbol", "₹"));
        return cfg;
    }

    public Map<String, Object> toInvoiceView(InvoiceEntity inv, PosOrderEntity order, TenantEntity tenant) {
        Map<String, Object> taxCfg = buildTaxConfig(tenant);
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("id", inv.getId());
        view.put("invoiceNumber", inv.getInvoiceNumber());
        view.put("orderId", inv.getOrderId());
        view.put("clientUuid", inv.getClientUuid());
        view.put("tenantId", inv.getTenantId());
        view.put("tenantName", taxCfg.get("tradeName"));
        view.put("tenantAddress", taxCfg.get("address"));
        view.put("tenantGstin", taxCfg.get("gstin"));
        view.put("tenantState", taxCfg.get("state"));
        view.put("tenantStateCode", taxCfg.get("stateCode"));
        view.put("customerName", order != null ? order.getCustomerName() : "Walk-in Customer");
        view.put("customerPhone", order != null ? order.getCustomerPhone() : null);
        view.put("invoiceDate", inv.getIssuedAt());
        view.put("issuedAt", inv.getIssuedAt());
        view.put("createdAt", inv.getIssuedAt());
        view.put("status", inv.getStatus());
        view.put("signatureHash", inv.getSignatureHash());
        view.put("isInterState", false);

        List<Map<String, Object>> itemsList = new ArrayList<>();
        List<Map<String, Object>> paymentsList = new ArrayList<>();
        if (order != null) {
            for (PosOrderItemEntity oi : order.getItems()) {
                BigDecimal halfRate = oi.getTaxRate().divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);
                BigDecimal halfTax = oi.getTaxAmount().divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);
                BigDecimal lineTaxable = oi.getLineTotal().subtract(oi.getTaxAmount()).max(BigDecimal.ZERO);
                Map<String, Object> itemMap = new LinkedHashMap<>();
                itemMap.put("productId", oi.getProductId());
                itemMap.put("productName", oi.getProductName());
                itemMap.put("sku", oi.getSku());
                itemMap.put("unitPrice", oi.getUnitPrice());
                itemMap.put("quantity", oi.getQuantity());
                itemMap.put("unit", "pcs");
                itemMap.put("discountPercent", 0);
                itemMap.put("discountAmount", oi.getDiscountAmount());
                itemMap.put("taxRate", oi.getTaxRate());
                itemMap.put("cgstRate", halfRate);
                itemMap.put("cgstAmount", halfTax);
                itemMap.put("sgstRate", halfRate);
                itemMap.put("sgstAmount", oi.getTaxAmount().subtract(halfTax));
                itemMap.put("igstRate", BigDecimal.ZERO);
                itemMap.put("igstAmount", BigDecimal.ZERO);
                itemMap.put("taxableAmount", lineTaxable);
                itemMap.put("total", oi.getLineTotal());
                itemsList.add(itemMap);
            }
            for (PaymentEntity pe : order.getPayments()) {
                Map<String, Object> pm = new LinkedHashMap<>();
                pm.put("method", pe.getPaymentMethod().name().toLowerCase());
                pm.put("amount", pe.getAmount());
                pm.put("referenceId", pe.getReferenceNumber());
                paymentsList.add(pm);
            }
        }
        view.put("items", itemsList);
        view.put("hsnSummary", List.of());
        view.put("subtotal", order != null ? order.getSubtotal() : inv.getGrandTotal());
        view.put("totalDiscount", order != null ? order.getTotalDiscount() : BigDecimal.ZERO);
        view.put("taxableAmount", order != null ? order.getTaxableAmount() : inv.getGrandTotal());
        view.put("totalCgst", order != null ? order.getTotalCgst() : BigDecimal.ZERO);
        view.put("totalSgst", order != null ? order.getTotalSgst() : BigDecimal.ZERO);
        view.put("totalIgst", BigDecimal.ZERO);
        view.put("totalTax", order != null ? order.getTotalTax() : BigDecimal.ZERO);
        view.put("roundingAdjustment", order != null ? order.getRoundingAdjustment() : BigDecimal.ZERO);
        view.put("grandTotal", inv.getGrandTotal());
        view.put("grandTotalInWords", "INR " + inv.getGrandTotal().toPlainString() + " Only");
        view.put("payments", paymentsList);
        view.put("qrPayload", "upi://pay?pa=" + taxCfg.get("upiId") + "&am=" + inv.getGrandTotal().toPlainString() + "&tn=" + inv.getInvoiceNumber());
        return view;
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
            String customerId,
            String customerName,
            String customerPhone,
            BigDecimal billDiscount,
            List<CheckoutItemRequest> items,
            List<PaymentRequest> payments,
            String notes
    ) {}
    public record CheckoutResponse(PosOrderEntity order, Map<String, Object> invoice, boolean idempotentReplay) {}
    public record OpenShiftRequest(String registerId, BigDecimal startingFloat, String notes) {}
    public record CloseShiftRequest(String shiftId, BigDecimal actualCashCounted, String closedBy, String notes) {}
    public record DrawerMovementRequest(String shiftId, String cashierId, String cashierName, String type, BigDecimal amount, String reason, String managerApprovedBy) {}
    public record ReturnItemRequest(String productId, String productName, int quantity, BigDecimal unitPrice, BigDecimal taxRate, BigDecimal refundAmount, String reason) {}
    public record ProcessReturnRequest(List<ReturnItemRequest> returnedItems, String refundMethod, String managerApprovedBy, String cashierId, String cashierName) {}
    public record CreateCustomerRequest(String name, String phone, String email, String address, String gstin, String stateCode, BigDecimal creditLimit) {}
    public record CustomerPaymentRequest(BigDecimal amount, String paymentMethod, String reference, String notes) {}
}
