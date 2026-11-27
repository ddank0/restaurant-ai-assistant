package com.restaurantai.conversation.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.restaurantai.contracts.ChannelType;
import com.restaurantai.contracts.ConversationStatus;
import com.restaurantai.contracts.HttpHeadersConstants;
import com.restaurantai.contracts.RoleName;
import com.restaurantai.conversation.channel.WebChannelAdapter;
import com.restaurantai.conversation.client.IdentityClient;
import com.restaurantai.conversation.domain.ConversationEntity;
import com.restaurantai.conversation.domain.CustomerEntity;
import com.restaurantai.conversation.repository.ConversationRepository;
import com.restaurantai.conversation.security.ConversationAccessGuard;
import com.restaurantai.conversation.security.ConversationJwtProperties;
import com.restaurantai.conversation.security.ConversationJwtTokenValidator;
import com.restaurantai.conversation.security.SessionTokenService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.HashMap;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.access.AccessDeniedException;

class ConversationStompChannelInterceptorTest {

  private static final String SECRET =
      "dev-only-jwt-secret-key-change-in-production-minimum-32-chars";
  private static final String ISSUER = "restaurant-ai-identity";

  private ConversationRepository conversationRepository;
  private IdentityClient identityClient;
  private SessionTokenService sessionTokenService;
  private ConversationStompChannelInterceptor interceptor;

  @BeforeEach
  void setUp() {
    conversationRepository = mock(ConversationRepository.class);
    identityClient = mock(IdentityClient.class);
    sessionTokenService = new SessionTokenService();
    ConversationJwtTokenValidator jwtValidator =
        new ConversationJwtTokenValidator(new ConversationJwtProperties(SECRET, ISSUER));
    ConversationAccessGuard accessGuard =
        new ConversationAccessGuard(identityClient, sessionTokenService);

    interceptor =
        new ConversationStompChannelInterceptor(
            conversationRepository, sessionTokenService, jwtValidator, accessGuard);
  }

  @Test
  void shouldAllowStompSubscribeWithValidConversationTokenAndRejectInvalidToken() {
    UUID restaurantId = UUID.randomUUID();
    UUID conversationId = UUID.randomUUID();
    String rawToken = sessionTokenService.generateToken();

    ConversationEntity conversation =
        new ConversationEntity(
            conversationId,
            restaurantId,
            new CustomerEntity(UUID.randomUUID(), restaurantId, "Cliente", null, null),
            ChannelType.WEB,
            ConversationStatus.AI_ACTIVE,
            sessionTokenService.hashToken(rawToken));

    when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));

    Message<byte[]> validSubscribe =
        buildSubscribeMessage(
            WebChannelAdapter.TOPIC_PREFIX + conversationId,
            HttpHeadersConstants.CONVERSATION_TOKEN,
            rawToken);

    assertThat(interceptor.preSend(validSubscribe, mock(MessageChannel.class))).isNotNull();

    Message<byte[]> invalidSubscribe =
        buildSubscribeMessage(
            WebChannelAdapter.TOPIC_PREFIX + conversationId,
            HttpHeadersConstants.CONVERSATION_TOKEN,
            "token-errado");

    assertThatThrownBy(() -> interceptor.preSend(invalidSubscribe, mock(MessageChannel.class)))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  void shouldAllowStompSubscribeWithValidStaffJwtAndRejectUnauthorized() {
    UUID restaurantId = UUID.randomUUID();
    UUID conversationId = UUID.randomUUID();
    UUID staffUserId = UUID.randomUUID();

    ConversationEntity conversation =
        new ConversationEntity(
            conversationId,
            restaurantId,
            new CustomerEntity(UUID.randomUUID(), restaurantId, "Cliente", null, null),
            ChannelType.WEB,
            ConversationStatus.WAITING_HUMAN,
            sessionTokenService.hashToken(sessionTokenService.generateToken()));

    when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));

    String jwt =
        Jwts.builder()
            .subject(staffUserId.toString())
            .issuer(ISSUER)
            .claim("email", "staff@rest.com")
            .issuedAt(Date.from(Instant.now()))
            .expiration(Date.from(Instant.now().plusSeconds(600)))
            .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
            .compact();

    when(identityClient.resolveUserRole(restaurantId, jwt)).thenReturn(RoleName.RESTAURANT_STAFF);

    Message<byte[]> staffSubscribe =
        buildSubscribeMessage(
            WebChannelAdapter.TOPIC_PREFIX + conversationId,
            HttpHeaders.AUTHORIZATION,
            "Bearer " + jwt);

    assertThat(interceptor.preSend(staffSubscribe, mock(MessageChannel.class))).isNotNull();

    StompHeaderAccessor unauthAccessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
    unauthAccessor.setDestination(WebChannelAdapter.TOPIC_PREFIX + conversationId);
    unauthAccessor.setSessionAttributes(new HashMap<>());
    Message<byte[]> unauthSubscribe =
        MessageBuilder.createMessage(new byte[0], unauthAccessor.getMessageHeaders());

    assertThatThrownBy(() -> interceptor.preSend(unauthSubscribe, mock(MessageChannel.class)))
        .isInstanceOf(AccessDeniedException.class);

    StompHeaderAccessor sendAccessor = StompHeaderAccessor.create(StompCommand.SEND);
    sendAccessor.setDestination(WebChannelAdapter.TOPIC_PREFIX + conversationId);
    sendAccessor.setNativeHeader(HttpHeaders.AUTHORIZATION, "Bearer " + jwt);
    sendAccessor.setSessionAttributes(new HashMap<>());
    Message<byte[]> clientSend =
        MessageBuilder.createMessage(new byte[0], sendAccessor.getMessageHeaders());

    assertThatThrownBy(() -> interceptor.preSend(clientSend, mock(MessageChannel.class)))
        .isInstanceOf(AccessDeniedException.class);
  }

  private Message<byte[]> buildSubscribeMessage(
      String destination, String headerName, String headerValue) {
    StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
    accessor.setDestination(destination);
    accessor.setNativeHeader(headerName, headerValue);
    accessor.setSessionAttributes(new HashMap<>());
    return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
  }
}
