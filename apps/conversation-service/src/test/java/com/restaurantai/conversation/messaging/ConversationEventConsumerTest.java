package com.restaurantai.conversation.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.restaurantai.contracts.ChannelType;
import com.restaurantai.contracts.ConversationStatus;
import com.restaurantai.conversation.channel.ChannelAdapterRegistry;
import com.restaurantai.conversation.channel.WebChannelAdapter;
import com.restaurantai.conversation.channel.WhatsAppAdapter;
import com.restaurantai.conversation.domain.ConversationEntity;
import com.restaurantai.conversation.domain.CustomerEntity;
import com.restaurantai.conversation.domain.MessageEntity;
import com.restaurantai.conversation.domain.MessageSender;
import com.restaurantai.conversation.domain.ProcessedEventEntity;
import com.restaurantai.conversation.dto.ConversationDtos.ConversationRealtimeEvent;
import com.restaurantai.conversation.repository.ConversationRepository;
import com.restaurantai.conversation.repository.MessageRepository;
import com.restaurantai.conversation.repository.ProcessedEventRepository;
import com.restaurantai.events.DomainEvent;
import com.restaurantai.events.EventTypes;
import com.restaurantai.events.MessageProcessedV1Data;
import com.restaurantai.events.OrderCreatedV1Data;
import com.restaurantai.events.OrderStatusChangedV1Data;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.messaging.simp.SimpMessagingTemplate;

class ConversationEventConsumerTest {

  private ObjectMapper objectMapper;
  private ProcessedEventRepository processedEventRepository;
  private ConversationRepository conversationRepository;
  private MessageRepository messageRepository;
  private SimpMessagingTemplate messagingTemplate;
  private ConversationEventConsumer consumer;
  private Set<UUID> processedIds;

  @BeforeEach
  void setUp() {
    objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
    processedEventRepository = mock(ProcessedEventRepository.class);
    conversationRepository = mock(ConversationRepository.class);
    messageRepository = mock(MessageRepository.class);
    messagingTemplate = mock(SimpMessagingTemplate.class);
    processedIds = new HashSet<>();

    when(processedEventRepository.existsById(any(UUID.class)))
        .thenAnswer(inv -> processedIds.contains(inv.<UUID>getArgument(0)));
    when(processedEventRepository.save(any(ProcessedEventEntity.class)))
        .thenAnswer(
            inv -> {
              ProcessedEventEntity entity = inv.getArgument(0);
              processedIds.add(entity.getEventId());
              return entity;
            });
    when(messageRepository.save(any(MessageEntity.class))).thenAnswer(inv -> inv.getArgument(0));
    when(conversationRepository.save(any(ConversationEntity.class)))
        .thenAnswer(inv -> inv.getArgument(0));

    ChannelAdapterRegistry registry =
        new ChannelAdapterRegistry(
            List.of(new WebChannelAdapter(messagingTemplate), new WhatsAppAdapter()));

    consumer =
        new ConversationEventConsumer(
            objectMapper,
            processedEventRepository,
            conversationRepository,
            messageRepository,
            registry);
  }

  @Test
  void shouldPersistAiReplyDeliverViaWebSocketAndIgnoreDuplicateMessageProcessedEvent()
      throws Exception {
    UUID restaurantId = UUID.randomUUID();
    UUID conversationId = UUID.randomUUID();
    UUID eventId = UUID.randomUUID();
    UUID replyToMessageId = UUID.randomUUID();

    CustomerEntity customer =
        new CustomerEntity(UUID.randomUUID(), restaurantId, "Lucas", null, null);
    ConversationEntity conversation =
        new ConversationEntity(
            conversationId,
            restaurantId,
            customer,
            ChannelType.WEB,
            ConversationStatus.AI_ACTIVE,
            "hash");

    when(conversationRepository.findByIdAndRestaurantId(conversationId, restaurantId))
        .thenReturn(Optional.of(conversation));

    DomainEvent<MessageProcessedV1Data> event =
        new DomainEvent<>(
            eventId,
            EventTypes.MESSAGE_PROCESSED_V1,
            Instant.now(),
            "ai-service",
            "corr-1",
            restaurantId,
            new MessageProcessedV1Data(
                conversationId, "Temos pizza Margherita por R$ 45,00!", replyToMessageId));

    byte[] jsonBytes = objectMapper.writeValueAsString(event).getBytes(StandardCharsets.UTF_8);
    Message amqpMessage = new Message(jsonBytes, new MessageProperties());

    consumer.onMessageProcessed(amqpMessage);
    // Reenvio duplicado do mesmo evento deve ser ignorado
    consumer.onMessageProcessed(amqpMessage);

    ArgumentCaptor<MessageEntity> msgCaptor = ArgumentCaptor.forClass(MessageEntity.class);
    verify(messageRepository, times(1)).save(msgCaptor.capture());
    assertThat(msgCaptor.getValue().getSender()).isEqualTo(MessageSender.AI);
    assertThat(msgCaptor.getValue().getContent()).contains("Margherita");

    verify(messagingTemplate, times(1))
        .convertAndSend(
            eq(WebChannelAdapter.TOPIC_PREFIX + conversationId),
            any(ConversationRealtimeEvent.class));
    assertThat(processedIds).contains(eventId);
  }

