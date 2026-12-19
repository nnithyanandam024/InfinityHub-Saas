package com.infinityhub.api.pos;

import com.infinityhub.api.inventory.CategoryRepository;
import com.infinityhub.api.inventory.InventoryService;
import com.infinityhub.api.platform.TenantEntity;
import com.infinityhub.api.platform.TenantRepository;
import com.infinityhub.api.security.AuthenticatedPrincipal;
import com.infinityhub.api.security.TenantContext;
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
    private final PosOrderRepository orderRepository;
    private final InventoryService inventoryService;
    private final CategoryRepository categoryRepository;
    private final TenantRepository tenantRepository;

    public PosController(
            PosCheckoutService checkoutService,
            RegisterShiftRepository shiftRepository,
            PosOrderRepository orderRepository,
            InventoryService inventoryService,
            CategoryRepository categoryRepository,
            TenantRepository tenantRepository) {
        this.checkoutService = checkoutService;
        this.shiftRepository = shiftRepository;
        this.orderRepository = orderRepository;
        this.inventoryService = inventoryService;
        this.categoryRepository = categoryRepository;
        this.tenantRepository = tenantRepository;
    }

    public record VoidInvoiceRequest(String reason) {}

    @GetMapping("/init")
    @Transactional(readOnly = true)
    public Map<String, Object> initPos() {
        String tenantId = TenantContext.requireTenantId();
        TenantEntity tenant = tenantRepository.findById(tenantId).orElse(null);
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("products", inventoryService.listProducts());
        response.put("categories", categoryRepository.findAll());
        response.put("currentShift", shiftRepository.findFirstByStatusOrderByStartTimeDesc("open").orElse(null));
        response.put("recentInvoices", checkoutService.listInvoiceViews(null));
        response.put("customers", checkoutService.listCustomers());
        response.put("taxConfig", checkoutService.buildTaxConfig(tenant));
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
    public List<Map<String, Object>> listInvoices(@RequestParam(required = false) String search) {
        return checkoutService.listInvoiceViews(search);
    }

    @GetMapping("/invoices/{id}")
    @Transactional(readOnly = true)
    public Map<String, Object> getInvoice(@PathVariable String id) {
        return checkoutService.getInvoiceView(id);
    }

    @PostMapping("/invoices/{id}/return")
    @PreAuthorize("hasAnyRole('TENANT_OWNER', 'MANAGER')")
    public Map<String, Object> processReturn(
            @PathVariable String id,
            @RequestBody PosCheckoutService.ProcessReturnRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return checkoutService.processReturn(id, request, principal);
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

    @PostMapping("/shifts/movement")
    public Map<String, Object> recordDrawerMovement(
            @RequestBody PosCheckoutService.DrawerMovementRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return checkoutService.recordDrawerMovement(request, principal);
    }

    @PostMapping("/shifts/close")
    public Map<String, Object> closeShift(@RequestBody PosCheckoutService.CloseShiftRequest request) {
        return Map.of("shift", checkoutService.closeShift(request.shiftId(), request));
    }

    @GetMapping("/customers")
    @Transactional(readOnly = true)
    public List<PosCustomerEntity> listCustomers() {
        return checkoutService.listCustomers();
    }

    @PostMapping("/customers")
    @ResponseStatus(HttpStatus.CREATED)
    public PosCustomerEntity createCustomer(@RequestBody PosCheckoutService.CreateCustomerRequest request) {
        return checkoutService.createCustomer(request);
    }

    @PostMapping("/customers/{id}/payment")
    public Map<String, Object> recordCustomerPayment(
            @PathVariable String id,
            @RequestBody PosCheckoutService.CustomerPaymentRequest request) {
        return checkoutService.recordCustomerPayment(id, request);
    }
}
