package com.infinityhub.api.pos;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface CashDrawerMovementRepository extends JpaRepository<CashDrawerMovementEntity, String> {
    List<CashDrawerMovementEntity> findByShiftIdOrderByTimestampDesc(String shiftId);
}
