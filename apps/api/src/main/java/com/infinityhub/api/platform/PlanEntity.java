package com.infinityhub.api.platform;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "plans")
public class PlanEntity {

    @Id
    @Column(length = 64)
    private String id;

    @Column(nullable = false, length = 80)
    private String name;

    @Column(nullable = false, length = 40)
    private String tier;

    @Column(name = "monthly_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal monthlyPrice = BigDecimal.ZERO;

    @Column(name = "max_products_quota", nullable = false)
    private Integer maxProductsQuota = 500;

    @Column(name = "max_users_quota", nullable = false)
    private Integer maxUsersQuota = 5;

    @Column(name = "max_storage_mb", nullable = false)
    private Integer maxStorageMb = 512;

    @Column(name = "features_json", nullable = false, columnDefinition = "TEXT")
    private String featuresJson = "[]";

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getTier() { return tier; }
    public void setTier(String tier) { this.tier = tier; }
    public BigDecimal getMonthlyPrice() { return monthlyPrice; }
    public void setMonthlyPrice(BigDecimal monthlyPrice) { this.monthlyPrice = monthlyPrice; }
    public Integer getMaxProductsQuota() { return maxProductsQuota; }
    public void setMaxProductsQuota(Integer maxProductsQuota) { this.maxProductsQuota = maxProductsQuota; }
    public Integer getMaxUsersQuota() { return maxUsersQuota; }
    public void setMaxUsersQuota(Integer maxUsersQuota) { this.maxUsersQuota = maxUsersQuota; }
    public Integer getMaxStorageMb() { return maxStorageMb; }
    public void setMaxStorageMb(Integer maxStorageMb) { this.maxStorageMb = maxStorageMb; }
    public String getFeaturesJson() { return featuresJson; }
    public void setFeaturesJson(String featuresJson) { this.featuresJson = featuresJson; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
