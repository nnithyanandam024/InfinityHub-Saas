package com.infinityhub.api.security;

/**
 * Thread-local holder for the authenticated tenant ID extracted from the verified JWT.
 */
public final class TenantContext {
    private static final ThreadLocal<String> CURRENT_TENANT = new ThreadLocal<>();

    private TenantContext() {
    }

    public static void setTenantId(String tenantId) {
        CURRENT_TENANT.set(tenantId);
    }

    public static String getTenantId() {
        return CURRENT_TENANT.get();
    }

    public static String requireTenantId() {
        String id = CURRENT_TENANT.get();
        if (id == null || id.isBlank()) {
            throw new IllegalStateException("Tenant context is required for this operation");
        }
        return id;
    }

    public static void clear() {
        CURRENT_TENANT.remove();
    }
}
