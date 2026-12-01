package com.restaurantai.ai.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "tool_executions")
public class ToolExecutionEntity {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "restaurant_id", nullable = false, updatable = false)
  private UUID restaurantId;

  @Column(name = "conversation_id", nullable = false, updatable = false)
  private UUID conversationId;

  @Column(name = "tool_name", nullable = false, updatable = false, length = 80)
  private String toolName;

  @Column(name = "status", nullable = false, updatable = false, length = 30)
  private String status;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "input", nullable = false, updatable = false, columnDefinition = "jsonb")
  private Map<String, Object> input;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "result", updatable = false, columnDefinition = "jsonb")
  private Map<String, Object> result;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  protected ToolExecutionEntity() {}

  public ToolExecutionEntity(
      UUID id,
      UUID restaurantId,
      UUID conversationId,
      String toolName,
      String status,
      Map<String, Object> input,
      Map<String, Object> result) {
    this.id = id != null ? id : UUID.randomUUID();
    this.restaurantId = restaurantId;
    this.conversationId = conversationId;
    this.toolName = toolName;
    this.status = status;
    this.input = input != null ? input : Map.of();
    this.result = result;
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

  public UUID getRestaurantId() {
    return restaurantId;
  }

  public UUID getConversationId() {
    return conversationId;
  }

  public String getToolName() {
    return toolName;
  }

  public String getStatus() {
    return status;
  }

  public Map<String, Object> getInput() {
    return input;
  }

  public Map<String, Object> getResult() {
    return result;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
