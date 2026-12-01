package com.restaurantai.notification.dto;

import com.restaurantai.notification.domain.NotificationStatus;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class NotificationDtos {

  private NotificationDtos() {}

  public record NotificationAttemptResponse(
      UUID id,
      UUID notificationId,
      int attemptNumber,
      String status,
      String errorMessage,
      Instant attemptedAt) {}

  public record NotificationResponse(
      UUID id,
      UUID restaurantId,
      String type,
      NotificationStatus status,
      String title,
      String message,
      Map<String, Object> payload,
      Instant readAt,
      Instant createdAt,
      List<NotificationAttemptResponse> attempts) {}

  public record NotificationTemplateResponse(
      UUID id, String name, String channel, String content, Instant createdAt) {}
}
