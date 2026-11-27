package com.restaurantai.catalog.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "product_options")
public class ProductOptionEntity {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "product_id", nullable = false)
  private ProductEntity product;

  @Column(name = "name", nullable = false, length = 120)
  private String name;

  @Column(name = "required", nullable = false)
  private boolean required;

  @Column(name = "min_selections", nullable = false)
  private int minSelections;

  @Column(name = "max_selections", nullable = false)
  private int maxSelections;

  @OneToMany(mappedBy = "option", cascade = CascadeType.ALL, orphanRemoval = true)
  private List<ProductOptionItemEntity> items = new ArrayList<>();

  protected ProductOptionEntity() {}

  public ProductOptionEntity(
      UUID id,
      ProductEntity product,
      String name,
      boolean required,
      int minSelections,
      int maxSelections) {
    this.id = id;
    this.product = product;
    this.name = name;
    this.required = required;
    this.minSelections = minSelections;
    this.maxSelections = maxSelections;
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

  public ProductEntity getProduct() {
    return product;
  }

  public String getName() {
    return name;
  }

  public boolean isRequired() {
    return required;
  }

  public int getMinSelections() {
    return minSelections;
  }

  public int getMaxSelections() {
    return maxSelections;
  }

  public List<ProductOptionItemEntity> getItems() {
    return items;
  }
}
