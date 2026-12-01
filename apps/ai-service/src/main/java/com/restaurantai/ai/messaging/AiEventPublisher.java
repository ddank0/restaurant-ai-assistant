package com.restaurantai.ai.messaging;

import com.restaurantai.events.DomainEvent;
import com.restaurantai.events.EventTypes;
import com.restaurantai.events.MessageProcessedV1Data;
import com.restaurantai.events.RabbitMqExchanges;
import com.restaurantai.observability.CorrelationIdFilter;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

@Component
public class AiEventPublisher {

  private static final Logger log = LoggerFactory.getLogger(AiEventPublisher.class);
  private static final String PRODUCER = "ai-service";

  private final RabbitTemplate rabbitTemplate;

  public AiEventPublisher(RabbitTemplate rabbitTemplate) {
    this.rabbitTemplate = rabbitTemplate;
  }

  public void publishMessageProcessed(
      UUID restaurantId, UUID conversationId, String replyContent, UUID replyToMessageId) {
    String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
    if (correlationId == null || correlationId.isBlank()) {
      correlationId = UUID.randomUUID().toString();
    }

    DomainEvent<MessageProcessedV1Data> event =
        new DomainEvent<>(
            UUID.randomUUID(),
            EventTypes.MESSAGE_PROCESSED_V1,
            Instant.now(),
            PRODUCER,
            correlationId,
            restaurantId,
            new MessageProcessedV1Data(conversationId, replyContent, replyToMessageId));

    rabbitTemplate.convertAndSend(
        RabbitMqExchanges.DOMAIN_EVENTS, EventTypes.MESSAGE_PROCESSED_V1, event);

    log.info(
        "Published event {} for restaurantId={} conversationId={} replyToMessageId={}",
        EventTypes.MESSAGE_PROCESSED_V1,
        restaurantId,
        conversationId,
        replyToMessageId);
  }
}
