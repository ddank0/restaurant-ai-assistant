package com.restaurantai.conversation.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.restaurantai.contracts.ChannelType;
import com.restaurantai.contracts.ConversationStatus;
import com.restaurantai.contracts.RoleName;
import com.restaurantai.conversation.channel.ChannelAdapterRegistry;
import com.restaurantai.conversation.channel.WebChannelAdapter;
import com.restaurantai.conversation.channel.WhatsAppAdapter;
import com.restaurantai.conversation.client.IdentityClient;
import com.restaurantai.conversation.client.IdentityClient.PublicRestaurantInfo;
import com.restaurantai.conversation.domain.ConversationAssignmentEntity;
import com.restaurantai.conversation.domain.ConversationEntity;
import com.restaurantai.conversation.domain.ConversationStateMachine;
import com.restaurantai.conversation.domain.CustomerAddressEntity;
import com.restaurantai.conversation.domain.CustomerEntity;
import com.restaurantai.conversation.domain.MessageEntity;
import com.restaurantai.conversation.domain.MessageSender;
import com.restaurantai.conversation.dto.ConversationDtos.AssignConversationRequest;
import com.restaurantai.conversation.dto.ConversationDtos.ConversationRealtimeEvent;
import com.restaurantai.conversation.dto.ConversationDtos.ConversationSummaryResponse;
import com.restaurantai.conversation.dto.ConversationDtos.CreateConversationRequest;
import com.restaurantai.conversation.dto.ConversationDtos.CreateConversationResponse;
import com.restaurantai.conversation.dto.ConversationDtos.CreateCustomerAddressRequest;
import com.restaurantai.conversation.dto.ConversationDtos.CreateCustomerInput;
import com.restaurantai.conversation.dto.ConversationDtos.CustomerAddressResponse;
import com.restaurantai.conversation.dto.ConversationDtos.HandoffRequest;
import com.restaurantai.conversation.dto.ConversationDtos.SendMessageRequest;
import com.restaurantai.conversation.dto.ConversationDtos.UpdateConversationStatusRequest;
import com.restaurantai.conversation.exception.ConversationException;
import com.restaurantai.conversation.messaging.ConversationEventPublisher;
import com.restaurantai.conversation.repository.ConversationAssignmentRepository;
import com.restaurantai.conversation.repository.ConversationRepository;
import com.restaurantai.conversation.repository.CustomerAddressRepository;
import com.restaurantai.conversation.repository.CustomerRepository;
import com.restaurantai.conversation.repository.MessageRepository;
import com.restaurantai.conversation.security.AuthenticatedCaller;
import com.restaurantai.conversation.security.ConversationAccessGuard;
import com.restaurantai.conversation.security.SessionTokenService;
import com.restaurantai.conversation.service.ConversationService.SendMessageResult;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;

class ConversationServiceTest {

  private ConversationRepository conversationRepository;
  private CustomerRepository customerRepository;
  private CustomerAddressRepository customerAddressRepository;
  private MessageRepository messageRepository;
  private ConversationAssignmentRepository assignmentRepository;
  private IdentityClient identityClient;
  private SimpMessagingTemplate messagingTemplate;
  private ConversationEventPublisher eventPublisher;
  private SessionTokenService sessionTokenService;
  private ConversationService conversationService;

  @BeforeEach
  void setUp() {
    conversationRepository = mock(ConversationRepository.class);
    customerRepository = mock(CustomerRepository.class);
    customerAddressRepository = mock(CustomerAddressRepository.class);
    messageRepository = mock(MessageRepository.class);
    assignmentRepository = mock(ConversationAssignmentRepository.class);
    identityClient = mock(IdentityClient.class);
    messagingTemplate = mock(SimpMessagingTemplate.class);
    eventPublisher = mock(ConversationEventPublisher.class);

    sessionTokenService = new SessionTokenService();
    ConversationStateMachine stateMachine = new ConversationStateMachine();
    ConversationAccessGuard accessGuard =
        new ConversationAccessGuard(identityClient, sessionTokenService);
    ChannelAdapterRegistry adapterRegistry =
        new ChannelAdapterRegistry(
            List.of(new WebChannelAdapter(messagingTemplate), new WhatsAppAdapter()));

    conversationService =
        new ConversationService(
            conversationRepository,
            customerRepository,
            customerAddressRepository,
            messageRepository,
            assignmentRepository,
            stateMachine,
            sessionTokenService,
            identityClient,
            accessGuard,
            adapterRegistry,
            eventPublisher);

    when(customerRepository.save(any(CustomerEntity.class))).thenAnswer(inv -> inv.getArgument(0));
    when(conversationRepository.save(any(ConversationEntity.class)))
        .thenAnswer(inv -> inv.getArgument(0));
    when(messageRepository.save(any(MessageEntity.class))).thenAnswer(inv -> inv.getArgument(0));
    when(assignmentRepository.save(any(ConversationAssignmentEntity.class)))
        .thenAnswer(inv -> inv.getArgument(0));
    when(customerAddressRepository.save(any(CustomerAddressEntity.class)))
        .thenAnswer(inv -> inv.getArgument(0));
  }

