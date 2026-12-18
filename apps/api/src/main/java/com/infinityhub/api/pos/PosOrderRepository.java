package com.infinityhub.api.pos;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface PosOrderRepository extends JpaRepository<PosOrderEntity, String> {
    Optional<PosOrderEntity> findByClientUuidAndTenantId(String clientUuid, String tenantId);
    List<PosOrderEntity> findAllByOrderByCreatedAtDesc();
}
