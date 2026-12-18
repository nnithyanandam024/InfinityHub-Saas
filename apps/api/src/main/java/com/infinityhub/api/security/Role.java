package com.infinityhub.api.security;

public enum Role {
    SUPER_ADMIN,
    TENANT_OWNER,
    MANAGER,
    STAFF;

    public AuthScope scope() {
        return this == SUPER_ADMIN ? AuthScope.platform : AuthScope.tenant;
    }
}
