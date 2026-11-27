package com.restaurantai.catalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "product_option_items")
public class ProductOptionItemEntity {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "option_id", nullable = false)
  private ProductOptionEntity option;

  @Column(name = "name", nullable = false, length = 120)
  private String name;

  @Column(name = "price_delta", nullable = false, precision = 12, scale = 2)
  private BigDecimal priceDelta;

  @Column(name = "available", nullable = false)
  private boolean available;

  protected ProductOptionItemEntity() {}

  public ProductOptionItemEntity(
      UUID id, ProductOptionEntity option, String name, BigDecimal priceDelta, boolean available) {
    this.id = id;
    this.option = option;
    this.name = name;
    this.priceDelta = priceDelta;
    this.available = available;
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

  public ProductOptionEntity getOption() {
    return option;
  }

  public String getName() {
    return name;
  }

  public BigDecimal getPriceDelta() {
    return priceDelta;
  }

  public boolean isAvailable() {
    return available;
  }
}
