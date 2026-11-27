package com.restaurantai.order.domain;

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
@Table(name = "order_item_options")
public class OrderItemOptionEntity {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "order_item_id", nullable = false)
  private OrderItemEntity orderItem;

  @Column(name = "option_name", nullable = false, length = 120)
  private String optionName;

  @Column(name = "item_name", nullable = false, length = 120)
  private String itemName;

  @Column(name = "price_delta", nullable = false, precision = 12, scale = 2)
  private BigDecimal priceDelta;

  protected OrderItemOptionEntity() {}

  public OrderItemOptionEntity(
      UUID id,
      OrderItemEntity orderItem,
      String optionName,
      String itemName,
      BigDecimal priceDelta) {
    this.id = id;
    this.orderItem = orderItem;
    this.optionName = optionName;
    this.itemName = itemName;
    this.priceDelta = priceDelta;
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

  public OrderItemEntity getOrderItem() {
    return orderItem;
  }

  public String getOptionName() {
    return optionName;
  }

  public String getItemName() {
    return itemName;
  }

  public BigDecimal getPriceDelta() {
    return priceDelta;
  }
}
