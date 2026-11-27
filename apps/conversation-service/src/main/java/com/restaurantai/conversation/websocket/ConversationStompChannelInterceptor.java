package com.restaurantai.conversation.websocket;

import com.restaurantai.contracts.HttpHeadersConstants;
import com.restaurantai.conversation.channel.WebChannelAdapter;
import com.restaurantai.conversation.domain.ConversationEntity;
import com.restaurantai.conversation.repository.ConversationRepository;
import com.restaurantai.conversation.security.AuthenticatedCaller;
import com.restaurantai.conversation.security.ConversationAccessGuard;
import com.restaurantai.conversation.security.ConversationJwtTokenValidator;
import com.restaurantai.conversation.security.SessionTokenService;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

@Component
public class ConversationStompChannelInterceptor implements ChannelInterceptor {

  private static final String ATTR_CALLER = "authenticatedCaller";
  private static final String ATTR_CONVERSATION_TOKEN = "conversationToken";

  private final ConversationRepository conversationRepository;
  private final SessionTokenService sessionTokenService;
  private final ConversationJwtTokenValidator jwtValidator;
  private final ConversationAccessGuard accessGuard;

  public ConversationStompChannelInterceptor(
      ConversationRepository conversationRepository,
      SessionTokenService sessionTokenService,
      ConversationJwtTokenValidator jwtValidator,
      ConversationAccessGuard accessGuard) {
    this.conversationRepository = conversationRepository;
    this.sessionTokenService = sessionTokenService;
    this.jwtValidator = jwtValidator;
    this.accessGuard = accessGuard;
  }

  @Override
  public Message<?> preSend(Message<?> message, MessageChannel channel) {
    StompHeaderAccessor accessor =
        MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
    if (accessor == null || accessor.getCommand() == null) {
      return message;
    }

    if (StompCommand.CONNECT.equals(accessor.getCommand())) {
      handleConnect(accessor);
    } else if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
      handleSubscribe(accessor);
    } else if (StompCommand.SEND.equals(accessor.getCommand())) {
      throw new AccessDeniedException(
          "Direct client STOMP SEND is not permitted; send messages via REST API");
    }

    return message;
  }

  private void handleConnect(StompHeaderAccessor accessor) {
    Map<String, Object> sessionAttrs = accessor.getSessionAttributes();
    String authHeader = getNativeHeaderCaseInsensitive(accessor, HttpHeaders.AUTHORIZATION);
    if (authHeader != null && !authHeader.isBlank()) {
      AuthenticatedCaller caller =
          jwtValidator
              .parseBearerHeader(authHeader)
              .orElseThrow(() -> new AccessDeniedException("Invalid Authorization Bearer token"));
      accessor.setUser(caller);
      if (sessionAttrs != null) {
        sessionAttrs.put(ATTR_CALLER, caller);
      }
    }

    String convToken =
        getNativeHeaderCaseInsensitive(accessor, HttpHeadersConstants.CONVERSATION_TOKEN);
    if (convToken != null && !convToken.isBlank() && sessionAttrs != null) {
      sessionAttrs.put(ATTR_CONVERSATION_TOKEN, convToken.trim());
    }
  }

  private void handleSubscribe(StompHeaderAccessor accessor) {
    String destination = accessor.getDestination();
    if (destination == null || !destination.startsWith(WebChannelAdapter.TOPIC_PREFIX)) {
      throw new AccessDeniedException("Invalid STOMP topic destination");
    }

    String rawId = destination.substring(WebChannelAdapter.TOPIC_PREFIX.length()).trim();
    UUID conversationId;
    try {
      conversationId = UUID.fromString(rawId);
    } catch (IllegalArgumentException ex) {
      throw new AccessDeniedException("Invalid conversation ID in STOMP destination");
    }

    ConversationEntity conversation =
        conversationRepository
            .findById(conversationId)
            .orElseThrow(() -> new AccessDeniedException("Conversation not found"));

    Map<String, Object> sessionAttrs = accessor.getSessionAttributes();

    String convToken =
        getNativeHeaderCaseInsensitive(accessor, HttpHeadersConstants.CONVERSATION_TOKEN);
    if ((convToken == null || convToken.isBlank()) && sessionAttrs != null) {
      Object cachedToken = sessionAttrs.get(ATTR_CONVERSATION_TOKEN);
      if (cachedToken instanceof String tokenStr) {
        convToken = tokenStr;
      }
    }

    if (convToken != null && !convToken.isBlank()) {
      if (!sessionTokenService.matches(convToken, conversation.getSessionTokenHash())) {
        throw new AccessDeniedException("Invalid X-Conversation-Token for this conversation");
      }
      return;
    }

    AuthenticatedCaller caller = resolveCaller(accessor, sessionAttrs).orElse(null);
    if (caller != null) {
      try {
        if (accessGuard.hasDirectRestaurantMembership(conversation.getRestaurantId(), caller)) {
          return;
        }
      } catch (Exception ex) {
        throw new AccessDeniedException("User does not have access to this conversation tenant");
      }
      throw new AccessDeniedException("User does not have access to this conversation tenant");
    }

    throw new AccessDeniedException(
        "STOMP subscription requires a valid X-Conversation-Token or Authorization Bearer token");
  }

  private Optional<AuthenticatedCaller> resolveCaller(
      StompHeaderAccessor accessor, Map<String, Object> sessionAttrs) {
    String authHeader = getNativeHeaderCaseInsensitive(accessor, HttpHeaders.AUTHORIZATION);
    if (authHeader != null && !authHeader.isBlank()) {
      return Optional.of(
          jwtValidator
              .parseBearerHeader(authHeader)
              .orElseThrow(() -> new AccessDeniedException("Invalid Authorization Bearer token")));
    }
    if (accessor.getUser() instanceof AuthenticatedCaller userCaller) {
      return Optional.of(userCaller);
    }
    if (sessionAttrs != null
        && sessionAttrs.get(ATTR_CALLER) instanceof AuthenticatedCaller sessionCaller) {
      return Optional.of(sessionCaller);
    }
    return Optional.empty();
  }

  private String getNativeHeaderCaseInsensitive(StompHeaderAccessor accessor, String headerName) {
    String exact = accessor.getFirstNativeHeader(headerName);
    if (exact != null) {
      return exact;
    }
    String lower = accessor.getFirstNativeHeader(headerName.toLowerCase());
    if (lower != null) {
      return lower;
    }
    Map<String, java.util.List<String>> nativeHeaders = accessor.toNativeHeaderMap();
    for (Map.Entry<String, java.util.List<String>> entry : nativeHeaders.entrySet()) {
      if (entry.getKey().equalsIgnoreCase(headerName)
          && entry.getValue() != null
          && !entry.getValue().isEmpty()) {
        return entry.getValue().get(0);
      }
    }
    return null;
  }
}
