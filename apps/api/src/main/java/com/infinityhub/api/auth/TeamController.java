package com.infinityhub.api.auth;

import com.infinityhub.api.common.ApiException;
import com.infinityhub.api.security.AuthenticatedPrincipal;
import com.infinityhub.api.security.AuthScope;
import com.infinityhub.api.security.Role;
import com.infinityhub.api.security.TenantContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/team")
public class TeamController {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public TeamController(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public record CreateMemberRequest(
            @NotBlank String name,
            @NotBlank @Email String email,
            @NotBlank String password,
            @NotNull Role role
    ) {}

    public record UpdateMemberRoleRequest(@NotNull Role role, @NotBlank String status) {}

    @GetMapping
    @PreAuthorize("hasAnyRole('TENANT_OWNER', 'MANAGER')")
    public List<AuthController.UserDto> listTeam(@AuthenticationPrincipal AuthenticatedPrincipal principal) {
        String tenantId = TenantContext.requireTenantId();
        return userRepository.findByTenantId(tenantId).stream()
                .map(u -> AuthController.toDto(u, null))
                .toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('TENANT_OWNER')")
    @Transactional
    public AuthController.UserDto createMember(@Valid @RequestBody CreateMemberRequest request) {
        if (request.role() == Role.SUPER_ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Cannot create SUPER_ADMIN inside a tenant");
        }
        String tenantId = TenantContext.requireTenantId();
        if (userRepository.findByEmailIgnoreCase(request.email().trim()).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "Email already exists");
        }

        UserEntity member = new UserEntity();
        member.setId("usr-" + UUID.randomUUID().toString().substring(0, 8));
        member.setTenantId(tenantId);
        member.setScope(AuthScope.tenant);
        member.setName(request.name().trim());
        member.setEmail(request.email().trim().toLowerCase());
        member.setPasswordHash(passwordEncoder.encode(request.password()));
        member.setRole(request.role());
        member.setStatus("active");
        userRepository.save(member);

        return AuthController.toDto(member, null);
    }

    @PatchMapping("/{userId}")
    @PreAuthorize("hasRole('TENANT_OWNER')")
    @Transactional
    public AuthController.UserDto updateMember(
            @PathVariable String userId,
            @Valid @RequestBody UpdateMemberRoleRequest request) {
        if (request.role() == Role.SUPER_ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Cannot elevate user to SUPER_ADMIN");
        }
        String tenantId = TenantContext.requireTenantId();
        UserEntity member = userRepository.findById(userId)
                .filter(u -> tenantId.equals(u.getTenantId()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Team member not found"));

        member.setRole(request.role());
        member.setStatus(request.status().trim().toLowerCase());
        userRepository.save(member);
        return AuthController.toDto(member, null);
    }
}
