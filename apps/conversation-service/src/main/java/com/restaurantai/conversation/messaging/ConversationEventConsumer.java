package com.restaurantai.conversation.messaging;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.restaurantai.contracts.ConversationStatus;
import com.restaurantai.conversation.channel.ChannelAdapterRegistry;
import com.restaurantai.conversation.domain.ConversationEntity;
import com.restaurantai.conversation.domain.MessageEntity;
import com.restaurantai.conversation.domain.MessageSender;
import com.restaurantai.conversation.domain.ProcessedEventEntity;
import com.restaurantai.conversation.dto.ConversationDtos.MessageResponse;
import com.restaurantai.conversation.repository.ConversationRepository;
import com.restaurantai.conversation.repository.MessageRepository;
import com.restaurantai.conversation.repository.ProcessedEventRepository;
import com.restaurantai.events.DomainEvent;
import com.restaurantai.events.EventTypes;
import com.restaurantai.events.MessageProcessedV1Data;
import com.restaurantai.events.OrderCreatedV1Data;
import com.restaurantai.events.OrderStatusChangedV1Data;
import com.restaurantai.observability.CorrelationIdFilter;
import java.io.IOException;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class ConversationEventConsumer {

  private static final Logger log = LoggerFactory.getLogger(ConversationEventConsumer.class);

  private static final TypeReference<DomainEvent<MessageProcessedV1Data>> MESSAGE_PROCESSED_TYPE =
      new TypeReference<>() {};
  private static final TypeReference<DomainEvent<OrderCreatedV1Data>> ORDER_CREATED_TYPE =
      new TypeReference<>() {};
  private static final TypeReference<DomainEvent<OrderStatusChangedV1Data>>
      ORDER_STATUS_CHANGED_TYPE = new TypeReference<>() {};

  private final ObjectMapper objectMapper;
  private final ProcessedEventRepository processedEventRepository;
  private final ConversationRepository conversationRepository;
  private final MessageRepository messageRepository;
  private final ChannelAdapterRegistry channelAdapterRegistry;

  public ConversationEventConsumer(
      ObjectMapper objectMapper,
      ProcessedEventRepository processedEventRepository,
      ConversationRepository conversationRepository,
      MessageRepository messageRepository,
      ChannelAdapterRegistry channelAdapterRegistry) {
    this.objectMapper = objectMapper;
    this.processedEventRepository = processedEventRepository;
    this.conversationRepository = conversationRepository;
    this.messageRepository = messageRepository;
    this.channelAdapterRegistry = channelAdapterRegistry;
  }

  @Transactional
  @RabbitListener(queues = RabbitMqTopologyConfig.MESSAGE_PROCESSED_QUEUE)
  public void onMessageProcessed(Message amqpMessage) {
    try {
      DomainEvent<MessageProcessedV1Data> event =
          objectMapper.readValue(amqpMessage.getBody(), MESSAGE_PROCESSED_TYPE);
      handleMessageProcessedEvent(event);
    } catch (IOException ex) {
      log.error("Failed to deserialize message.processed.v1 payload", ex);
      throw new AmqpRejectAndDontRequeueException("Invalid message.processed.v1 payload", ex);
    }
  }

  @Transactional
  @RabbitListener(queues = RabbitMqTopologyConfig.ORDER_EVENTS_QUEUE)
  public void onOrderEvent(Message amqpMessage) {
    try {
      JsonNode root = objectMapper.readTree(amqpMessage.getBody());
      String eventType = root.path("eventType").asText("");
      if (EventTypes.ORDER_CREATED_V1.equals(eventType)) {
        DomainEvent<OrderCreatedV1Data> event =
            objectMapper.convertValue(root, ORDER_CREATED_TYPE);
        handleOrderCreatedEvent(event);
      } else if (EventTypes.ORDER_STATUS_CHANGED_V1.equals(eventType)) {
        DomainEvent<OrderStatusChangedV1Data> event =
            objectMapper.convertValue(root, ORDER_STATUS_CHANGED_TYPE);
        handleOrderStatusChangedEvent(event);
      } else {
        log.warn("Ignoring unsupported order eventType={}", eventType);
      }
    } catch (IOException | IllegalArgumentException ex) {
      log.error("Failed to deserialize order domain event payload", ex);
      throw new AmqpRejectAndDontRequeueException("Invalid order domain event payload", ex);
    }
  }

  @Transactional
  public void handleMessageProcessedEvent(DomainEvent<MessageProcessedV1Data> event) {
    if (event == null || event.eventId() == null || event.data() == null) {
      return;
    }
    if (processedEventRepository.existsById(event.eventId())) {
      log.debug("Skipping already processed eventId={}", event.eventId());
      return;
    }

    withEventMdc(
        event,
        () -> {
          MessageProcessedV1Data data = event.data();
          Optional<ConversationEntity> maybeConversation =
              resolveEventConversation(data.conversationId(), event.tenantId());

          if (maybeConversation.isPresent()) {
            ConversationEntity conversation = maybeConversation.get();
            if (conversation.getStatus() != ConversationStatus.CLOSED
                && data.replyContent() != null
                && !data.replyContent().isBlank()) {
              Map<String, Object> metadata = null;
              if (data.replyToMessageId() != null) {
                metadata = Map.of("replyToMessageId", data.replyToMessageId().toString());
              }
              MessageEntity savedMessage =
                  messageRepository.save(
                      new MessageEntity(
                          UUID.randomUUID(),
                          conversation,
                          MessageSender.AI,
                          data.replyContent().trim(),
                          metadata));
              conversation.touchUpdatedAt();
              conversationRepository.save(conversation);

              MessageResponse response = toMessageResponse(savedMessage);
              channelAdapterRegistry
                  .getAdapter(conversation.getChannel())
                  .deliverMessage(conversation, response);
            }
          }

          processedEventRepository.save(
              new ProcessedEventEntity(
                  event.eventId(),
                  event.eventType() != null ? event.eventType() : EventTypes.MESSAGE_PROCESSED_V1,
                  Instant.now()));
        });
  }

  @Transactional
  public void handleOrderCreatedEvent(DomainEvent<OrderCreatedV1Data> event) {
    if (event == null || event.eventId() == null || event.data() == null) {
      return;
    }
    if (processedEventRepository.existsById(event.eventId())) {
      log.debug("Skipping already processed eventId={}", event.eventId());
      return;
    }

    withEventMdc(
        event,
        () -> {
          OrderCreatedV1Data data = event.data();
          resolveEventConversation(data.conversationId(), event.tenantId())
              .ifPresent(
                  conversation -> {
                    String formattedTotal =
                        data.total() != null
                            ? data.total()
                                .setScale(2, java.math.RoundingMode.HALF_UP)
                                .toPlainString()
                            : "0.00";
                    String text =
                        String.format(
                            "Pedido #%d confirmado! Total: R$ %s - Status: %s.",
                            data.orderNumber(),
                            formattedTotal,
                            translateOrderStatus(data.status()));
                    Map<String, Object> metadata = new HashMap<>();
                    if (data.orderId() != null) {
                      metadata.put("orderId", data.orderId().toString());
                    }
                    metadata.put("orderNumber", data.orderNumber());
                    metadata.put("orderStatus", data.status());

                    MessageEntity savedMessage =
                        messageRepository.save(
                            new MessageEntity(
                                UUID.randomUUID(),
                                conversation,
                                MessageSender.SYSTEM,
                                text,
                                metadata));
                    conversation.touchUpdatedAt();
                    conversationRepository.save(conversation);

                    channelAdapterRegistry
                        .getAdapter(conversation.getChannel())
                        .deliverMessage(conversation, toMessageResponse(savedMessage));
                  });

          processedEventRepository.save(
              new ProcessedEventEntity(
                  event.eventId(),
                  event.eventType() != null ? event.eventType() : EventTypes.ORDER_CREATED_V1,
                  Instant.now()));
        });
  }

  @Transactional
  public void handleOrderStatusChangedEvent(DomainEvent<OrderStatusChangedV1Data> event) {
    if (event == null || event.eventId() == null || event.data() == null) {
      return;
    }
    if (processedEventRepository.existsById(event.eventId())) {
      log.debug("Skipping already processed eventId={}", event.eventId());
      return;
    }

    withEventMdc(
        event,
        () -> {
          OrderStatusChangedV1Data data = event.data();
          resolveEventConversation(data.conversationId(), event.tenantId())
              .ifPresent(
                  conversation -> {
                    String orderLabel =
                        data.orderNumber() != null
                            ? "Pedido #" + data.orderNumber()
                            : "Seu pedido";
                    String text =
                        String.format(
                            "%s teve o status atualizado para: %s.",
                            orderLabel, translateOrderStatus(data.newStatus()));
                    Map<String, Object> metadata = new HashMap<>();
                    if (data.orderId() != null) {
                      metadata.put("orderId", data.orderId().toString());
                    }
                    if (data.orderNumber() != null) {
                      metadata.put("orderNumber", data.orderNumber());
                    }
                    metadata.put("previousStatus", data.previousStatus());
                    metadata.put("orderStatus", data.newStatus());

                    MessageEntity savedMessage =
                        messageRepository.save(
                            new MessageEntity(
                                UUID.randomUUID(),
                                conversation,
                                MessageSender.SYSTEM,
                                text,
                                metadata));
                    conversation.touchUpdatedAt();
                    conversationRepository.save(conversation);

                    channelAdapterRegistry
                        .getAdapter(conversation.getChannel())
                        .deliverMessage(conversation, toMessageResponse(savedMessage));
                  });

          processedEventRepository.save(
              new ProcessedEventEntity(
                  event.eventId(),
                  event.eventType() != null
                      ? event.eventType()
                      : EventTypes.ORDER_STATUS_CHANGED_V1,
                  Instant.now()));
        });
  }

  private Optional<ConversationEntity> resolveEventConversation(
      UUID conversationId, UUID tenantId) {
    if (conversationId == null) {
      return Optional.empty();
    }
    if (tenantId != null) {
      Optional<ConversationEntity> matched =
          conversationRepository.findByIdAndRestaurantId(conversationId, tenantId);
      if (matched.isEmpty()) {
        log.warn(
            "Ignoring domain event targeting conversationId={} that does not match tenantId={}",
            conversationId,
            tenantId);
      }
      return matched;
    }
    return conversationRepository.findById(conversationId);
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

  private String translateOrderStatus(String status) {
    if (status == null) {
      return "ATUALIZADO";
    }
    return switch (status) {
      case "PENDING_CONFIRMATION" -> "Aguardando confirmacao";
      case "PLACED" -> "Recebido";
      case "ACCEPTED" -> "Aceito pelo restaurante";
      case "PREPARING" -> "Em preparo";
      case "READY" -> "Pronto";
      case "OUT_FOR_DELIVERY" -> "Saiu para entrega";
      case "DELIVERED" -> "Entregue";
      case "CANCELLED" -> "Cancelado";
      default -> status;
    };
  }

  private MessageResponse toMessageResponse(MessageEntity entity) {
    return new MessageResponse(
        entity.getId(),
        entity.getConversation().getId(),
        entity.getSender(),
        entity.getContent(),
        entity.getMetadata(),
        entity.getCreatedAt());
  }
}