  @AfterEach
  void tearDown() {
    MDC.clear();
  }

  @Test
  void shouldCreateConversationBySlugGenerateSessionTokenAndWelcomeMessage() {
    UUID restaurantId = UUID.randomUUID();
    when(identityClient.resolveActiveRestaurantBySlug("pizzaria-central"))
        .thenReturn(
            new PublicRestaurantInfo(
                restaurantId, "Pizzaria Central", "pizzaria-central", "ACTIVE"));

    ArgumentCaptor<ConversationEntity> convCaptor =
        ArgumentCaptor.forClass(ConversationEntity.class);
    ArgumentCaptor<MessageEntity> msgCaptor = ArgumentCaptor.forClass(MessageEntity.class);

    CreateConversationResponse response =
        conversationService.createConversation(
            new CreateConversationRequest(
                "pizzaria-central",
                ChannelType.WEB,
                new CreateCustomerInput("Ana Silva", "11999990000", "ana@cliente.com")));

    verify(conversationRepository).save(convCaptor.capture());
    verify(messageRepository).save(msgCaptor.capture());

    ConversationEntity savedConv = convCaptor.getValue();
    assertThat(response.restaurantId()).isEqualTo(restaurantId);
    assertThat(response.restaurantName()).isEqualTo("Pizzaria Central");
    assertThat(response.status()).isEqualTo(ConversationStatus.AI_ACTIVE);
    assertThat(response.sessionToken()).isNotBlank();
    assertThat(savedConv.getSessionTokenHash()).hasSize(64);
    assertThat(savedConv.getSessionTokenHash()).isNotEqualTo(response.sessionToken());
    assertThat(
            sessionTokenService.matches(response.sessionToken(), savedConv.getSessionTokenHash()))
        .isTrue();

    assertThat(msgCaptor.getValue().getSender()).isEqualTo(MessageSender.SYSTEM);
    assertThat(msgCaptor.getValue().getContent()).contains("Pizzaria Central");
  }

