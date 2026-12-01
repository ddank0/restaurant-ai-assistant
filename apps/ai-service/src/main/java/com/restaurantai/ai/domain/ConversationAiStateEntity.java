package com.restaurantai.ai.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "conversation_ai_states")
public class ConversationAiStateEntity {

  @Id
  @Column(name = "conversation_id", nullable = false, updatable = false)
  private UUID conversationId;

  @Column(name = "restaurant_id", nullable = false, updatable = false)
  private UUID restaurantId;

  @Column(name = "active_cart_id")
  private UUID activeCartId;

  @Column(name = "awaiting_checkout_confirmation", nullable = false)
  private boolean awaitingCheckoutConfirmation;

  @Column(name = "last_calculated_total", precision = 12, scale = 2)
  private BigDecimal lastCalculatedTotal;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected ConversationAiStateEntity() {}

  public ConversationAiStateEntity(
      UUID conversationId,
      UUID restaurantId,
      UUID activeCartId,
      boolean awaitingCheckoutConfirmation,
      BigDecimal lastCalculatedTotal) {
    this.conversationId = conversationId;
    this.restaurantId = restaurantId;
    this.activeCartId = activeCartId;
    this.awaitingCheckoutConfirmation = awaitingCheckoutConfirmation;
    this.lastCalculatedTotal = lastCalculatedTotal;
    this.updatedAt = Instant.now();
  }

  @PrePersist
  void prePersist() {
    if (this.updatedAt == null) {
      this.updatedAt = Instant.now();
    }
  }

  @PreUpdate
  void preUpdate() {
    this.updatedAt = Instant.now();
  }

  public UUID getConversationId() {
    return conversationId;
  }

  public UUID getRestaurantId() {
    return restaurantId;
  }

  public UUID getActiveCartId() {
    return activeCartId;
  }

  public void setActiveCartId(UUID activeCartId) {
    this.activeCartId = activeCartId;
    this.updatedAt = Instant.now();
  }

  public boolean isAwaitingCheckoutConfirmation() {
    return awaitingCheckoutConfirmation;
  }

  public void setAwaitingCheckoutConfirmation(boolean awaitingCheckoutConfirmation) {
    this.awaitingCheckoutConfirmation = awaitingCheckoutConfirmation;
    this.updatedAt = Instant.now();
  }

  public BigDecimal getLastCalculatedTotal() {
    return lastCalculatedTotal;
  }

  public void setLastCalculatedTotal(BigDecimal lastCalculatedTotal) {
    this.lastCalculatedTotal = lastCalculatedTotal;
    this.updatedAt = Instant.now();
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }

  public void setUpdatedAt(Instant updatedAt) {
    this.updatedAt = updatedAt;
  }
}
