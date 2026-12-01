package com.restaurantai.ai.domain;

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
@Table(name = "prompt_versions")
public class PromptVersionEntity {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "configuration_id", nullable = false, updatable = false)
  private AiConfigurationEntity configuration;

  @Column(name = "version", nullable = false, updatable = false)
  private int version;

  @Column(name = "system_prompt", nullable = false, updatable = false, columnDefinition = "text")
  private String systemPrompt;

  @Column(name = "active", nullable = false)
  private boolean active;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  protected PromptVersionEntity() {}

  public PromptVersionEntity(
      UUID id,
      AiConfigurationEntity configuration,
      int version,
      String systemPrompt,
      boolean active) {
    this.id = id != null ? id : UUID.randomUUID();
    this.configuration = configuration;
    this.version = version;
    this.systemPrompt = systemPrompt;
    this.active = active;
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

  public int getVersion() {
    return version;
  }

  public String getSystemPrompt() {
    return systemPrompt;
  }

  public boolean isActive() {
    return active;
  }

  public void setActive(boolean active) {
    this.active = active;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
