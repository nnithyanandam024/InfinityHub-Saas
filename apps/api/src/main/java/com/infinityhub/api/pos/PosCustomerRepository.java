package com.infinityhub.api.pos;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface PosCustomerRepository extends JpaRepository<PosCustomerEntity, String> {
    List<PosCustomerEntity> findAllByOrderByNameAsc();
}