  @Test
  void shouldRejectWhatsAppChannelInMvpWithChannelNotAvailable() {
    assertThatThrownBy(
            () ->
                conversationService.createConversation(
                    new CreateConversationRequest(
                        "pizzaria-central",
                        ChannelType.WHATSAPP,
                        new CreateCustomerInput("Joao", "11988887777", null))))
        .isInstanceOf(ConversationException.class)
        .satisfies(
            ex -> {
              ConversationException ce = (ConversationException) ex;
              assertThat(ce.getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
              assertThat(ce.getCode()).isEqualTo("CHANNEL_NOT_AVAILABLE");
            });

    verify(identityClient, never()).resolveActiveRestaurantBySlug(any());
  }

  @Test
  void shouldBlockInvalidSessionTokenAndCrossTenantStaffAccess() {
    UUID restaurantA = UUID.randomUUID();
    UUID restaurantB = UUID.randomUUID();
    CustomerEntity customer =
        new CustomerEntity(UUID.randomUUID(), restaurantA, "Cliente", null, null);
    String validToken = sessionTokenService.generateToken();
    ConversationEntity conversation =
        new ConversationEntity(
            UUID.randomUUID(),
            restaurantA,
            customer,
            ChannelType.WEB,
            ConversationStatus.AI_ACTIVE,
            sessionTokenService.hashToken(validToken));

    when(conversationRepository.findById(conversation.getId()))
        .thenReturn(Optional.of(conversation));

    assertThatThrownBy(
            () -> conversationService.getConversation(conversation.getId(), "token-invalido", null, null))
        .isInstanceOf(ConversationException.class)
        .satisfies(
            ex -> {
              ConversationException ce = (ConversationException) ex;
              assertThat(ce.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
              assertThat(ce.getCode()).isEqualTo("INVALID_CONVERSATION_TOKEN");
            });

    assertThatThrownBy(() -> conversationService.getConversation(conversation.getId(), null, null, null))
        .isInstanceOf(ConversationException.class)
        .satisfies(
            ex -> {
              ConversationException ce = (ConversationException) ex;
              assertThat(ce.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
              assertThat(ce.getCode()).isEqualTo("UNAUTHORIZED");
            });

    AuthenticatedCaller staffRestaurantB =
        new AuthenticatedCaller(UUID.randomUUID(), "staff@b.com", "jwt-b");
    when(identityClient.resolveUserRole(restaurantB, "jwt-b"))
        .thenReturn(RoleName.RESTAURANT_STAFF);

    assertThatThrownBy(
            () ->
                conversationService.getConversation(
                    conversation.getId(), null, restaurantB.toString(), staffRestaurantB))
        .isInstanceOf(ConversationException.class)
        .satisfies(
            ex -> {
              ConversationException ce = (ConversationException) ex;
              assertThat(ce.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
              assertThat(ce.getCode()).isEqualTo("TENANT_ACCESS_DENIED");
            });
  }

  @Test
  void shouldPublishMessageReceivedWhenAiActiveAndSkipAiWhenWaitingOrHumanActive() {
    UUID restaurantId = UUID.randomUUID();
    CustomerEntity customer =
        new CustomerEntity(UUID.randomUUID(), restaurantId, "Maria", "21999991111", null);
    String rawToken = sessionTokenService.generateToken();
    ConversationEntity conversation =
        new ConversationEntity(
            UUID.randomUUID(),
            restaurantId,
            customer,
            ChannelType.WEB,
            ConversationStatus.AI_ACTIVE,
            sessionTokenService.hashToken(rawToken));

    when(conversationRepository.findById(conversation.getId()))
        .thenReturn(Optional.of(conversation));

    SendMessageResult aiResult =
        conversationService.sendMessage(
            conversation.getId(),
            rawToken,
            null,
            null,
            new SendMessageRequest("Quero ver as pizzas", null));

    assertThat(aiResult.httpStatus()).isEqualTo(HttpStatus.ACCEPTED);
    assertThat(aiResult.body().status()).isEqualTo("PROCESSING");
    verify(eventPublisher, times(1))
        .publishMessageReceived(
            eq(restaurantId),
            eq(aiResult.body().messageId()),
            eq(conversation.getId()),
            eq(customer.getId()),
            eq(ChannelType.WEB),
            eq("Quero ver as pizzas"));
    verify(messagingTemplate, times(1))
        .convertAndSend(
            eq(WebChannelAdapter.TOPIC_PREFIX + conversation.getId()),
            any(ConversationRealtimeEvent.class));

    conversation.setStatus(ConversationStatus.WAITING_HUMAN);
    SendMessageResult waitingResult =
        conversationService.sendMessage(
            conversation.getId(),
            rawToken,
            null,
            null,
            new SendMessageRequest("Tem atendente disponivel?", null));

    assertThat(waitingResult.httpStatus()).isEqualTo(HttpStatus.ACCEPTED);
    assertThat(waitingResult.body().status()).isEqualTo("DELIVERED");
    verify(eventPublisher, times(1))
        .publishMessageReceived(any(), any(), any(), any(), any(), any());

    conversation.setStatus(ConversationStatus.HUMAN_ACTIVE);
    SendMessageResult humanResult =
        conversationService.sendMessage(
            conversation.getId(),
            rawToken,
            null,
            null,
            new SendMessageRequest("Obrigado pelo retorno", null));

    assertThat(humanResult.body().status()).isEqualTo("DELIVERED");
    verify(eventPublisher, times(1))
        .publishMessageReceived(any(), any(), any(), any(), any(), any());
  }

  @Test
  void shouldExecuteFullHandoffAssignStaffReplyAndCloseLifecycle() {
    UUID restaurantId = UUID.randomUUID();
    UUID staffUserId = UUID.randomUUID();
    CustomerEntity customer =
        new CustomerEntity(UUID.randomUUID(), restaurantId, "Pedro", null, null);
    String rawToken = sessionTokenService.generateToken();
    ConversationEntity conversation =
        new ConversationEntity(
            UUID.randomUUID(),
            restaurantId,
            customer,
            ChannelType.WEB,
            ConversationStatus.AI_ACTIVE,
            sessionTokenService.hashToken(rawToken));

    List<ConversationAssignmentEntity> openAssignments = new ArrayList<>();

    when(conversationRepository.findById(conversation.getId()))
        .thenReturn(Optional.of(conversation));
    when(conversationRepository.findByIdAndRestaurantId(conversation.getId(), restaurantId))
        .thenReturn(Optional.of(conversation));
    when(assignmentRepository.findByConversationIdAndEndedAtIsNull(conversation.getId()))
        .thenAnswer(
            inv -> openAssignments.stream().filter(a -> a.getEndedAt() == null).toList());
    when(assignmentRepository.save(any(ConversationAssignmentEntity.class)))
        .thenAnswer(
            inv -> {
              ConversationAssignmentEntity entity = inv.getArgument(0);
              if (!openAssignments.contains(entity)) {
                openAssignments.add(entity);
              }
              return entity;
            });

    AuthenticatedCaller staffCaller =
        new AuthenticatedCaller(staffUserId, "staff@rest.com", "staff-jwt");
    when(identityClient.resolveUserRole(restaurantId, "staff-jwt"))
        .thenReturn(RoleName.RESTAURANT_STAFF);

    ConversationSummaryResponse afterHandoff =
        conversationService.requestHandoff(
            conversation.getId(), rawToken, null, null, new HandoffRequest("Duvida sobre alergia"));
    assertThat(afterHandoff.status()).isEqualTo(ConversationStatus.WAITING_HUMAN);

    ConversationSummaryResponse afterAssign =
        conversationService.assignConversation(
            conversation.getId(),
            restaurantId.toString(),
            staffCaller,
            new AssignConversationRequest(null));
    assertThat(afterAssign.status()).isEqualTo(ConversationStatus.HUMAN_ACTIVE);
    assertThat(afterAssign.assignedUserId()).isEqualTo(staffUserId);
    assertThat(openAssignments).hasSize(1);
    assertThat(openAssignments.get(0).getEndedAt()).isNull();

    SendMessageResult staffReply =
        conversationService.sendMessage(
            conversation.getId(),
            null,
            restaurantId.toString(),
            staffCaller,
            new SendMessageRequest("Ola Pedro, posso ajudar com os ingredientes!", null));
    assertThat(staffReply.httpStatus()).isEqualTo(HttpStatus.CREATED);
    assertThat(staffReply.body().sender()).isEqualTo(MessageSender.STAFF);

    ConversationSummaryResponse afterClose =
        conversationService.updateStatus(
            conversation.getId(),
            restaurantId.toString(),
            staffCaller,
            new UpdateConversationStatusRequest(ConversationStatus.CLOSED));
    assertThat(afterClose.status()).isEqualTo(ConversationStatus.CLOSED);
    assertThat(afterClose.assignedUserId()).isNull();
    assertThat(afterClose.closedAt()).isNotNull();
    assertThat(openAssignments.get(0).getEndedAt()).isNotNull();

    assertThatThrownBy(
            () ->
                conversationService.sendMessage(
                    conversation.getId(),
                    rawToken,
                    null,
                    null,
                    new SendMessageRequest("Mensagem apos fechar", null)))
        .isInstanceOf(ConversationException.class)
        .satisfies(
            ex -> {
              ConversationException ce = (ConversationException) ex;
              assertThat(ce.getStatus()).isEqualTo(HttpStatus.CONFLICT);
              assertThat(ce.getCode()).isEqualTo("CONVERSATION_CLOSED");
            });
  }

  @Test
  void shouldSaveAndListCustomerAddressesUsingConversationToken() {
    UUID restaurantId = UUID.randomUUID();
    CustomerEntity customer =
        new CustomerEntity(UUID.randomUUID(), restaurantId, "Carla", "11977776666", null);
    String rawToken = sessionTokenService.generateToken();
    ConversationEntity conversation =
        new ConversationEntity(
            UUID.randomUUID(),
            restaurantId,
            customer,
            ChannelType.WEB,
            ConversationStatus.AI_ACTIVE,
            sessionTokenService.hashToken(rawToken));

    when(conversationRepository.findById(conversation.getId()))
        .thenReturn(Optional.of(conversation));

    CustomerAddressResponse created =
        conversationService.addCustomerAddress(
            conversation.getId(),
            rawToken,
            null,
            null,
            new CreateCustomerAddressRequest(
                "Av. Paulista", "1000", "Apto 42", "Bela Vista", "Sao Paulo", "SP", "01310-100"));

    assertThat(created.customerId()).isEqualTo(customer.getId());
    assertThat(created.street()).isEqualTo("Av. Paulista");

    when(customerAddressRepository.findByCustomerId(customer.getId()))
        .thenReturn(
            List.of(
                new CustomerAddressEntity(
                    created.id(),
                    customer,
                    "Av. Paulista",
                    "1000",
                    "Apto 42",
                    "Bela Vista",
                    "Sao Paulo",
                    "SP",
                    "01310-100")));

    List<CustomerAddressResponse> listed =
        conversationService.listCustomerAddresses(conversation.getId(), rawToken, null, null);
    assertThat(listed).hasSize(1);
    assertThat(listed.get(0).postalCode()).isEqualTo("01310-100");
  }
}
