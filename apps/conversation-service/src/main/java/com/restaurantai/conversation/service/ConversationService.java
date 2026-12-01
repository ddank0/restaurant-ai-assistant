package com.restaurantai.conversation.service;

import com.restaurantai.contracts.ChannelType;
import com.restaurantai.contracts.ConversationStatus;
import com.restaurantai.conversation.channel.ChannelAdapter;
import com.restaurantai.conversation.channel.ChannelAdapterRegistry;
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
import com.restaurantai.conversation.dto.ConversationDtos.ConversationSummaryResponse;
import com.restaurantai.conversation.dto.ConversationDtos.CreateConversationRequest;
import com.restaurantai.conversation.dto.ConversationDtos.CreateConversationResponse;
import com.restaurantai.conversation.dto.ConversationDtos.CreateCustomerAddressRequest;
import com.restaurantai.conversation.dto.ConversationDtos.CreateCustomerInput;
import com.restaurantai.conversation.dto.ConversationDtos.CustomerAddressResponse;
import com.restaurantai.conversation.dto.ConversationDtos.CustomerSummaryResponse;
import com.restaurantai.conversation.dto.ConversationDtos.HandoffRequest;
import com.restaurantai.conversation.dto.ConversationDtos.InternalConversationContextResponse;
import com.restaurantai.conversation.dto.ConversationDtos.MessageResponse;
import com.restaurantai.conversation.dto.ConversationDtos.SendMessageAckResponse;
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
import com.restaurantai.conversation.security.ConversationAccessGuard.AccessContext;
import com.restaurantai.conversation.security.SessionTokenService;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ConversationService {

  private final ConversationRepository conversationRepository;
  private final CustomerRepository customerRepository;
  private final CustomerAddressRepository customerAddressRepository;
  private final MessageRepository messageRepository;
  private final ConversationAssignmentRepository assignmentRepository;
  private final ConversationStateMachine stateMachine;
  private final SessionTokenService sessionTokenService;
  private final IdentityClient identityClient;
  private final ConversationAccessGuard accessGuard;
  private final ChannelAdapterRegistry channelAdapterRegistry;
  private final ConversationEventPublisher eventPublisher;

  public ConversationService(
      ConversationRepository conversationRepository,
      CustomerRepository customerRepository,
      CustomerAddressRepository customerAddressRepository,
      MessageRepository messageRepository,
      ConversationAssignmentRepository assignmentRepository,
      ConversationStateMachine stateMachine,
      SessionTokenService sessionTokenService,
      IdentityClient identityClient,
      ConversationAccessGuard accessGuard,
      ChannelAdapterRegistry channelAdapterRegistry,
      ConversationEventPublisher eventPublisher) {
    this.conversationRepository = conversationRepository;
    this.customerRepository = customerRepository;
    this.customerAddressRepository = customerAddressRepository;
    this.messageRepository = messageRepository;
    this.assignmentRepository = assignmentRepository;
    this.stateMachine = stateMachine;
    this.sessionTokenService = sessionTokenService;
    this.identityClient = identityClient;
    this.accessGuard = accessGuard;
    this.channelAdapterRegistry = channelAdapterRegistry;
    this.eventPublisher = eventPublisher;
  }

  @Transactional
  public CreateConversationResponse createConversation(CreateConversationRequest request) {
    ChannelType channel = request.channel() != null ? request.channel() : ChannelType.WEB;
    ChannelAdapter adapter = channelAdapterRegistry.getAdapter(channel);
    adapter.ensureAvailable();

    PublicRestaurantInfo restaurant =
        identityClient.resolveActiveRestaurantBySlug(request.restaurantSlug());
    UUID restaurantId = restaurant.id();
    MDC.put("tenantId", restaurantId.toString());

    CreateCustomerInput customerInput = request.customer();
    String name =
        customerInput != null ? normalizeOptional(customerInput.name()) : null;
    String phone =
        customerInput != null ? normalizeOptional(customerInput.phone()) : null;
    String email =
        customerInput != null && customerInput.email() != null
            ? normalizeOptional(customerInput.email().toLowerCase())
            : null;

    CustomerEntity customer =
        customerRepository.save(new CustomerEntity(UUID.randomUUID(), restaurantId, name, phone, email));

    String rawSessionToken = sessionTokenService.generateToken();
    String tokenHash = sessionTokenService.hashToken(rawSessionToken);

    ConversationEntity conversation =
        conversationRepository.save(
            new ConversationEntity(
                UUID.randomUUID(),
                restaurantId,
                customer,
                channel,
                ConversationStatus.AI_ACTIVE,
                tokenHash));

    String welcomeText =
        String.format(
            "Bem-vindo ao atendimento de %s! Envie sua mensagem para consultar o cardapio ou fazer seu pedido.",
            restaurant.name());
    messageRepository.save(
        new MessageEntity(
            UUID.randomUUID(), conversation, MessageSender.SYSTEM, welcomeText, null));

    return new CreateConversationResponse(
        conversation.getId(),
        restaurantId,
        restaurant.name(),
        conversation.getChannel(),
        conversation.getStatus(),
        rawSessionToken,
        toCustomerSummary(customer),
        conversation.getCreatedAt());
  }

  @Transactional(readOnly = true)
  public List<ConversationSummaryResponse> listConversations(
      String tenantHeader, AuthenticatedCaller caller, ConversationStatus status) {
    UUID restaurantId = accessGuard.requireMember(tenantHeader, caller);
    List<ConversationEntity> conversations =
        status != null
            ? conversationRepository.findByRestaurantIdAndStatusOrderByUpdatedAtDesc(
                restaurantId, status)
            : conversationRepository.findByRestaurantIdOrderByUpdatedAtDesc(restaurantId);

    return conversations.stream().map(this::toConversationSummary).toList();
  }

  @Transactional(readOnly = true)
  public ConversationSummaryResponse getConversation(
      UUID conversationId,
      String conversationToken,
      String tenantHeader,
      AuthenticatedCaller caller) {
    ConversationEntity conversation = findConversationOrThrow(conversationId);
    accessGuard.authorizeHybridAccess(conversation, conversationToken, tenantHeader, caller);
    return toConversationSummary(conversation);
  }

  @Transactional(readOnly = true)
  public List<MessageResponse> listMessages(
      UUID conversationId,
      String conversationToken,
      String tenantHeader,
      AuthenticatedCaller caller) {
    ConversationEntity conversation = findConversationOrThrow(conversationId);
    accessGuard.authorizeHybridAccess(conversation, conversationToken, tenantHeader, caller);

    return messageRepository.findByConversationIdOrderByCreatedAtAsc(conversationId).stream()
        .map(this::toMessageResponse)
        .toList();
  }

  @Transactional
  public SendMessageResult sendMessage(
      UUID conversationId,
      String conversationToken,
      String tenantHeader,
      AuthenticatedCaller caller,
      SendMessageRequest request) {
    ConversationEntity conversation = findConversationOrThrow(conversationId);
    AccessContext access =
        accessGuard.authorizeHybridAccess(conversation, conversationToken, tenantHeader, caller);

    if (conversation.getStatus() == ConversationStatus.CLOSED) {
      throw new ConversationException(
          HttpStatus.CONFLICT,
          "CONVERSATION_CLOSED",
          "Cannot send messages to a closed conversation");
    }

    String trimmedContent = request.content().trim();
    ChannelAdapter adapter = channelAdapterRegistry.getAdapter(conversation.getChannel());

    if (access.isCustomer()) {
      if (conversation.getStatus() == ConversationStatus.OPEN) {
        conversation.setStatus(ConversationStatus.AI_ACTIVE);
      } else {
        conversation.touchUpdatedAt();
      }
      conversationRepository.save(conversation);

      MessageEntity savedMessage =
          messageRepository.save(
              new MessageEntity(
                  UUID.randomUUID(),
                  conversation,
                  MessageSender.CUSTOMER,
                  trimmedContent,
                  request.metadata()));

      MessageResponse messageResponse = toMessageResponse(savedMessage);
      adapter.deliverMessage(conversation, messageResponse);

      if (conversation.getStatus() == ConversationStatus.AI_ACTIVE) {
        eventPublisher.publishMessageReceived(
            conversation.getRestaurantId(),
            savedMessage.getId(),
            conversation.getId(),
            conversation.getCustomer().getId(),
            conversation.getChannel(),
            trimmedContent);

        return new SendMessageResult(
            HttpStatus.ACCEPTED,
            new SendMessageAckResponse(
                savedMessage.getId(),
                conversation.getId(),
                "PROCESSING",
                savedMessage.getSender(),
                savedMessage.getContent(),
                savedMessage.getCreatedAt()));
      }

      return new SendMessageResult(
          HttpStatus.ACCEPTED,
          new SendMessageAckResponse(
              savedMessage.getId(),
              conversation.getId(),
              "DELIVERED",
              savedMessage.getSender(),
              savedMessage.getContent(),
              savedMessage.getCreatedAt()));
    }

    Map<String, Object> staffMetadata =
        request.metadata() != null ? new HashMap<>(request.metadata()) : new HashMap<>();
    staffMetadata.put("staffUserId", access.caller().userId().toString());

    conversation.touchUpdatedAt();
    conversationRepository.save(conversation);

    MessageEntity savedMessage =
        messageRepository.save(
            new MessageEntity(
                UUID.randomUUID(),
                conversation,
                MessageSender.STAFF,
                trimmedContent,
                staffMetadata));

    MessageResponse messageResponse = toMessageResponse(savedMessage);
    adapter.deliverMessage(conversation, messageResponse);

    return new SendMessageResult(
        HttpStatus.CREATED,
        new SendMessageAckResponse(
            savedMessage.getId(),
            conversation.getId(),
            "DELIVERED",
            savedMessage.getSender(),
            savedMessage.getContent(),
            savedMessage.getCreatedAt()));
  }

  @Transactional
  public ConversationSummaryResponse requestHandoff(
      UUID conversationId,
      String conversationToken,
      String tenantHeader,
      AuthenticatedCaller caller,
      HandoffRequest request) {
    ConversationEntity conversation = findConversationOrThrow(conversationId);
    accessGuard.authorizeHybridAccess(conversation, conversationToken, tenantHeader, caller);

    if (conversation.getStatus() == ConversationStatus.WAITING_HUMAN) {
      return toConversationSummary(conversation);
    }

    stateMachine.validateTransition(conversation.getStatus(), ConversationStatus.WAITING_HUMAN);

    endActiveAssignments(conversationId);
    conversation.setAssignedUserId(null);
    conversation.setStatus(ConversationStatus.WAITING_HUMAN);
    ConversationEntity savedConversation = conversationRepository.save(conversation);

    Map<String, Object> metadata =
        request != null && request.reason() != null && !request.reason().isBlank()
            ? Map.of("reason", request.reason().trim())
            : null;
    MessageEntity systemMsg =
        messageRepository.save(
            new MessageEntity(
                UUID.randomUUID(),
                savedConversation,
                MessageSender.SYSTEM,
                "Transferindo para atendimento humano. Um atendente assumira a conversa em instantes.",
                metadata));

    ChannelAdapter adapter = channelAdapterRegistry.getAdapter(savedConversation.getChannel());
    adapter.deliverMessage(savedConversation, toMessageResponse(systemMsg));
    adapter.notifyStatusChanged(savedConversation);

    return toConversationSummary(savedConversation);
  }

  @Transactional
  public ConversationSummaryResponse assignConversation(
      UUID conversationId,
      String tenantHeader,
      AuthenticatedCaller caller,
      AssignConversationRequest request) {
    UUID restaurantId = accessGuard.requireMember(tenantHeader, caller);
    ConversationEntity conversation = findTenantConversationOrThrow(conversationId, restaurantId);

    if (conversation.getStatus() == ConversationStatus.CLOSED) {
      throw new ConversationException(
          HttpStatus.CONFLICT, "CONVERSATION_CLOSED", "Cannot assign a closed conversation");
    }

    UUID assigneeUserId =
        request != null && request.userId() != null ? request.userId() : caller.userId();
    if (!assigneeUserId.equals(caller.userId())) {
      identityClient.verifyMemberBelongsToRestaurant(
          restaurantId, assigneeUserId, caller.rawToken());
    }

    if (conversation.getStatus() != ConversationStatus.HUMAN_ACTIVE) {
      stateMachine.validateTransition(conversation.getStatus(), ConversationStatus.HUMAN_ACTIVE);
    }

    Instant now = Instant.now();
    endActiveAssignments(conversationId);
    assignmentRepository.save(
        new ConversationAssignmentEntity(UUID.randomUUID(), conversation, assigneeUserId, now));

    conversation.setAssignedUserId(assigneeUserId);
    conversation.setStatus(ConversationStatus.HUMAN_ACTIVE);
    ConversationEntity savedConversation = conversationRepository.save(conversation);

    MessageEntity systemMsg =
        messageRepository.save(
            new MessageEntity(
                UUID.randomUUID(),
                savedConversation,
                MessageSender.SYSTEM,
                "Um atendente assumiu a conversa.",
                Map.of("assignedUserId", assigneeUserId.toString())));

    ChannelAdapter adapter = channelAdapterRegistry.getAdapter(savedConversation.getChannel());
    adapter.deliverMessage(savedConversation, toMessageResponse(systemMsg));
    adapter.notifyStatusChanged(savedConversation);

    return toConversationSummary(savedConversation);
  }

  @Transactional
  public ConversationSummaryResponse updateStatus(
      UUID conversationId,
      String tenantHeader,
      AuthenticatedCaller caller,
      UpdateConversationStatusRequest request) {
    UUID restaurantId = accessGuard.requireMember(tenantHeader, caller);
    ConversationEntity conversation = findTenantConversationOrThrow(conversationId, restaurantId);

    ConversationStatus target = request.status();
    stateMachine.validateTransition(conversation.getStatus(), target);

    if (target == ConversationStatus.AI_ACTIVE
        || target == ConversationStatus.WAITING_HUMAN
        || target == ConversationStatus.CLOSED) {
      endActiveAssignments(conversationId);
      conversation.setAssignedUserId(null);
    }

    if (target == ConversationStatus.HUMAN_ACTIVE && conversation.getAssignedUserId() == null) {
      Instant now = Instant.now();
      assignmentRepository.save(
          new ConversationAssignmentEntity(
              UUID.randomUUID(), conversation, caller.userId(), now));
      conversation.setAssignedUserId(caller.userId());
    }

    conversation.setStatus(target);
    if (target == ConversationStatus.CLOSED) {
      conversation.setClosedAt(Instant.now());
    }

    ConversationEntity savedConversation = conversationRepository.save(conversation);
    ChannelAdapter adapter = channelAdapterRegistry.getAdapter(savedConversation.getChannel());

    String systemNotification =
        switch (target) {
          case CLOSED -> "Conversa encerrada pelo estabelecimento.";
          case AI_ACTIVE -> "Atendimento automatico por IA reativado.";
          case WAITING_HUMAN -> "Conversa aguardando atendente humano.";
          default -> null;
        };

    if (systemNotification != null) {
      MessageEntity systemMsg =
          messageRepository.save(
              new MessageEntity(
                  UUID.randomUUID(),
                  savedConversation,
                  MessageSender.SYSTEM,
                  systemNotification,
                  null));
      adapter.deliverMessage(savedConversation, toMessageResponse(systemMsg));
    }

    adapter.notifyStatusChanged(savedConversation);
    return toConversationSummary(savedConversation);
  }

  @Transactional
  public CustomerAddressResponse addCustomerAddress(
      UUID conversationId,
      String conversationToken,
      String tenantHeader,
      AuthenticatedCaller caller,
      CreateCustomerAddressRequest request) {
    ConversationEntity conversation = findConversationOrThrow(conversationId);
    accessGuard.authorizeHybridAccess(conversation, conversationToken, tenantHeader, caller);

    CustomerAddressEntity saved =
        customerAddressRepository.save(
            new CustomerAddressEntity(
                UUID.randomUUID(),
                conversation.getCustomer(),
                request.street().trim(),
                request.number().trim(),
                normalizeOptional(request.complement()),
                normalizeOptional(request.district()),
                request.city().trim(),
                request.state().trim(),
                request.postalCode().trim()));

    return toCustomerAddressResponse(saved);
  }

  @Transactional(readOnly = true)
  public List<CustomerAddressResponse> listCustomerAddresses(
      UUID conversationId,
      String conversationToken,
      String tenantHeader,
      AuthenticatedCaller caller) {
    ConversationEntity conversation = findConversationOrThrow(conversationId);
    accessGuard.authorizeHybridAccess(conversation, conversationToken, tenantHeader, caller);

    return customerAddressRepository.findByCustomerId(conversation.getCustomer().getId()).stream()
        .map(ConversationService::toCustomerAddressResponse)
        .toList();
  }

  @Transactional(readOnly = true)
  public InternalConversationContextResponse getInternalConversationContext(
      UUID restaurantId, UUID conversationId) {
    MDC.put("tenantId", restaurantId.toString());
    ConversationEntity conversation = findTenantConversationOrThrow(conversationId, restaurantId);
    UUID customerId = conversation.getCustomer().getId();

    List<CustomerAddressResponse> addresses =
        customerAddressRepository.findByCustomerId(customerId).stream()
            .map(ConversationService::toCustomerAddressResponse)
            .toList();

    List<MessageEntity> latestDesc =
        messageRepository.findTop20ByConversationIdOrderByCreatedAtDesc(conversationId);
    java.util.ArrayList<MessageEntity> chronological = new java.util.ArrayList<>(latestDesc);
    java.util.Collections.reverse(chronological);

    List<MessageResponse> recentMessages =
        chronological.stream().map(this::toMessageResponse).toList();

    return new InternalConversationContextResponse(
        conversation.getId(),
        conversation.getRestaurantId(),
        customerId,
        conversation.getStatus(),
        addresses,
        recentMessages);
  }

  private void endActiveAssignments(UUID conversationId) {
    Instant now = Instant.now();
    List<ConversationAssignmentEntity> openAssignments =
        assignmentRepository.findByConversationIdAndEndedAtIsNull(conversationId);
    for (ConversationAssignmentEntity assignment : openAssignments) {
      assignment.setEndedAt(now);
      assignmentRepository.save(assignment);
    }
  }

  private ConversationEntity findConversationOrThrow(UUID conversationId) {
    return conversationRepository
        .findById(conversationId)
        .orElseThrow(
            () ->
                new ConversationException(
                    HttpStatus.NOT_FOUND, "CONVERSATION_NOT_FOUND", "Conversation not found"));
  }

  private ConversationEntity findTenantConversationOrThrow(UUID conversationId, UUID restaurantId) {
    return conversationRepository
        .findByIdAndRestaurantId(conversationId, restaurantId)
        .orElseThrow(
            () ->
                new ConversationException(
                    HttpStatus.NOT_FOUND,
                    "CONVERSATION_NOT_FOUND",
                    "Conversation not found for this restaurant"));
  }

  private String normalizeOptional(String value) {
    if (value == null) {
      return null;
    }
    String trimmed = value.trim();
    return trimmed.isEmpty() ? null : trimmed;
  }

  static CustomerSummaryResponse toCustomerSummary(CustomerEntity customer) {
    return new CustomerSummaryResponse(
        customer.getId(),
        customer.getRestaurantId(),
        customer.getName(),
        customer.getPhone(),
        customer.getEmail(),
        customer.getCreatedAt());
  }

  static CustomerAddressResponse toCustomerAddressResponse(CustomerAddressEntity entity) {
    return new CustomerAddressResponse(
        entity.getId(),
        entity.getCustomer().getId(),
        entity.getStreet(),
        entity.getNumber(),
        entity.getComplement(),
        entity.getDistrict(),
        entity.getCity(),
        entity.getState(),
        entity.getPostalCode());
  }

  private ConversationSummaryResponse toConversationSummary(ConversationEntity conversation) {
    return new ConversationSummaryResponse(
        conversation.getId(),
        conversation.getRestaurantId(),
        toCustomerSummary(conversation.getCustomer()),
        conversation.getChannel(),
        conversation.getStatus(),
        conversation.getAssignedUserId(),
        conversation.getCreatedAt(),
        conversation.getUpdatedAt(),
        conversation.getClosedAt());
  }

  private MessageResponse toMessageResponse(MessageEntity message) {
    return new MessageResponse(
        message.getId(),
        message.getConversation().getId(),
        message.getSender(),
        message.getContent(),
        message.getMetadata(),
        message.getCreatedAt());
  }

  public record SendMessageResult(HttpStatus httpStatus, SendMessageAckResponse body) {}
}
