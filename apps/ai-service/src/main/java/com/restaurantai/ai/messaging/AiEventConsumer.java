package com.restaurantai.ai.messaging;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.restaurantai.ai.domain.ProcessedEventEntity;
import com.restaurantai.ai.dto.AiDtos.AiRespondResponse;
import com.restaurantai.ai.repository.ProcessedEventRepository;
import com.restaurantai.ai.service.AiOrchestrationService;
import com.restaurantai.events.DomainEvent;
import com.restaurantai.events.EventTypes;
import com.restaurantai.events.MessageReceivedV1Data;
import com.restaurantai.events.ProductAvailabilityChangedV1Data;
import com.restaurantai.observability.CorrelationIdFilter;
import java.io.IOException;
import java.time.Instant;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
public class AiEventConsumer {

  private static final Logger log = LoggerFactory.getLogger(AiEventConsumer.class);

  private static final TypeReference<DomainEvent<MessageReceivedV1Data>> MESSAGE_RECEIVED_TYPE =
      new TypeReference<>() {};
  private static final TypeReference<DomainEvent<ProductAvailabilityChangedV1Data>>
      PRODUCT_AVAILABILITY_TYPE = new TypeReference<>() {};

  private final ObjectMapper objectMapper;
  private final ProcessedEventRepository processedEventRepository;
  private final AiOrchestrationService orchestrationService;
  private final AiEventPublisher eventPublisher;

  public AiEventConsumer(
      ObjectMapper objectMapper,
      ProcessedEventRepository processedEventRepository,
      AiOrchestrationService orchestrationService,
      AiEventPublisher eventPublisher) {
    this.objectMapper = objectMapper;
    this.processedEventRepository = processedEventRepository;
    this.orchestrationService = orchestrationService;
    this.eventPublisher = eventPublisher;
  }

  @RabbitListener(queues = RabbitMqTopologyConfig.MESSAGE_RECEIVED_QUEUE)
  public void onMessageReceived(Message amqpMessage) {
    try {
      DomainEvent<MessageReceivedV1Data> event =
          objectMapper.readValue(amqpMessage.getBody(), MESSAGE_RECEIVED_TYPE);
      handleMessageReceivedEvent(event);
    } catch (IOException ex) {
      log.error("Failed to deserialize message.received.v1 payload", ex);
      throw new AmqpRejectAndDontRequeueException("Invalid message.received.v1 payload", ex);
    }
  }

  @RabbitListener(queues = RabbitMqTopologyConfig.CATALOG_EVENTS_QUEUE)
  public void onCatalogEvent(Message amqpMessage) {
    try {
      DomainEvent<ProductAvailabilityChangedV1Data> event =
          objectMapper.readValue(amqpMessage.getBody(), PRODUCT_AVAILABILITY_TYPE);
      handleProductAvailabilityChangedEvent(event);
    } catch (IOException ex) {
      log.error("Failed to deserialize product.availability_changed.v1 payload", ex);
      throw new AmqpRejectAndDontRequeueException(
          "Invalid product.availability_changed.v1 payload", ex);
    }
  }

  public void handleMessageReceivedEvent(DomainEvent<MessageReceivedV1Data> event) {
    if (event == null || event.eventId() == null || event.tenantId() == null || event.data() == null) {
      return;
    }
    if (processedEventRepository.existsById(event.eventId())) {
      log.debug("Skipping already processed eventId={}", event.eventId());
      return;
    }

    withEventMdc(
        event,
        () -> {
          MessageReceivedV1Data data = event.data();
          Optional<AiRespondResponse> maybeReply =
              orchestrationService.processIncomingMessage(
                  event.tenantId(), data.conversationId(), data.customerId(), data.content());

          if (maybeReply.isPresent()
              && maybeReply.get().replyContent() != null
              && !maybeReply.get().replyContent().isBlank()) {
            eventPublisher.publishMessageProcessed(
                event.tenantId(),
                data.conversationId(),
                maybeReply.get().replyContent(),
                data.messageId());
          }

          processedEventRepository.save(
              new ProcessedEventEntity(
                  event.eventId(),
                  event.eventType() != null ? event.eventType() : EventTypes.MESSAGE_RECEIVED_V1,
                  Instant.now()));
        });
  }

  public void handleProductAvailabilityChangedEvent(
      DomainEvent<ProductAvailabilityChangedV1Data> event) {
    if (event == null || event.eventId() == null || event.data() == null) {
      return;
    }
    if (processedEventRepository.existsById(event.eventId())) {
      log.debug("Skipping already processed catalog eventId={}", event.eventId());
      return;
    }

    withEventMdc(
        event,
        () -> {
          ProductAvailabilityChangedV1Data data = event.data();
          log.info(
              "Processed product availability update for tenantId={} productId={} available={}",
              event.tenantId(),
              data.productId(),
              data.available());

          processedEventRepository.save(
              new ProcessedEventEntity(
                  event.eventId(),
                  event.eventType() != null
                      ? event.eventType()
                      : EventTypes.PRODUCT_AVAILABILITY_CHANGED_V1,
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
