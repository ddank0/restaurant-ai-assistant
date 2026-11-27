package com.restaurantai.conversation.domain;

import com.restaurantai.contracts.ChannelType;
import com.restaurantai.contracts.ConversationStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "conversations")
public class ConversationEntity {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "restaurant_id", nullable = false, updatable = false)
  private UUID restaurantId;

  @ManyToOne(fetch = FetchType.EAGER, optional = false)
  @JoinColumn(name = "customer_id", nullable = false, updatable = false)
  private CustomerEntity customer;

  @Enumerated(EnumType.STRING)
  @Column(name = "channel", nullable = false, updatable = false, length = 20)
  private ChannelType channel;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 30)
  private ConversationStatus status;

  @Column(name = "assigned_user_id")
  private UUID assignedUserId;

  @Column(name = "session_token_hash", nullable = false, updatable = false, length = 64)
  private String sessionTokenHash;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  @Column(name = "closed_at")
  private Instant closedAt;

  protected ConversationEntity() {}

  public ConversationEntity(
      UUID id,
      UUID restaurantId,
      CustomerEntity customer,
      ChannelType channel,
      ConversationStatus status,
      String sessionTokenHash) {
    this.id = id != null ? id : UUID.randomUUID();
    this.restaurantId = restaurantId;
    this.customer = customer;
    this.channel = channel;
    this.status = status;
    this.sessionTokenHash = sessionTokenHash;
    Instant now = Instant.now();
    this.createdAt = now;
    this.updatedAt = now;
  }

  @PrePersist
  void prePersist() {
    Instant now = Instant.now();
    if (this.id == null) {
      this.id = UUID.randomUUID();
    }
    if (this.createdAt == null) {
      this.createdAt = now;
    }
    this.updatedAt = now;
  }

  @PreUpdate
  void preUpdate() {
    this.updatedAt = Instant.now();
  }

  public void touchUpdatedAt() {
    this.updatedAt = Instant.now();
  }

  public UUID getId() {
    return id;
  }

  public UUID getRestaurantId() {
    return restaurantId;
  }

  public CustomerEntity getCustomer() {
    return customer;
  }

  public ChannelType getChannel() {
    return channel;
  }

  public ConversationStatus getStatus() {
    return status;
  }

  public void setStatus(ConversationStatus status) {
    this.status = status;
    this.updatedAt = Instant.now();
  }

  public UUID getAssignedUserId() {
    return assignedUserId;
  }

  public void setAssignedUserId(UUID assignedUserId) {
    this.assignedUserId = assignedUserId;
    this.updatedAt = Instant.now();
  }

  public String getSessionTokenHash() {
    return sessionTokenHash;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }

  public Instant getClosedAt() {
    return closedAt;
  }

  public void setClosedAt(Instant closedAt) {
    this.closedAt = closedAt;
    this.updatedAt = Instant.now();
  }
}
