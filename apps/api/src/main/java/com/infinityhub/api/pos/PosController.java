package com.infinityhub.api.pos;

import com.infinityhub.api.inventory.CategoryRepository;
import com.infinityhub.api.inventory.InventoryService;
import com.infinityhub.api.security.AuthenticatedPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/pos")
public class PosController {

    private final PosCheckoutService checkoutService;
    private final RegisterShiftRepository shiftRepository;
    private final InvoiceRepository invoiceRepository;
    private final PosOrderRepository orderRepository;
    private final InventoryService inventoryService;
    private final CategoryRepository categoryRepository;

    public PosController(
            PosCheckoutService checkoutService,
            RegisterShiftRepository shiftRepository,
            InvoiceRepository invoiceRepository,
            PosOrderRepository orderRepository,
            InventoryService inventoryService,
            CategoryRepository categoryRepository) {
        this.checkoutService = checkoutService;
        this.shiftRepository = shiftRepository;
        this.invoiceRepository = invoiceRepository;
        this.orderRepository = orderRepository;
        this.inventoryService = inventoryService;
        this.categoryRepository = categoryRepository;
    }

    public record VoidInvoiceRequest(String reason) {}

    @GetMapping("/init")
    @Transactional(readOnly = true)
    public Map<String, Object> initPos() {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("products", inventoryService.listProducts());
        response.put("categories", categoryRepository.findAll());
        response.put("currentShift", shiftRepository.findFirstByStatusOrderByStartTimeDesc("open").orElse(null));
        response.put("recentInvoices", invoiceRepository.findAllByOrderByIssuedAtDesc());
        return response;
    }

    @PostMapping("/checkout")
    public PosCheckoutService.CheckoutResponse checkout(
            @Valid @RequestBody PosCheckoutService.CheckoutRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return checkoutService.checkout(request, principal);
    }

    @GetMapping("/orders")
    @Transactional(readOnly = true)
    public List<PosOrderEntity> listOrders() {
        return orderRepository.findAllByOrderByCreatedAtDesc();
    }

    @GetMapping("/invoices")
    @Transactional(readOnly = true)
    public List<InvoiceEntity> listInvoices() {
        return invoiceRepository.findAllByOrderByIssuedAtDesc();
    }

    @PostMapping("/invoices/{id}/void")
    @PreAuthorize("hasAnyRole('TENANT_OWNER', 'MANAGER')")
    public Map<String, Object> voidInvoice(
            @PathVariable String id,
            @RequestBody(required = false) VoidInvoiceRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return checkoutService.voidInvoice(id, request != null ? request.reason() : null, principal);
    }

    @GetMapping("/shifts")
    @Transactional(readOnly = true)
    public List<RegisterShiftEntity> listShifts() {
        return shiftRepository.findAllByOrderByStartTimeDesc();
    }

    @GetMapping("/shifts/current")
    @Transactional(readOnly = true)
    public Map<String, Object> currentShift() {
        RegisterShiftEntity current = shiftRepository.findFirstByStatusOrderByStartTimeDesc("open").orElse(null);
        return current != null ? Map.of("shift", current) : Map.of();
    }

    @PostMapping("/shifts/open")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> openShift(
            @RequestBody PosCheckoutService.OpenShiftRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return Map.of("shift", checkoutService.openShift(request, principal));
    }

    @PostMapping("/shifts/close")
    public Map<String, Object> closeShift(@RequestBody PosCheckoutService.CloseShiftRequest request) {
        return Map.of("shift", checkoutService.closeShift(request.shiftId(), request));
    }
}
