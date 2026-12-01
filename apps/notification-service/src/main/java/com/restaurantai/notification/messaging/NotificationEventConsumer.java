package com.restaurantai.notification.messaging;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.restaurantai.events.DomainEvent;
import com.restaurantai.events.EventTypes;
import com.restaurantai.events.OrderCreatedV1Data;
import com.restaurantai.events.OrderStatusChangedV1Data;
import com.restaurantai.notification.domain.ProcessedEventEntity;
import com.restaurantai.notification.repository.ProcessedEventRepository;
import com.restaurantai.notification.service.NotificationService;
import com.restaurantai.observability.CorrelationIdFilter;
import java.io.IOException;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class NotificationEventConsumer {

  private static final Logger log = LoggerFactory.getLogger(NotificationEventConsumer.class);

  public static final String TYPE_ORDER_CREATED = "ORDER_CREATED";
  public static final String TYPE_ORDER_STATUS_CHANGED = "ORDER_STATUS_CHANGED";

  private static final TypeReference<DomainEvent<OrderCreatedV1Data>> ORDER_CREATED_TYPE =
      new TypeReference<>() {};
  private static final TypeReference<DomainEvent<OrderStatusChangedV1Data>>
      ORDER_STATUS_CHANGED_TYPE = new TypeReference<>() {};

  private final ObjectMapper objectMapper;
  private final ProcessedEventRepository processedEventRepository;
  private final NotificationService notificationService;

  public NotificationEventConsumer(
      ObjectMapper objectMapper,
      ProcessedEventRepository processedEventRepository,
      NotificationService notificationService) {
    this.objectMapper = objectMapper;
    this.processedEventRepository = processedEventRepository;
    this.notificationService = notificationService;
  }

  @RabbitListener(queues = RabbitMqTopologyConfig.NOTIFICATION_EVENTS_QUEUE)
  @Transactional
  public void onDomainEvent(Message amqpMessage) {
    try {
      JsonNode root = objectMapper.readTree(amqpMessage.getBody());
      String eventType =
          root.hasNonNull("eventType")
              ? root.get("eventType").asText()
              : amqpMessage.getMessageProperties().getReceivedRoutingKey();

      if (EventTypes.ORDER_CREATED_V1.equals(eventType)) {
        DomainEvent<OrderCreatedV1Data> event =
            objectMapper.treeToValue(root, objectMapper.constructType(ORDER_CREATED_TYPE));
        handleOrderCreatedEvent(event);
      } else if (EventTypes.ORDER_STATUS_CHANGED_V1.equals(eventType)) {
        DomainEvent<OrderStatusChangedV1Data> event =
            objectMapper.treeToValue(root, objectMapper.constructType(ORDER_STATUS_CHANGED_TYPE));
        handleOrderStatusChangedEvent(event);
      } else {
        log.debug("Ignoring unsupported notification eventType={}", eventType);
      }
    } catch (IOException ex) {
      log.error("Failed to deserialize domain event payload in notification-service", ex);
      throw new AmqpRejectAndDontRequeueException("Invalid domain event payload", ex);
    }
  }

  @Transactional
  public void handleOrderCreatedEvent(DomainEvent<OrderCreatedV1Data> event) {
    if (event == null || event.eventId() == null || event.tenantId() == null || event.data() == null) {
      return;
    }
    if (processedEventRepository.existsById(event.eventId())) {
      log.debug("Skipping already processed order.created.v1 eventId={}", event.eventId());
      return;
    }

    withEventMdc(
        event,
        () -> {
          OrderCreatedV1Data data = event.data();
          String totalFormatted =
              data.total() != null
                  ? data.total().setScale(2, RoundingMode.HALF_UP).toPlainString()
                  : "0.00";
          String orderNumber = String.valueOf(data.orderNumber());

          Map<String, String> variables =
              Map.of(
                  "orderNumber", orderNumber,
                  "total", totalFormatted,
                  "status", data.status() != null ? data.status() : "PLACED");

          Map<String, Object> payload = new LinkedHashMap<>();
          payload.put("eventId", event.eventId().toString());
          payload.put("orderId", data.orderId() != null ? data.orderId().toString() : null);
          payload.put("orderNumber", data.orderNumber());
          payload.put("total", totalFormatted);
          payload.put("status", data.status());
          if (data.conversationId() != null) {
            payload.put("conversationId", data.conversationId().toString());
          }

          notificationService.createNotification(
              event.tenantId(),
              TYPE_ORDER_CREATED,
              "Novo pedido #" + orderNumber,
              "Novo pedido #{{orderNumber}} recebido no valor de R$ {{total}}.",
              variables,
              payload);

          processedEventRepository.save(
              new ProcessedEventEntity(
                  event.eventId(),
                  event.eventType() != null ? event.eventType() : EventTypes.ORDER_CREATED_V1,
                  Instant.now()));
        });
  }

  @Transactional
  public void handleOrderStatusChangedEvent(DomainEvent<OrderStatusChangedV1Data> event) {
    if (event == null || event.eventId() == null || event.tenantId() == null || event.data() == null) {
      return;
    }
    if (processedEventRepository.existsById(event.eventId())) {
      log.debug("Skipping already processed order.status_changed.v1 eventId={}", event.eventId());
      return;
    }

    withEventMdc(
        event,
        () -> {
          OrderStatusChangedV1Data data = event.data();
          String orderRef =
              data.orderNumber() != null
                  ? String.valueOf(data.orderNumber())
                  : (data.orderId() != null ? data.orderId().toString().substring(0, 8) : "N/A");
          String previousStatus = data.previousStatus() != null ? data.previousStatus() : "";
          String newStatus = data.newStatus() != null ? data.newStatus() : "";

          Map<String, String> variables =
              Map.of(
                  "orderNumber", orderRef,
                  "previousStatus", previousStatus,
                  "newStatus", newStatus);

          Map<String, Object> payload = new LinkedHashMap<>();
          payload.put("eventId", event.eventId().toString());
          payload.put("orderId", data.orderId() != null ? data.orderId().toString() : null);
          if (data.orderNumber() != null) {
            payload.put("orderNumber", data.orderNumber());
          }
          payload.put("previousStatus", previousStatus);
          payload.put("newStatus", newStatus);
          if (data.conversationId() != null) {
            payload.put("conversationId", data.conversationId().toString());
          }

          notificationService.createNotification(
              event.tenantId(),
              TYPE_ORDER_STATUS_CHANGED,
              "Status do pedido #" + orderRef + " atualizado",
              "Pedido #{{orderNumber}} atualizado de {{previousStatus}} para {{newStatus}}.",
              variables,
              payload);

          processedEventRepository.save(
              new ProcessedEventEntity(
                  event.eventId(),
                  event.eventType() != null
                      ? event.eventType()
                      : EventTypes.ORDER_STATUS_CHANGED_V1,
                  Instant.now()));
        });
  }

  private void withEventMdc(DomainEvent<?> event, Runnable action) {
    String prevCorr = MDC.get(CorrelationIdFilter.MDC_KEY);
    String prevTenant = MDC.get("tenantId");
    try {
      if (event.correlationId() != null && !event.correlationId().isBlank()) {
        MDC.put(CorrelationIdFilter.MDC_KEY, event.correlationId());
      }
      if (event.tenantId() != null) {
        MDC.put("tenantId", event.tenantId().toString());
      }
      action.run();
    } finally {
      if (prevCorr == null) {
        MDC.remove(CorrelationIdFilter.MDC_KEY);
      } else {
        MDC.put(CorrelationIdFilter.MDC_KEY, prevCorr);
      }
      if (prevTenant == null) {
        MDC.remove("tenantId");
      } else {
        MDC.put("tenantId", prevTenant);
      }
    }
  }
}
