package com.restaurantai.conversation.domain;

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
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "messages")
public class MessageEntity {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "conversation_id", nullable = false, updatable = false)
  private ConversationEntity conversation;

  @Enumerated(EnumType.STRING)
  @Column(name = "sender", nullable = false, updatable = false, length = 20)
  private MessageSender sender;

  @Column(name = "content", nullable = false, updatable = false, columnDefinition = "text")
  private String content;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "metadata", columnDefinition = "jsonb")
  private Map<String, Object> metadata;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  protected MessageEntity() {}

  public MessageEntity(
      UUID id,
      ConversationEntity conversation,
      MessageSender sender,
      String content,
      Map<String, Object> metadata) {
    this.id = id != null ? id : UUID.randomUUID();
    this.conversation = conversation;
    this.sender = sender;
    this.content = content;
    this.metadata = metadata;
    this.createdAt = Instant.now();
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

  public ConversationEntity getConversation() {
    return conversation;
  }

  public MessageSender getSender() {
    return sender;
  }

  public String getContent() {
    return content;
  }

  public Map<String, Object> getMetadata() {
    return metadata;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
