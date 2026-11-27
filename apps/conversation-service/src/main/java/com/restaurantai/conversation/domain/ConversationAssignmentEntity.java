package com.restaurantai.conversation.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "conversation_assignments")
public class ConversationAssignmentEntity {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "conversation_id", nullable = false, updatable = false)
  private ConversationEntity conversation;

  @Column(name = "user_id", nullable = false, updatable = false)
  private UUID userId;

  @Column(name = "assigned_at", nullable = false, updatable = false)
  private Instant assignedAt;

  @Column(name = "ended_at")
  private Instant endedAt;

  protected ConversationAssignmentEntity() {}

  public ConversationAssignmentEntity(
      UUID id, ConversationEntity conversation, UUID userId, Instant assignedAt) {
    this.id = id != null ? id : UUID.randomUUID();
    this.conversation = conversation;
    this.userId = userId;
    this.assignedAt = assignedAt != null ? assignedAt : Instant.now();
  }

  @PrePersist
  void prePersist() {
    if (this.id == null) {
      this.id = UUID.randomUUID();
    }
    if (this.assignedAt == null) {
      this.assignedAt = Instant.now();
    }
  }

  public UUID getId() {
    return id;
  }

  public ConversationEntity getConversation() {
    return conversation;
  }

  public UUID getUserId() {
    return userId;
  }

  public Instant getAssignedAt() {
    return assignedAt;
  }

  public Instant getEndedAt() {
    return endedAt;
  }

  public void setEndedAt(Instant endedAt) {
    this.endedAt = endedAt;
  }
}
