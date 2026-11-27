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
@Table(name = "cart_item_options")
public class CartItemOptionEntity {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "cart_item_id", nullable = false)
  private CartItemEntity cartItem;

  @Column(name = "option_id", nullable = false)
  private UUID optionId;

  @Column(name = "option_item_id", nullable = false)
  private UUID optionItemId;

  @Column(name = "option_name", nullable = false, length = 120)
  private String optionName;

  @Column(name = "item_name", nullable = false, length = 120)
  private String itemName;

  @Column(name = "price_delta", nullable = false, precision = 12, scale = 2)
  private BigDecimal priceDelta;

  protected CartItemOptionEntity() {}

  public CartItemOptionEntity(
      UUID id,
      CartItemEntity cartItem,
      UUID optionId,
      UUID optionItemId,
      String optionName,
      String itemName,
      BigDecimal priceDelta) {
    this.id = id;
    this.cartItem = cartItem;
    this.optionId = optionId;
    this.optionItemId = optionItemId;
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

  public CartItemEntity getCartItem() {
    return cartItem;
  }

  public UUID getOptionId() {
    return optionId;
  }

  public UUID getOptionItemId() {
    return optionItemId;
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
