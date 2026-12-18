package com.infinityhub.api.inventory;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface StockLedgerRepository extends JpaRepository<StockLedgerEntity, String> {
    List<StockLedgerEntity> findAllByOrderByCreatedAtDesc();
    List<StockLedgerEntity> findByProductIdOrderByCreatedAtDesc(String productId);
}
