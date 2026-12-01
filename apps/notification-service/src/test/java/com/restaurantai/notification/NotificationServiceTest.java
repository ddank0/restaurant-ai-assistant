package com.restaurantai.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.restaurantai.notification.domain.NotificationAttemptEntity;
import com.restaurantai.notification.domain.NotificationEntity;
import com.restaurantai.notification.domain.NotificationStatus;
import com.restaurantai.notification.domain.NotificationTemplateEntity;
import com.restaurantai.notification.dto.NotificationDtos.NotificationResponse;
import com.restaurantai.notification.dto.NotificationDtos.NotificationTemplateResponse;
import com.restaurantai.notification.exception.NotificationException;
import com.restaurantai.notification.repository.NotificationAttemptRepository;
import com.restaurantai.notification.repository.NotificationRepository;
import com.restaurantai.notification.repository.NotificationTemplateRepository;
import com.restaurantai.notification.service.NotificationService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class NotificationServiceTest {

  private NotificationRepository notificationRepository;
  private NotificationAttemptRepository attemptRepository;
  private NotificationTemplateRepository templateRepository;
  private NotificationService service;

  @BeforeEach
  void setUp() {
    notificationRepository = mock(NotificationRepository.class);
    attemptRepository = mock(NotificationAttemptRepository.class);
    templateRepository = mock(NotificationTemplateRepository.class);
    service =
        new NotificationService(notificationRepository, attemptRepository, templateRepository);
  }

  @Test
  void shouldListNotificationsWithAndWithoutStatusFilter() {
    UUID restaurantId = UUID.randomUUID();
    UUID notificationId = UUID.randomUUID();
    Instant now = Instant.now();

    NotificationEntity entity =
        new NotificationEntity(
            notificationId,
            restaurantId,
            "ORDER_CREATED",
            NotificationStatus.UNREAD,
            "Novo pedido #10",
            "Novo pedido #10 recebido no valor de R$ 59.90.",
            Map.of("orderNumber", 10),
            null,
            now);
    NotificationAttemptEntity attempt =
        new NotificationAttemptEntity(
            UUID.randomUUID(), notificationId, 1, "DELIVERED", null, now);

    when(notificationRepository.findByRestaurantIdOrderByCreatedAtDesc(restaurantId))
        .thenReturn(List.of(entity));
    when(notificationRepository.findByRestaurantIdAndStatusOrderByCreatedAtDesc(
            restaurantId, NotificationStatus.UNREAD))
        .thenReturn(List.of(entity));
    when(attemptRepository.findByNotificationIdOrderByAttemptNumberAsc(notificationId))
        .thenReturn(List.of(attempt));

    List<NotificationResponse> all = service.listNotifications(restaurantId, null);
    List<NotificationResponse> unread =
        service.listNotifications(restaurantId, NotificationStatus.UNREAD);

    assertThat(all).hasSize(1);
    assertThat(all.getFirst().attempts()).hasSize(1);
    assertThat(all.getFirst().attempts().getFirst().status()).isEqualTo("DELIVERED");
    assertThat(unread).hasSize(1);
    assertThat(unread.getFirst().status()).isEqualTo(NotificationStatus.UNREAD);
  }

  @Test
  void shouldReturnNotificationDetailWithAttempts() {
    UUID restaurantId = UUID.randomUUID();
    UUID notificationId = UUID.randomUUID();
    Instant now = Instant.now();

    NotificationEntity entity =
        new NotificationEntity(
            notificationId,
            restaurantId,
            "ORDER_STATUS_CHANGED",
            NotificationStatus.UNREAD,
            "Status do pedido #10 atualizado",
            "Pedido #10 atualizado de PLACED para ACCEPTED.",
            Map.of("orderNumber", 10, "newStatus", "ACCEPTED"),
            null,
            now);
    NotificationAttemptEntity attempt =
        new NotificationAttemptEntity(
            UUID.randomUUID(), notificationId, 1, "DELIVERED", null, now);

    when(notificationRepository.findByIdAndRestaurantId(notificationId, restaurantId))
        .thenReturn(Optional.of(entity));
    when(attemptRepository.findByNotificationIdOrderByAttemptNumberAsc(notificationId))
        .thenReturn(List.of(attempt));

    NotificationResponse detail = service.getById(restaurantId, notificationId);

    assertThat(detail.id()).isEqualTo(notificationId);
    assertThat(detail.type()).isEqualTo("ORDER_STATUS_CHANGED");
    assertThat(detail.attempts()).hasSize(1);
    assertThat(detail.attempts().getFirst().attemptNumber()).isEqualTo(1);
  }

  @Test
  void shouldMarkNotificationAsReadAndPopulateReadAt() {
    UUID restaurantId = UUID.randomUUID();
    UUID notificationId = UUID.randomUUID();
    Instant now = Instant.now();

    NotificationEntity entity =
        new NotificationEntity(
            notificationId,
            restaurantId,
            "ORDER_CREATED",
            NotificationStatus.UNREAD,
            "Novo pedido #12",
            "Mensagem",
            Map.of(),
            null,
            now);

    when(notificationRepository.findByIdAndRestaurantId(notificationId, restaurantId))
        .thenReturn(Optional.of(entity));
    when(notificationRepository.save(any(NotificationEntity.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
    when(attemptRepository.findByNotificationIdOrderByAttemptNumberAsc(notificationId))
        .thenReturn(List.of());

    NotificationResponse updated = service.markAsRead(restaurantId, notificationId);

    assertThat(updated.status()).isEqualTo(NotificationStatus.READ);
    assertThat(updated.readAt()).isNotNull();
    verify(notificationRepository).save(entity);
  }

  @Test
  void shouldThrowNotFoundWhenNotificationBelongsToAnotherTenant() {
    UUID otherTenantId = UUID.randomUUID();
    UUID notificationId = UUID.randomUUID();

    when(notificationRepository.findByIdAndRestaurantId(notificationId, otherTenantId))
        .thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.getById(otherTenantId, notificationId))
        .isInstanceOf(NotificationException.class)
        .satisfies(
            ex -> {
              NotificationException ne = (NotificationException) ex;
              assertThat(ne.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
              assertThat(ne.getCode()).isEqualTo("NOTIFICATION_NOT_FOUND");
            });

    assertThatThrownBy(() -> service.markAsRead(otherTenantId, notificationId))
        .isInstanceOf(NotificationException.class)
        .satisfies(
            ex -> {
              NotificationException ne = (NotificationException) ex;
              assertThat(ne.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
            });
  }

  @Test
  void shouldListTemplatesOrderedByName() {
    Instant now = Instant.now();
    when(templateRepository.findAllByOrderByNameAsc())
        .thenReturn(
            List.of(
                new NotificationTemplateEntity(
                    UUID.randomUUID(), "ORDER_CREATED", "DASHBOARD", "Template 1", now)));

    List<NotificationTemplateResponse> templates = service.listTemplates();

    assertThat(templates).hasSize(1);
    assertThat(templates.getFirst().name()).isEqualTo("ORDER_CREATED");
  }
}
