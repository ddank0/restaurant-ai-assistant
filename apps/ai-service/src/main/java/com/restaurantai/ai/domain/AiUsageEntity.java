package com.restaurantai.ai.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ai_usage")
public class AiUsageEntity {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "configuration_id", nullable = false, updatable = false)
  private AiConfigurationEntity configuration;

  @Column(name = "restaurant_id", nullable = false, updatable = false)
  private UUID restaurantId;

  @Column(name = "conversation_id", nullable = false, updatable = false)
  private UUID conversationId;

  @Column(name = "input_tokens", nullable = false, updatable = false)
  private int inputTokens;

  @Column(name = "output_tokens", nullable = false, updatable = false)
  private int outputTokens;

  @Column(name = "estimated_cost", precision = 12, scale = 6, updatable = false)
  private BigDecimal estimatedCost;

  @Column(name = "evaluation_status", nullable = false, updatable = false, length = 30)
  private String evaluationStatus;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  protected AiUsageEntity() {}

  public AiUsageEntity(
      UUID id,
      AiConfigurationEntity configuration,
      UUID restaurantId,
      UUID conversationId,
      int inputTokens,
      int outputTokens,
      BigDecimal estimatedCost,
      String evaluationStatus) {
    this.id = id != null ? id : UUID.randomUUID();
    this.configuration = configuration;
    this.restaurantId = restaurantId;
    this.conversationId = conversationId;
    this.inputTokens = inputTokens;
    this.outputTokens = outputTokens;
    this.estimatedCost = estimatedCost;
    this.evaluationStatus = evaluationStatus;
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

  public AiConfigurationEntity getConfiguration() {
    return configuration;
  }

  public UUID getRestaurantId() {
    return restaurantId;
  }

  public UUID getConversationId() {
    return conversationId;
  }

  public int getInputTokens() {
    return inputTokens;
  }

  public int getOutputTokens() {
    return outputTokens;
  }

  public BigDecimal getEstimatedCost() {
    return estimatedCost;
  }

  public String getEvaluationStatus() {
    return evaluationStatus;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