  @Test
  void shouldDeliverOrderCreatedAndStatusChangedNotificationsIdempotently() throws Exception {
    UUID restaurantId = UUID.randomUUID();
    UUID conversationId = UUID.randomUUID();
    UUID orderId = UUID.randomUUID();

    CustomerEntity customer =
        new CustomerEntity(UUID.randomUUID(), restaurantId, "Marina", null, null);
    ConversationEntity conversation =
        new ConversationEntity(
            conversationId,
            restaurantId,
            customer,
            ChannelType.WEB,
            ConversationStatus.AI_ACTIVE,
            "hash");

    when(conversationRepository.findByIdAndRestaurantId(conversationId, restaurantId))
        .thenReturn(Optional.of(conversation));

    DomainEvent<OrderCreatedV1Data> createdEvent =
        new DomainEvent<>(
            UUID.randomUUID(),
            EventTypes.ORDER_CREATED_V1,
            Instant.now(),
            "order-service",
            "corr-order-1",
            restaurantId,
            new OrderCreatedV1Data(
                orderId, 1001, new BigDecimal("62.90"), "PLACED", conversationId));

    Message createdAmqp =
        new Message(
            objectMapper.writeValueAsBytes(createdEvent), new MessageProperties());
    consumer.onOrderEvent(createdAmqp);
    consumer.onOrderEvent(createdAmqp);

    DomainEvent<OrderStatusChangedV1Data> statusEvent =
        new DomainEvent<>(
            UUID.randomUUID(),
            EventTypes.ORDER_STATUS_CHANGED_V1,
            Instant.now(),
            "order-service",
            "corr-order-2",
            restaurantId,
            new OrderStatusChangedV1Data(
                orderId, "ACCEPTED", "PREPARING", conversationId, 1001));

    Message statusAmqp =
        new Message(
            objectMapper.writeValueAsBytes(statusEvent), new MessageProperties());
    consumer.onOrderEvent(statusAmqp);
    consumer.onOrderEvent(statusAmqp);

    ArgumentCaptor<MessageEntity> msgCaptor = ArgumentCaptor.forClass(MessageEntity.class);
    verify(messageRepository, times(2)).save(msgCaptor.capture());

    List<MessageEntity> savedMessages = msgCaptor.getAllValues();
    assertThat(savedMessages.get(0).getSender()).isEqualTo(MessageSender.SYSTEM);
    assertThat(savedMessages.get(0).getContent()).contains("Pedido #1001").contains("62.90");
    assertThat(savedMessages.get(1).getSender()).isEqualTo(MessageSender.SYSTEM);
    assertThat(savedMessages.get(1).getContent()).contains("Pedido #1001").contains("Em preparo");

    verify(messagingTemplate, times(2))
        .convertAndSend(
            eq(WebChannelAdapter.TOPIC_PREFIX + conversationId),
            any(ConversationRealtimeEvent.class));
  }

  @Test
  void shouldIgnoreCrossTenantOrderEventTargetingAnotherRestaurantConversation() throws Exception {
    UUID restaurantA = UUID.randomUUID();
    UUID restaurantB = UUID.randomUUID();
    UUID conversationInA = UUID.randomUUID();

    when(conversationRepository.findByIdAndRestaurantId(conversationInA, restaurantB))
        .thenReturn(Optional.empty());

    DomainEvent<OrderCreatedV1Data> forgedCrossTenantEvent =
        new DomainEvent<>(
            UUID.randomUUID(),
            EventTypes.ORDER_CREATED_V1,
            Instant.now(),
            "order-service",
            "corr-cross-tenant",
            restaurantB,
            new OrderCreatedV1Data(
                UUID.randomUUID(), 9999, new BigDecimal("19.90"), "PLACED", conversationInA));

    Message amqp =
        new Message(
            objectMapper.writeValueAsBytes(forgedCrossTenantEvent), new MessageProperties());
    consumer.onOrderEvent(amqp);

    verify(messageRepository, times(0)).save(any());
    verify(messagingTemplate, times(0))
        .convertAndSend(eq(WebChannelAdapter.TOPIC_PREFIX + conversationInA), any(Object.class));
    assertThat(processedIds).contains(forgedCrossTenantEvent.eventId());
  }
}
