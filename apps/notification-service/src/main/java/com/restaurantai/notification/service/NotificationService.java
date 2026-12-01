package com.restaurantai.notification.service;

import com.restaurantai.notification.domain.NotificationAttemptEntity;
import com.restaurantai.notification.domain.NotificationEntity;
import com.restaurantai.notification.domain.NotificationStatus;
import com.restaurantai.notification.domain.NotificationTemplateEntity;
import com.restaurantai.notification.dto.NotificationDtos.NotificationAttemptResponse;
import com.restaurantai.notification.dto.NotificationDtos.NotificationResponse;
import com.restaurantai.notification.dto.NotificationDtos.NotificationTemplateResponse;
import com.restaurantai.notification.exception.NotificationException;
import com.restaurantai.notification.repository.NotificationAttemptRepository;
import com.restaurantai.notification.repository.NotificationRepository;
import com.restaurantai.notification.repository.NotificationTemplateRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {

  private final NotificationRepository notificationRepository;
  private final NotificationAttemptRepository attemptRepository;
  private final NotificationTemplateRepository templateRepository;

  public NotificationService(
      NotificationRepository notificationRepository,
      NotificationAttemptRepository attemptRepository,
      NotificationTemplateRepository templateRepository) {
    this.notificationRepository = notificationRepository;
    this.attemptRepository = attemptRepository;
    this.templateRepository = templateRepository;
  }

  @Transactional(readOnly = true)
  public List<NotificationResponse> listNotifications(
      UUID restaurantId, NotificationStatus status) {
    List<NotificationEntity> entities =
        status != null
            ? notificationRepository.findByRestaurantIdAndStatusOrderByCreatedAtDesc(
                restaurantId, status)
            : notificationRepository.findByRestaurantIdOrderByCreatedAtDesc(restaurantId);

    return entities.stream().map(this::toResponseWithAttempts).toList();
  }

  @Transactional(readOnly = true)
  public NotificationResponse getById(UUID restaurantId, UUID notificationId) {
    NotificationEntity entity =
        notificationRepository
            .findByIdAndRestaurantId(notificationId, restaurantId)
            .orElseThrow(
                () ->
                    new NotificationException(
                        HttpStatus.NOT_FOUND,
                        "NOTIFICATION_NOT_FOUND",
                        "Notification not found for this restaurant"));
    return toResponseWithAttempts(entity);
  }

  @Transactional
  public NotificationResponse markAsRead(UUID restaurantId, UUID notificationId) {
    NotificationEntity entity =
        notificationRepository
            .findByIdAndRestaurantId(notificationId, restaurantId)
            .orElseThrow(
                () ->
                    new NotificationException(
                        HttpStatus.NOT_FOUND,
                        "NOTIFICATION_NOT_FOUND",
                        "Notification not found for this restaurant"));

    if (entity.getStatus() != NotificationStatus.READ) {
      entity.setStatus(NotificationStatus.READ);
      entity.setReadAt(Instant.now());
      entity = notificationRepository.save(entity);
    }

    return toResponseWithAttempts(entity);
  }

  @Transactional(readOnly = true)
  public List<NotificationTemplateResponse> listTemplates() {
    return templateRepository.findAllByOrderByNameAsc().stream()
        .map(this::toTemplateResponse)
        .toList();
  }

  @Transactional
  public NotificationResponse createNotification(
      UUID restaurantId,
      String type,
      String title,
      String defaultTemplate,
      Map<String, String> variables,
      Map<String, Object> payload) {
    String templateContent =
        templateRepository
            .findByName(type)
            .map(NotificationTemplateEntity::getContent)
            .orElse(defaultTemplate);

    String renderedMessage = renderTemplate(templateContent, variables);
    Instant now = Instant.now();
    UUID notificationId = UUID.randomUUID();

    NotificationEntity entity =
        notificationRepository.save(
            new NotificationEntity(
                notificationId,
                restaurantId,
                type,
                NotificationStatus.UNREAD,
                title,
                renderedMessage,
                payload != null ? payload : Map.of(),
                null,
                now));

    NotificationAttemptEntity attempt =
        attemptRepository.save(
            new NotificationAttemptEntity(
                UUID.randomUUID(), notificationId, 1, "DELIVERED", null, now));

    return toResponse(entity, List.of(attempt));
  }

  private String renderTemplate(String template, Map<String, String> variables) {
    String result = template != null ? template : "";
    if (variables != null) {
      for (Map.Entry<String, String> entry : variables.entrySet()) {
        String placeholder = "{{" + entry.getKey() + "}}";
        String value = entry.getValue() != null ? entry.getValue() : "";
        result = result.replace(placeholder, value);
      }
    }
    return result;
  }

  private NotificationResponse toResponseWithAttempts(NotificationEntity entity) {
    List<NotificationAttemptEntity> attempts =
        attemptRepository.findByNotificationIdOrderByAttemptNumberAsc(entity.getId());
    return toResponse(entity, attempts);
  }

  private NotificationResponse toResponse(
      NotificationEntity entity, List<NotificationAttemptEntity> attempts) {
    List<NotificationAttemptResponse> attemptResponses =
        attempts.stream()
            .map(
                attempt ->
                    new NotificationAttemptResponse(
                        attempt.getId(),
                        attempt.getNotificationId(),
                        attempt.getAttemptNumber(),
                        attempt.getStatus(),
                        attempt.getErrorMessage(),
                        attempt.getAttemptedAt()))
            .toList();

    return new NotificationResponse(
        entity.getId(),
        entity.getRestaurantId(),
        entity.getType(),
        entity.getStatus(),
        entity.getTitle(),
        entity.getMessage(),
        entity.getPayload(),
        entity.getReadAt(),
        entity.getCreatedAt(),
        attemptResponses);
  }

  private NotificationTemplateResponse toTemplateResponse(NotificationTemplateEntity entity) {
    return new NotificationTemplateResponse(
        entity.getId(),
        entity.getName(),
        entity.getChannel(),
        entity.getContent(),
        entity.getCreatedAt());
  }
}
