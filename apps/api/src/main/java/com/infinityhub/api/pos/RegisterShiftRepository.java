package com.infinityhub.api.pos;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface RegisterShiftRepository extends JpaRepository<RegisterShiftEntity, String> {
    Optional<RegisterShiftEntity> findFirstByStatusOrderByStartTimeDesc(String status);
    List<RegisterShiftEntity> findAllByOrderByStartTimeDesc();
}
