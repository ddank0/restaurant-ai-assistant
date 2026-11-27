package com.restaurantai.order.domain;

import com.restaurantai.contracts.OrderStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "order_status_history")
public class OrderStatusHistoryEntity {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "order_id", nullable = false)
  private OrderEntity order;

  @Enumerated(EnumType.STRING)
  @Column(name = "previous_status", length = 30)
  private OrderStatus previousStatus;

  @Enumerated(EnumType.STRING)
  @Column(name = "new_status", nullable = false, length = 30)
  private OrderStatus newStatus;

  @Column(name = "changed_by", length = 120)
  private String changedBy;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  protected OrderStatusHistoryEntity() {}

  public OrderStatusHistoryEntity(
      UUID id,
      OrderEntity order,
      OrderStatus previousStatus,
      OrderStatus newStatus,
      String changedBy) {
    this.id = id;
    this.order = order;
    this.previousStatus = previousStatus;
    this.newStatus = newStatus;
    this.changedBy = changedBy;
  }

  @PrePersist
  void prePersist() {
    if (this.id == null) {
      this.id = UUID.randomUUID();
    }
    if (this.createdAt == null) {
      this.createdAt = Instant.now();
    }
  }

  public UUID getId() {
    return id;
  }

  public OrderEntity getOrder() {
    return order;
  }

  public OrderStatus getPreviousStatus() {
    return previousStatus;
  }

  public OrderStatus getNewStatus() {
    return newStatus;
  }

  public String getChangedBy() {
    return changedBy;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
