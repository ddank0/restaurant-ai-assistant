package com.restaurantai.order.messaging;

import com.restaurantai.events.RabbitMqExchanges;
import com.restaurantai.observability.CorrelationIdFilter;
import com.restaurantai.order.domain.OutboxEventEntity;
import com.restaurantai.order.domain.OutboxStatus;
import com.restaurantai.order.repository.OutboxEventRepository;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class OutboxRelayScheduler {

  private static final Logger log = LoggerFactory.getLogger(OutboxRelayScheduler.class);
  private static final int MAX_ATTEMPTS = 5;

  private final OutboxEventRepository outboxEventRepository;
  private final RabbitTemplate rabbitTemplate;

  public OutboxRelayScheduler(
      OutboxEventRepository outboxEventRepository, RabbitTemplate rabbitTemplate) {
    this.outboxEventRepository = outboxEventRepository;
    this.rabbitTemplate = rabbitTemplate;
  }

  @Scheduled(fixedDelay = 1000)
  public synchronized void relayPendingEvents() {
    List<OutboxEventEntity> pending =
        outboxEventRepository.findTop50ByStatusOrderByCreatedAtAsc(OutboxStatus.PENDING);
    if (pending.isEmpty()) {
      return;
    }

    String previousCorrelationId = MDC.get(CorrelationIdFilter.MDC_KEY);
    String previousTenantId = MDC.get("tenantId");

    try {
      for (OutboxEventEntity event : pending) {
        MDC.put(CorrelationIdFilter.MDC_KEY, event.getCorrelationId());
        MDC.put("tenantId", event.getRestaurantId().toString());
        publishSingleEvent(event);
      }
    } finally {
      restoreMdc(CorrelationIdFilter.MDC_KEY, previousCorrelationId);
      restoreMdc("tenantId", previousTenantId);
    }
  }

  private void publishSingleEvent(OutboxEventEntity event) {
    try {
      rabbitTemplate.convertAndSend(
          RabbitMqExchanges.DOMAIN_EVENTS, event.getEventType(), event.getPayload());

      event.setStatus(OutboxStatus.PUBLISHED);
      event.setPublishedAt(Instant.now());
      outboxEventRepository.save(event);

      log.info(
          "Published outbox event eventId={} eventType={} tenantId={} correlationId={}",
          event.getId(),
          event.getEventType(),
          event.getRestaurantId(),
          event.getCorrelationId());
    } catch (Exception ex) {
      int nextAttempts = event.getAttempts() + 1;
      event.setAttempts(nextAttempts);
      if (nextAttempts >= MAX_ATTEMPTS) {
        event.setStatus(OutboxStatus.FAILED);
      }
      outboxEventRepository.save(event);

      log.warn(
          "Failed to publish outbox event eventId={} eventType={} tenantId={} correlationId={} attempts={} status={}: {}",
          event.getId(),
          event.getEventType(),
          event.getRestaurantId(),
          event.getCorrelationId(),
          nextAttempts,
          event.getStatus(),
          ex.getMessage());
    }
  }

  private void restoreMdc(String key, String value) {
    if (value == null) {
      MDC.remove(key);
    } else {
      MDC.put(key, value);
    }
  }
}
