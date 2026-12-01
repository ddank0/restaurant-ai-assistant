package com.restaurantai.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "notifications")
public class NotificationEntity {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "restaurant_id", nullable = false, updatable = false)
  private UUID restaurantId;

  @Column(name = "type", nullable = false, length = 80)
  private String type;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 30)
  private NotificationStatus status;

  @Column(name = "title", nullable = false, length = 200)
  private String title;

  @Column(name = "message", nullable = false, columnDefinition = "text")
  private String message;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "payload", nullable = false, columnDefinition = "jsonb")
  private Map<String, Object> payload;

  @Column(name = "read_at")
  private Instant readAt;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  protected NotificationEntity() {}

  public NotificationEntity(
      UUID id,
      UUID restaurantId,
      String type,
      NotificationStatus status,
      String title,
      String message,
      Map<String, Object> payload,
      Instant readAt,
      Instant createdAt) {
    this.id = id;
    this.restaurantId = restaurantId;
    this.type = type;
    this.status = status;
    this.title = title;
    this.message = message;
    this.payload = payload;
    this.readAt = readAt;
    this.createdAt = createdAt;
  }

  public UUID getId() {
    return id;
  }

  public UUID getRestaurantId() {
    return restaurantId;
  }

  public String getType() {
    return type;
  }

  public NotificationStatus getStatus() {
    return status;
  }

  public void setStatus(NotificationStatus status) {
    this.status = status;
  }

  public String getTitle() {
    return title;
  }

  public String getMessage() {
    return message;
  }

  public Map<String, Object> getPayload() {
    return payload;
  }

  public Instant getReadAt() {
    return readAt;
  }

  public void setReadAt(Instant readAt) {
    this.readAt = readAt;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
