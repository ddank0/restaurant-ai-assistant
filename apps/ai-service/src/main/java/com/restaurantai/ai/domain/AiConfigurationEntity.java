package com.restaurantai.ai.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ai_configurations")
public class AiConfigurationEntity {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "restaurant_id", nullable = false, unique = true, updatable = false)
  private UUID restaurantId;

  @Column(name = "provider", nullable = false, length = 50)
  private String provider;

  @Column(name = "model", nullable = false, length = 100)
  private String model;

  @Column(name = "enabled", nullable = false)
  private boolean enabled;

  @Column(name = "max_tokens", nullable = false)
  private int maxTokens;

  @Column(name = "daily_token_budget", nullable = false)
  private int dailyTokenBudget;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected AiConfigurationEntity() {}

  public AiConfigurationEntity(
      UUID id,
      UUID restaurantId,
      String provider,
      String model,
      boolean enabled,
      int maxTokens,
      int dailyTokenBudget) {
    Instant now = Instant.now();
    this.id = id != null ? id : UUID.randomUUID();
    this.restaurantId = restaurantId;
    this.provider = provider;
    this.model = model;
    this.enabled = enabled;
    this.maxTokens = maxTokens;
    this.dailyTokenBudget = dailyTokenBudget;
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
    if (this.updatedAt == null) {
      this.updatedAt = now;
    }
  }

  @PreUpdate
  void preUpdate() {
    this.updatedAt = Instant.now();
  }

  public UUID getId() {
    return id;
  }

  public UUID getRestaurantId() {
    return restaurantId;
  }

  public String getProvider() {
    return provider;
  }

  public void setProvider(String provider) {
    this.provider = provider;
    this.updatedAt = Instant.now();
  }

  public String getModel() {
    return model;
  }

  public void setModel(String model) {
    this.model = model;
    this.updatedAt = Instant.now();
  }

  public boolean isEnabled() {
    return enabled;
  }

  public void setEnabled(boolean enabled) {
    this.enabled = enabled;
    this.updatedAt = Instant.now();
  }

  public int getMaxTokens() {
    return maxTokens;
  }

  public void setMaxTokens(int maxTokens) {
    this.maxTokens = maxTokens;
    this.updatedAt = Instant.now();
  }

  public int getDailyTokenBudget() {
    return dailyTokenBudget;
  }

  public void setDailyTokenBudget(int dailyTokenBudget) {
    this.dailyTokenBudget = dailyTokenBudget;
    this.updatedAt = Instant.now();
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }

  public void touchUpdatedAt() {
    this.updatedAt = Instant.now();
  }
}
