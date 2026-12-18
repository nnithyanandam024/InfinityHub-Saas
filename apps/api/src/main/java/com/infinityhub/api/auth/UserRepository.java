package com.infinityhub.api.auth;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<UserEntity, String> {
    Optional<UserEntity> findByEmailIgnoreCase(String email);
    List<UserEntity> findByTenantId(String tenantId);
    long countByTenantId(String tenantId);
}
