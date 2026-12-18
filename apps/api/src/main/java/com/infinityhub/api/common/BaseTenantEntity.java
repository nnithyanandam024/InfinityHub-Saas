package com.infinityhub.api.common;

import com.infinityhub.api.security.TenantContext;
import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.FilterDef;
import org.hibernate.annotations.ParamDef;

/**
 * Base mapped superclass for all tenant-scoped database entities.
 * Automatically enforces Hibernate tenant filtering and tenant ownership invariants.
 */
@MappedSuperclass
@FilterDef(name = "tenantFilter", parameters = @ParamDef(name = "tenantId", type = String.class))
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
public abstract class BaseTenantEntity {

    @Column(name = "tenant_id", nullable = false, updatable = false, length = 64)
    private String tenantId;

    public String getTenantId() {
        return tenantId;
    }

    public void setTenantId(String tenantId) {
        this.tenantId = tenantId;
    }

    @PrePersist
    protected void applyTenantOnPersist() {
        String currentTenant = TenantContext.getTenantId();
        if (currentTenant != null) {
            if (this.tenantId != null && !this.tenantId.equals(currentTenant)) {
                throw new ApiException(org.springframework.http.HttpStatus.FORBIDDEN,
                        "Cross-tenant write denied");
            }
            this.tenantId = currentTenant;
        }
        if (this.tenantId == null || this.tenantId.isBlank()) {
            throw new IllegalStateException("tenant_id must be present for tenant-scoped entities");
        }
    }

    @PreUpdate
    protected void verifyTenantOnUpdate() {
        String currentTenant = TenantContext.getTenantId();
        if (currentTenant != null && !currentTenant.equals(this.tenantId)) {
            throw new ApiException(org.springframework.http.HttpStatus.FORBIDDEN,
                    "Cross-tenant modification denied");
        }
    }
}
