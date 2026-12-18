package com.infinityhub.api.inventory;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<ProductEntity, String> {
    Optional<ProductEntity> findBySkuAndTenantId(String sku, String tenantId);
    Optional<ProductEntity> findByBarcodeAndTenantId(String barcode, String tenantId);
}
