package com.restaurantai.catalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "delivery_zones")
public class DeliveryZoneEntity {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "restaurant_id", nullable = false, updatable = false)
  private UUID restaurantId;

  @Column(name = "name", nullable = false, length = 120)
  private String name;

  @Column(name = "fee", nullable = false, precision = 12, scale = 2)
  private BigDecimal fee;

  @Column(name = "active", nullable = false)
  private boolean active;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "coverage", columnDefinition = "jsonb")
  private Map<String, Object> coverage;

  protected DeliveryZoneEntity() {}

  public DeliveryZoneEntity(
      UUID id,
      UUID restaurantId,
      String name,
      BigDecimal fee,
      boolean active,
      Map<String, Object> coverage) {
    this.id = id;
    this.restaurantId = restaurantId;
    this.name = name;
    this.fee = fee;
    this.active = active;
    this.coverage = coverage;
  }

  @PrePersist
  void prePersist() {
    if (this.id == null) {
      this.id = UUID.randomUUID();
    }
  }

  public UUID getId() {
    return id;
  }

  public UUID getRestaurantId() {
    return restaurantId;
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public BigDecimal getFee() {
    return fee;
  }

  public void setFee(BigDecimal fee) {
    this.fee = fee;
  }

  public boolean isActive() {
    return active;
  }

  public void setActive(boolean active) {
    this.active = active;
  }

  public Map<String, Object> getCoverage() {
    return coverage;
  }

  public void setCoverage(Map<String, Object> coverage) {
    this.coverage = coverage;
  }
}
