package com.restaurantai.conversation.messaging;

import com.restaurantai.contracts.ChannelType;
import com.restaurantai.events.DomainEvent;
import com.restaurantai.events.EventTypes;
import com.restaurantai.events.MessageReceivedV1Data;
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
public class ConversationEventPublisher {

  private static final Logger log = LoggerFactory.getLogger(ConversationEventPublisher.class);
  private static final String PRODUCER = "conversation-service";

  private final RabbitTemplate rabbitTemplate;

  public ConversationEventPublisher(RabbitTemplate rabbitTemplate) {
    this.rabbitTemplate = rabbitTemplate;
  }

  public void publishMessageReceived(
      UUID restaurantId,
      UUID messageId,
      UUID conversationId,
      UUID customerId,
      ChannelType channel,
      String content) {
    String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
    if (correlationId == null || correlationId.isBlank()) {
      correlationId = UUID.randomUUID().toString();
    }

    DomainEvent<MessageReceivedV1Data> event =
        new DomainEvent<>(
            UUID.randomUUID(),
            EventTypes.MESSAGE_RECEIVED_V1,
            Instant.now(),
            PRODUCER,
            correlationId,
            restaurantId,
            new MessageReceivedV1Data(
                messageId, conversationId, customerId, channel.name(), content));

    rabbitTemplate.convertAndSend(
        RabbitMqExchanges.DOMAIN_EVENTS, EventTypes.MESSAGE_RECEIVED_V1, event);

    log.info(
        "Published event {} for restaurantId={} conversationId={} messageId={}",
        EventTypes.MESSAGE_RECEIVED_V1,
        restaurantId,
        conversationId,
        messageId);
  }
}
