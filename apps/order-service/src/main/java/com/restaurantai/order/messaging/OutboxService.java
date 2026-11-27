package com.restaurantai.order.messaging;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.restaurantai.events.DomainEvent;
import com.restaurantai.events.EventTypes;
import com.restaurantai.events.OrderCreatedV1Data;
import com.restaurantai.events.OrderStatusChangedV1Data;
import com.restaurantai.observability.CorrelationIdFilter;
import com.restaurantai.order.domain.OutboxEventEntity;
import com.restaurantai.order.domain.OutboxStatus;
import com.restaurantai.order.repository.OutboxEventRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;

@Service
public class OutboxService {

  private static final String PRODUCER = "order-service";
  private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

  private final OutboxEventRepository outboxEventRepository;
  private final ObjectMapper objectMapper;

  public OutboxService(OutboxEventRepository outboxEventRepository, ObjectMapper objectMapper) {
    this.outboxEventRepository = outboxEventRepository;
    this.objectMapper = objectMapper;
  }

  public OutboxEventEntity enqueueOrderCreated(
      UUID restaurantId, UUID orderId, int orderNumber, BigDecimal total, String status) {
    return enqueueOrderCreated(restaurantId, orderId, orderNumber, total, status, null);
  }

  public OutboxEventEntity enqueueOrderCreated(
      UUID restaurantId,
      UUID orderId,
      int orderNumber,
      BigDecimal total,
      String status,
      UUID conversationId) {
    OrderCreatedV1Data data =
        new OrderCreatedV1Data(orderId, orderNumber, total, status, conversationId);
    return enqueue(restaurantId, EventTypes.ORDER_CREATED_V1, data);
  }

  public OutboxEventEntity enqueueOrderStatusChanged(
      UUID restaurantId, UUID orderId, String previousStatus, String newStatus) {
    return enqueueOrderStatusChanged(restaurantId, orderId, previousStatus, newStatus, null, null);
  }

  public OutboxEventEntity enqueueOrderStatusChanged(
      UUID restaurantId,
      UUID orderId,
      String previousStatus,
      String newStatus,
      UUID conversationId,
      Integer orderNumber) {
    OrderStatusChangedV1Data data =
        new OrderStatusChangedV1Data(
            orderId, previousStatus, newStatus, conversationId, orderNumber);
    return enqueue(restaurantId, EventTypes.ORDER_STATUS_CHANGED_V1, data);
  }

  private <T> OutboxEventEntity enqueue(UUID restaurantId, String eventType, T data) {
    String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
    if (correlationId == null || correlationId.isBlank()) {
      correlationId = UUID.randomUUID().toString();
    }

    UUID eventId = UUID.randomUUID();
    DomainEvent<T> domainEvent =
        new DomainEvent<>(
            eventId, eventType, Instant.now(), PRODUCER, correlationId, restaurantId, data);

    Map<String, Object> payload = objectMapper.convertValue(domainEvent, MAP_TYPE);

    OutboxEventEntity entity =
        new OutboxEventEntity(
            eventId, restaurantId, eventType, correlationId, payload, OutboxStatus.PENDING);
    return outboxEventRepository.save(entity);
  }
}
