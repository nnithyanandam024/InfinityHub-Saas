package com.infinityhub.api.pos;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface CustomerCreditTransactionRepository extends JpaRepository<CustomerCreditTransactionEntity, String> {
    List<CustomerCreditTransactionEntity> findByCustomerIdOrderByCreatedAtDesc(String customerId);
}
