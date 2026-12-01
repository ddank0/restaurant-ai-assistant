package com.restaurantai.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.restaurantai.events.DomainEvent;
import com.restaurantai.events.EventTypes;
import com.restaurantai.events.OrderCreatedV1Data;
import com.restaurantai.events.OrderStatusChangedV1Data;
import com.restaurantai.notification.domain.NotificationAttemptEntity;
import com.restaurantai.notification.domain.NotificationEntity;
import com.restaurantai.notification.domain.NotificationStatus;
import com.restaurantai.notification.domain.NotificationTemplateEntity;
import com.restaurantai.notification.domain.ProcessedEventEntity;
import com.restaurantai.notification.messaging.NotificationEventConsumer;
import com.restaurantai.notification.repository.NotificationAttemptRepository;
import com.restaurantai.notification.repository.NotificationRepository;
import com.restaurantai.notification.repository.NotificationTemplateRepository;
import com.restaurantai.notification.repository.ProcessedEventRepository;
import com.restaurantai.notification.service.NotificationService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class NotificationEventConsumerTest {

  private NotificationRepository notificationRepository;
  private NotificationAttemptRepository attemptRepository;
  private NotificationTemplateRepository templateRepository;
  private ProcessedEventRepository processedEventRepository;
  private NotificationEventConsumer consumer;

  @BeforeEach
  void setUp() {
    ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
    notificationRepository = mock(NotificationRepository.class);
    attemptRepository = mock(NotificationAttemptRepository.class);
    templateRepository = mock(NotificationTemplateRepository.class);
    processedEventRepository = mock(ProcessedEventRepository.class);

    when(notificationRepository.save(any(NotificationEntity.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
    when(attemptRepository.save(any(NotificationAttemptEntity.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
    when(processedEventRepository.save(any(ProcessedEventEntity.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    NotificationService notificationService =
        new NotificationService(notificationRepository, attemptRepository, templateRepository);
    consumer =
        new NotificationEventConsumer(objectMapper, processedEventRepository, notificationService);
  }

  @Test
  void shouldCreateNotificationAndAttemptForOrderCreatedEvent() {
    UUID eventId = UUID.randomUUID();
    UUID tenantId = UUID.randomUUID();
    UUID orderId = UUID.randomUUID();

    when(processedEventRepository.existsById(eventId)).thenReturn(false);
    when(templateRepository.findByName("ORDER_CREATED"))
        .thenReturn(
            Optional.of(
                new NotificationTemplateEntity(
                    UUID.randomUUID(),
                    "ORDER_CREATED",
                    "DASHBOARD",
                    "Novo pedido #{{orderNumber}} recebido no valor de R$ {{total}}.",
                    Instant.now())));

    DomainEvent<OrderCreatedV1Data> event =
        new DomainEvent<>(
            eventId,
            EventTypes.ORDER_CREATED_V1,
            Instant.now(),
            "order-service",
            "corr-1",
            tenantId,
            new OrderCreatedV1Data(orderId, 42, new BigDecimal("79.90"), "PLACED", null));

    consumer.handleOrderCreatedEvent(event);

    ArgumentCaptor<NotificationEntity> notifCaptor =
        ArgumentCaptor.forClass(NotificationEntity.class);
    verify(notificationRepository).save(notifCaptor.capture());
    NotificationEntity savedNotif = notifCaptor.getValue();
    assertThat(savedNotif.getRestaurantId()).isEqualTo(tenantId);
    assertThat(savedNotif.getType()).isEqualTo("ORDER_CREATED");
    assertThat(savedNotif.getStatus()).isEqualTo(NotificationStatus.UNREAD);
    assertThat(savedNotif.getMessage())
        .isEqualTo("Novo pedido #42 recebido no valor de R$ 79.90.");

    ArgumentCaptor<NotificationAttemptEntity> attemptCaptor =
        ArgumentCaptor.forClass(NotificationAttemptEntity.class);
    verify(attemptRepository).save(attemptCaptor.capture());
    assertThat(attemptCaptor.getValue().getNotificationId()).isEqualTo(savedNotif.getId());
    assertThat(attemptCaptor.getValue().getAttemptNumber()).isEqualTo(1);
    assertThat(attemptCaptor.getValue().getStatus()).isEqualTo("DELIVERED");

    verify(processedEventRepository).save(any(ProcessedEventEntity.class));
  }

  @Test
  void shouldCreateNotificationAndAttemptForOrderStatusChangedEvent() {
    UUID eventId = UUID.randomUUID();
    UUID tenantId = UUID.randomUUID();
    UUID orderId = UUID.randomUUID();

    when(processedEventRepository.existsById(eventId)).thenReturn(false);
    when(templateRepository.findByName("ORDER_STATUS_CHANGED"))
        .thenReturn(
            Optional.of(
                new NotificationTemplateEntity(
                    UUID.randomUUID(),
                    "ORDER_STATUS_CHANGED",
                    "DASHBOARD",
                    "Pedido #{{orderNumber}} atualizado de {{previousStatus}} para {{newStatus}}.",
                    Instant.now())));

    DomainEvent<OrderStatusChangedV1Data> event =
        new DomainEvent<>(
            eventId,
            EventTypes.ORDER_STATUS_CHANGED_V1,
            Instant.now(),
            "order-service",
            "corr-2",
            tenantId,
            new OrderStatusChangedV1Data(orderId, "PLACED", "ACCEPTED", null, 42));

    consumer.handleOrderStatusChangedEvent(event);

    ArgumentCaptor<NotificationEntity> notifCaptor =
        ArgumentCaptor.forClass(NotificationEntity.class);
    verify(notificationRepository).save(notifCaptor.capture());
    assertThat(notifCaptor.getValue().getType()).isEqualTo("ORDER_STATUS_CHANGED");
    assertThat(notifCaptor.getValue().getMessage())
        .isEqualTo("Pedido #42 atualizado de PLACED para ACCEPTED.");

    verify(attemptRepository).save(any(NotificationAttemptEntity.class));
    verify(processedEventRepository).save(any(ProcessedEventEntity.class));
  }

  @Test
  void shouldSkipDuplicateEventUsingProcessedEvents() {
    UUID eventId = UUID.randomUUID();
    UUID tenantId = UUID.randomUUID();

    when(processedEventRepository.existsById(eventId)).thenReturn(true);

    DomainEvent<OrderCreatedV1Data> event =
        new DomainEvent<>(
            eventId,
            EventTypes.ORDER_CREATED_V1,
            Instant.now(),
            "order-service",
            "corr-dup",
            tenantId,
            new OrderCreatedV1Data(UUID.randomUUID(), 99, new BigDecimal("10.00"), "PLACED", null));

    consumer.handleOrderCreatedEvent(event);

    verify(notificationRepository, never()).save(any());
    verify(attemptRepository, never()).save(any());
    verify(processedEventRepository, never()).save(any());
  }
}
