package com.infinityhub.api.auth;

import com.infinityhub.api.common.ApiException;
import com.infinityhub.api.platform.TenantEntity;
import com.infinityhub.api.platform.TenantRepository;
import com.infinityhub.api.security.AuthenticatedPrincipal;
import com.infinityhub.api.security.AuthScope;
import com.infinityhub.api.security.JwtService;
import com.infinityhub.api.security.Role;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final UserRepository userRepository;
    private final TenantRepository tenantRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;

    public AuthController(
            UserRepository userRepository,
            TenantRepository tenantRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            RefreshTokenService refreshTokenService) {
        this.userRepository = userRepository;
        this.tenantRepository = tenantRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
    }

    public record LoginRequest(@NotBlank @Email String email, @NotBlank String password) {}
    public record RefreshRequest(@NotBlank String refreshToken) {}
    public record LogoutRequest(String refreshToken) {}
    public record ChangePasswordRequest(@NotBlank String currentPassword, @NotBlank String newPassword) {}

    public record UserDto(
            String id,
            String tenantId,
            String tenantName,
            AuthScope scope,
            String name,
            String email,
            Role role,
            String status,
            String avatarUrl,
            List<String> permissions
    ) {}

    public record AuthResponse(
            String accessToken,
            String refreshToken,
            String tokenType,
            long expiresInMs,
            UserDto user
    ) {}

    @PostMapping("/login")
    @Transactional
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        UserEntity user = userRepository.findByEmailIgnoreCase(request.email().trim())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));

        if (!"active".equalsIgnoreCase(user.getStatus())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "User account is " + user.getStatus());
        }

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }

        String tenantName = null;
        if (user.getTenantId() != null) {
            TenantEntity tenant = tenantRepository.findById(user.getTenantId())
                    .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Tenant not found"));
            if ("suspended".equalsIgnoreCase(tenant.getStatus())
                    || "canceled".equalsIgnoreCase(tenant.getStatus())) {
                throw new ApiException(HttpStatus.LOCKED,
                        "Account is " + tenant.getStatus() + ". Please contact platform support.");
            }
            tenantName = tenant.getName();
        }

        user.setLastLoginAt(Instant.now());
        userRepository.save(user);

        String accessToken = jwtService.generateAccessToken(user);
        String refreshToken = refreshTokenService.issueNewFamilyToken(user.getId());

        return new AuthResponse(
                accessToken,
                refreshToken,
                "Bearer",
                jwtService.getAccessExpirationMs(),
                toDto(user, tenantName)
        );
    }

    @PostMapping("/refresh")
    @Transactional(noRollbackFor = ApiException.class)
    public AuthResponse refresh(@Valid @RequestBody RefreshRequest request) {
        RefreshTokenService.RotationResult rotated = refreshTokenService.rotate(request.refreshToken());
        UserEntity user = userRepository.findById(rotated.userId())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "User not found"));

        if (!"active".equalsIgnoreCase(user.getStatus())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "User account is " + user.getStatus());
        }

        String tenantName = null;
        if (user.getTenantId() != null) {
            TenantEntity tenant = tenantRepository.findById(user.getTenantId())
                    .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Tenant not found"));
            if ("suspended".equalsIgnoreCase(tenant.getStatus())
                    || "canceled".equalsIgnoreCase(tenant.getStatus())) {
                throw new ApiException(HttpStatus.LOCKED,
                        "Account is " + tenant.getStatus() + ". Please contact platform support.");
            }
            tenantName = tenant.getName();
        }

        String newAccess = jwtService.generateAccessToken(user);
        return new AuthResponse(
                newAccess,
                rotated.newRefreshToken(),
                "Bearer",
                jwtService.getAccessExpirationMs(),
                toDto(user, tenantName)
        );
    }

    @PostMapping("/logout")
    public Map<String, Object> logout(@RequestBody(required = false) LogoutRequest request) {
        if (request != null && request.refreshToken() != null) {
            refreshTokenService.revoke(request.refreshToken());
        }
        return Map.of("success", true);
    }

    @GetMapping("/me")
    public UserDto me(@AuthenticationPrincipal AuthenticatedPrincipal principal) {
        UserEntity user = userRepository.findById(principal.userId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));
        String tenantName = user.getTenantId() != null
                ? tenantRepository.findById(user.getTenantId()).map(TenantEntity::getName).orElse(null)
                : null;
        return toDto(user, tenantName);
    }

    @PostMapping("/change-password")
    @Transactional
    public Map<String, Object> changePassword(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @Valid @RequestBody ChangePasswordRequest request) {
        UserEntity user = userRepository.findById(principal.userId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Current password is incorrect");
        }
        if (request.newPassword().length() < 6) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "New password must be at least 6 characters");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        return Map.of("success", true);
    }

    public static UserDto toDto(UserEntity user, String tenantName) {
        List<String> perms = switch (user.getRole()) {
            case SUPER_ADMIN -> List.of("platform.access", "platform.tenants.view", "platform.tenants.create",
                    "platform.tenants.manage", "platform.plans.manage", "platform.modules.manage",
                    "platform.users.view", "platform.audit.view");
            case TENANT_OWNER -> List.of("dashboard.view", "inventory.products.view", "inventory.products.create",
                    "inventory.products.update", "inventory.products.delete", "inventory.stock.view",
                    "inventory.stock.adjust", "inventory.categories.manage", "inventory.suppliers.manage",
                    "inventory.purchases.view", "inventory.purchases.create", "inventory.reports.view",
                    "settings.business.view", "settings.business.edit", "settings.users.view",
                    "settings.users.manage", "pos.terminal.view", "pos.checkout", "pos.invoices.view",
                    "pos.invoices.void", "pos.returns.create", "pos.shifts.view", "pos.shifts.manage");
            case MANAGER -> List.of("dashboard.view", "inventory.products.view", "inventory.products.create",
                    "inventory.products.update", "inventory.stock.view", "inventory.stock.adjust",
                    "inventory.categories.manage", "inventory.suppliers.manage", "inventory.purchases.view",
                    "inventory.purchases.create", "inventory.reports.view", "pos.terminal.view",
                    "pos.checkout", "pos.invoices.view", "pos.invoices.void", "pos.returns.create",
                    "pos.shifts.view", "pos.shifts.manage");
            case STAFF -> List.of("dashboard.view", "inventory.products.view", "inventory.stock.view",
                    "pos.terminal.view", "pos.checkout", "pos.invoices.view", "pos.shifts.view",
                    "pos.shifts.manage");
        };

        return new UserDto(
                user.getId(),
                user.getTenantId(),
                tenantName,
                user.getScope(),
                user.getName(),
                user.getEmail(),
                user.getRole(),
                user.getStatus(),
                user.getAvatarUrl(),
                perms
        );
    }
}
