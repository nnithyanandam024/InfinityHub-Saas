package com.infinityhub.api.platform;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface TenantModuleSubscriptionRepository extends JpaRepository<TenantModuleSubscriptionEntity, String> {
    List<TenantModuleSubscriptionEntity> findByTenantId(String tenantId);
}
