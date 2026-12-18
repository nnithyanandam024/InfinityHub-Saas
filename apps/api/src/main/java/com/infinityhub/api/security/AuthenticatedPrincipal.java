package com.infinityhub.api.security;

public record AuthenticatedPrincipal(
        String userId,
        String email,
        String name,
        Role role,
        AuthScope scope,
        String tenantId
) {
    public boolean isPlatformScope() {
        return scope == AuthScope.platform && role == Role.SUPER_ADMIN;
    }

    public boolean isTenantScope() {
        return scope == AuthScope.tenant && tenantId != null && !tenantId.isBlank();
    }
}
