package com.restaurantai.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "restaurants")
public class RestaurantEntity {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "name", nullable = false, length = 150)
  private String name;

  @Column(name = "slug", nullable = false, unique = true, length = 120)
  private String slug;

  @Column(name = "phone", length = 30)
  private String phone;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "address", columnDefinition = "jsonb")
  private Map<String, Object> address;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 30)
  private RestaurantStatus status;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected RestaurantEntity() {}

  public RestaurantEntity(
      UUID id,
      String name,
      String slug,
      String phone,
      Map<String, Object> address,
      RestaurantStatus status) {
    this.id = id;
    this.name = name;
    this.slug = slug;
    this.phone = phone;
    this.address = address;
    this.status = status;
  }

  @PrePersist
  void prePersist() {
    Instant now = Instant.now();
    if (this.id == null) {
      this.id = UUID.randomUUID();
    }
    if (this.status == null) {
      this.status = RestaurantStatus.ACTIVE;
    }
    this.createdAt = now;
    this.updatedAt = now;
  }

  @PreUpdate
  void preUpdate() {
    this.updatedAt = Instant.now();
  }

  public UUID getId() {
    return id;
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public String getSlug() {
    return slug;
  }

  public String getPhone() {
    return phone;
  }

  public void setPhone(String phone) {
    this.phone = phone;
  }

  public Map<String, Object> getAddress() {
    return address;
  }

  public void setAddress(Map<String, Object> address) {
    this.address = address;
  }

  public RestaurantStatus getStatus() {
    return status;
  }

  public void setStatus(RestaurantStatus status) {
    this.status = status;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }
}
