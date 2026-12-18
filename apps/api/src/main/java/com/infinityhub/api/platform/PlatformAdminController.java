package com.infinityhub.api.platform;

import com.infinityhub.api.auth.UserEntity;
import com.infinityhub.api.auth.UserRepository;
import com.infinityhub.api.common.ApiException;
import com.infinityhub.api.security.AuthScope;
import com.infinityhub.api.security.Role;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Platform Scope Controller (SUPER_ADMIN only).
 * Strictly exposes tenant accounts, subscription plans, and module toggles—never customer store inventory or sales.
 */
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class PlatformAdminController {

    private final TenantRepository tenantRepository;
    private final PlanRepository planRepository;
    private final TenantModuleSubscriptionRepository moduleSubscriptionRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public PlatformAdminController(
            TenantRepository tenantRepository,
            PlanRepository planRepository,
            TenantModuleSubscriptionRepository moduleSubscriptionRepository,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder) {
        this.tenantRepository = tenantRepository;
        this.planRepository = planRepository;
        this.moduleSubscriptionRepository = moduleSubscriptionRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public record TenantAdminSummary(
            String id,
            String name,
            String slug,
            String applicationId,
            String applicationName,
            String planId,
            String planName,
            String status,
            String ownerName,
            String email,
            String phone,
            long usersCount,
            int maxUsersQuota,
            int maxProductsQuota,
            List<String> subscribedModules,
            Instant subscriptionExpiresAt,
            Instant createdAt
    ) {}

    public record CreateTenantRequest(
            @NotBlank String name,
            @NotBlank String slug,
            @NotBlank String applicationId,
            @NotBlank String applicationName,
            @NotBlank String planId,
            @NotBlank String ownerName,
            @NotBlank String email,
            @NotBlank String phone,
            String ownerPassword
    ) {}

    public record UpdateTenantStatusRequest(@NotBlank String status) {}
    public record ToggleModuleRequest(@NotBlank String moduleId, boolean enabled) {}

    @GetMapping("/overview")
    public Map<String, Object> overview() {
        List<TenantEntity> tenants = tenantRepository.findAll();
        long activeTenants = tenants.stream().filter(t -> "active".equalsIgnoreCase(t.getStatus())).count();
        long suspendedTenants = tenants.stream().filter(t -> "suspended".equalsIgnoreCase(t.getStatus())).count();
        long totalPlatformUsers = userRepository.count();
        List<PlanEntity> plans = planRepository.findAll();

        return Map.of(
                "totalTenants", tenants.size(),
                "activeTenants", activeTenants,
                "suspendedTenants", suspendedTenants,
                "totalUsers", totalPlatformUsers,
                "plansCount", plans.size()
        );
    }

    @GetMapping("/tenants")
    public List<TenantAdminSummary> listTenants() {
        Map<String, PlanEntity> planMap = new HashMap<>();
        planRepository.findAll().forEach(p -> planMap.put(p.getId(), p));

        return tenantRepository.findAll().stream()
                .map(t -> toSummary(t, planMap.get(t.getPlanId())))
                .toList();
    }

    @GetMapping("/tenants/{id}")
    public TenantAdminSummary getTenant(@PathVariable String id) {
        TenantEntity tenant = tenantRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Tenant not found"));
        PlanEntity plan = planRepository.findById(tenant.getPlanId()).orElse(null);
        return toSummary(tenant, plan);
    }

    @PostMapping("/tenants")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public TenantAdminSummary provisionTenant(@Valid @RequestBody CreateTenantRequest request) {
        if (tenantRepository.findBySlug(request.slug().trim().toLowerCase()).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "Tenant slug already exists");
        }
        PlanEntity plan = planRepository.findById(request.planId())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Invalid plan ID"));

        String tenantId = "tenant-" + UUID.randomUUID().toString().substring(0, 8);
        TenantEntity tenant = new TenantEntity();
        tenant.setId(tenantId);
        tenant.setName(request.name().trim());
        tenant.setSlug(request.slug().trim().toLowerCase());
        tenant.setApplicationId(request.applicationId());
        tenant.setApplicationName(request.applicationName());
        tenant.setPlanId(plan.getId());
        tenant.setPlanName(plan.getName());
        tenant.setStatus("active");
        tenant.setOwnerName(request.ownerName().trim());
        tenant.setEmail(request.email().trim().toLowerCase());
        tenant.setPhone(request.phone().trim());
        tenant.setSubscriptionExpiresAt(Instant.now().plus(365, ChronoUnit.DAYS));
        tenantRepository.save(tenant);

        TenantModuleSubscriptionEntity mod = new TenantModuleSubscriptionEntity();
        mod.setId("sub-" + UUID.randomUUID().toString().substring(0, 8));
        mod.setTenantId(tenantId);
        mod.setModuleId(request.applicationId());
        mod.setStatus("active");
        moduleSubscriptionRepository.save(mod);

        UserEntity owner = new UserEntity();
        owner.setId("usr-" + UUID.randomUUID().toString().substring(0, 8));
        owner.setTenantId(tenantId);
        owner.setScope(AuthScope.tenant);
        owner.setName(request.ownerName().trim());
        owner.setEmail(request.email().trim().toLowerCase());
        String rawPwd = (request.ownerPassword() == null || request.ownerPassword().isBlank())
                ? "password123"
                : request.ownerPassword();
        owner.setPasswordHash(passwordEncoder.encode(rawPwd));
        owner.setRole(Role.TENANT_OWNER);
        owner.setStatus("active");
        userRepository.save(owner);

        return toSummary(tenant, plan);
    }

    @PatchMapping("/tenants/{id}/status")
    @Transactional
    public TenantAdminSummary updateTenantStatus(
            @PathVariable String id,
            @Valid @RequestBody UpdateTenantStatusRequest request) {
        TenantEntity tenant = tenantRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Tenant not found"));

        String normalized = request.status().trim().toLowerCase();
        if (!Set.of("active", "trial", "suspended", "expired", "canceled").contains(normalized)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Unsupported tenant status: " + normalized);
        }
        tenant.setStatus(normalized);
        tenant.setUpdatedAt(Instant.now());
        tenantRepository.save(tenant);

        PlanEntity plan = planRepository.findById(tenant.getPlanId()).orElse(null);
        return toSummary(tenant, plan);
    }

    @PostMapping("/tenants/{id}/modules")
    @Transactional
    public TenantAdminSummary toggleModule(
            @PathVariable String id,
            @Valid @RequestBody ToggleModuleRequest request) {
        TenantEntity tenant = tenantRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Tenant not found"));

        List<TenantModuleSubscriptionEntity> subs = moduleSubscriptionRepository.findByTenantId(id);
        Optional<TenantModuleSubscriptionEntity> existing = subs.stream()
                .filter(s -> s.getModuleId().equalsIgnoreCase(request.moduleId()))
                .findFirst();

        if (request.enabled()) {
            if (existing.isPresent()) {
                existing.get().setStatus("active");
                moduleSubscriptionRepository.save(existing.get());
            } else {
                TenantModuleSubscriptionEntity sub = new TenantModuleSubscriptionEntity();
                sub.setId("sub-" + UUID.randomUUID().toString().substring(0, 8));
                sub.setTenantId(id);
                sub.setModuleId(request.moduleId());
                sub.setStatus("active");
                moduleSubscriptionRepository.save(sub);
            }
        } else {
            existing.ifPresent(sub -> {
                sub.setStatus("inactive");
                moduleSubscriptionRepository.save(sub);
            });
        }

        PlanEntity plan = planRepository.findById(tenant.getPlanId()).orElse(null);
        return toSummary(tenant, plan);
    }

    @GetMapping("/plans")
    public List<PlanEntity> listPlans() {
        return planRepository.findAll();
    }

    private TenantAdminSummary toSummary(TenantEntity t, PlanEntity plan) {
        long usersCount = userRepository.countByTenantId(t.getId());
        List<String> modules = moduleSubscriptionRepository.findByTenantId(t.getId()).stream()
                .filter(m -> "active".equalsIgnoreCase(m.getStatus()))
                .map(TenantModuleSubscriptionEntity::getModuleId)
                .toList();

        return new TenantAdminSummary(
                t.getId(),
                t.getName(),
                t.getSlug(),
                t.getApplicationId(),
                t.getApplicationName(),
                t.getPlanId(),
                t.getPlanName(),
                t.getStatus(),
                t.getOwnerName(),
                t.getEmail(),
                t.getPhone(),
                usersCount,
                plan != null ? plan.getMaxUsersQuota() : 10,
                plan != null ? plan.getMaxProductsQuota() : 5000,
                modules,
                t.getSubscriptionExpiresAt(),
                t.getCreatedAt()
        );
    }
}
