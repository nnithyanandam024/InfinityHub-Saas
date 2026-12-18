package com.infinityhub.api.inventory;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface PurchaseRepository extends JpaRepository<PurchaseEntity, String> {
    List<PurchaseEntity> findAllByOrderByCreatedAtDesc();
}
