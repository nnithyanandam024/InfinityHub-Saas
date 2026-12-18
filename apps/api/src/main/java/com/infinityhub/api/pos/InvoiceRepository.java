package com.infinityhub.api.pos;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface InvoiceRepository extends JpaRepository<InvoiceEntity, String> {
    Optional<InvoiceEntity> findByClientUuidAndTenantId(String clientUuid, String tenantId);
    Optional<InvoiceEntity> findByOrderId(String orderId);
    List<InvoiceEntity> findAllByOrderByIssuedAtDesc();
}
