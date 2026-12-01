package com.restaurantai.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "notification_attempts")
public class NotificationAttemptEntity {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "notification_id", nullable = false, updatable = false)
  private UUID notificationId;

  @Column(name = "attempt_number", nullable = false)
  private int attemptNumber;

  @Column(name = "status", nullable = false, length = 30)
  private String status;

  @Column(name = "error_message", columnDefinition = "text")
  private String errorMessage;

  @Column(name = "attempted_at", nullable = false, updatable = false)
  private Instant attemptedAt;

  protected NotificationAttemptEntity() {}

  public NotificationAttemptEntity(
      UUID id,
      UUID notificationId,
      int attemptNumber,
      String status,
      String errorMessage,
      Instant attemptedAt) {
    this.id = id;
    this.notificationId = notificationId;
    this.attemptNumber = attemptNumber;
    this.status = status;
    this.errorMessage = errorMessage;
    this.attemptedAt = attemptedAt;
  }

  public UUID getId() {
    return id;
  }

  public UUID getNotificationId() {
    return notificationId;
  }

  public int getAttemptNumber() {
    return attemptNumber;
  }

  public String getStatus() {
    return status;
  }

  public String getErrorMessage() {
    return errorMessage;
  }

  public Instant getAttemptedAt() {
    return attemptedAt;
  }
}
