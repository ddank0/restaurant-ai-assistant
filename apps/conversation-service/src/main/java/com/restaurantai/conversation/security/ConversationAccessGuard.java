package com.restaurantai.conversation.security;

import com.restaurantai.contracts.RoleName;
import com.restaurantai.conversation.client.IdentityClient;
import com.restaurantai.conversation.domain.ConversationEntity;
import com.restaurantai.conversation.exception.ConversationException;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class ConversationAccessGuard {

  private final IdentityClient identityClient;
  private final SessionTokenService sessionTokenService;

  public ConversationAccessGuard(
      IdentityClient identityClient, SessionTokenService sessionTokenService) {
    this.identityClient = identityClient;
    this.sessionTokenService = sessionTokenService;
  }

  public UUID requireMember(String tenantHeader, AuthenticatedCaller caller) {
    if (caller == null) {
      throw new ConversationException(
          HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication required");
    }
    UUID restaurantId = parseTenantId(tenantHeader);
    RoleName role = identityClient.resolveUserRole(restaurantId, caller.rawToken());
    if (!isAllowedStaffRole(role)) {
      throw new ConversationException(
          HttpStatus.FORBIDDEN,
          "TENANT_ACCESS_DENIED",
          "User does not have access to this restaurant");
    }
    MDC.put("tenantId", restaurantId.toString());
    return restaurantId;
  }

  public boolean hasDirectRestaurantMembership(UUID restaurantId, AuthenticatedCaller caller) {
    if (caller == null || restaurantId == null) {
      return false;
    }
    RoleName role = identityClient.resolveUserRole(restaurantId, caller.rawToken());
    return isAllowedStaffRole(role);
  }

  public AccessContext authorizeHybridAccess(
      ConversationEntity conversation,
      String conversationTokenHeader,
      String tenantHeader,
      AuthenticatedCaller caller) {
    if (conversationTokenHeader != null && !conversationTokenHeader.isBlank()) {
      if (!sessionTokenService.matches(
          conversationTokenHeader, conversation.getSessionTokenHash())) {
        throw new ConversationException(
            HttpStatus.UNAUTHORIZED,
            "INVALID_CONVERSATION_TOKEN",
            "Invalid conversation session token");
      }
      MDC.put("tenantId", conversation.getRestaurantId().toString());
      return new AccessContext(ActorType.CUSTOMER, conversation.getRestaurantId(), null);
    }

    if (caller != null) {
      UUID restaurantId = requireMember(tenantHeader, caller);
      if (!conversation.getRestaurantId().equals(restaurantId)) {
        throw new ConversationException(
            HttpStatus.FORBIDDEN,
            "TENANT_ACCESS_DENIED",
            "Conversation does not belong to the requested tenant");
      }
      return new AccessContext(ActorType.STAFF, restaurantId, caller);
    }

    throw new ConversationException(
        HttpStatus.UNAUTHORIZED,
        "UNAUTHORIZED",
        "Authentication required via X-Conversation-Token or Bearer token");
  }

  private boolean isAllowedStaffRole(RoleName role) {
    return role == RoleName.RESTAURANT_STAFF
        || role == RoleName.RESTAURANT_ADMIN
        || role == RoleName.PLATFORM_ADMIN;
  }

  private UUID parseTenantId(String tenantHeader) {
    if (tenantHeader == null || tenantHeader.isBlank()) {
      throw new ConversationException(
          HttpStatus.BAD_REQUEST, "MISSING_TENANT_ID", "X-Tenant-Id header is required");
    }
    try {
      return UUID.fromString(tenantHeader.trim());
    } catch (IllegalArgumentException ex) {
      throw new ConversationException(
          HttpStatus.BAD_REQUEST, "INVALID_TENANT_ID", "X-Tenant-Id must be a valid UUID");
    }
  }

  public enum ActorType {
    CUSTOMER,
    STAFF
  }

  public record AccessContext(
      ActorType actorType, UUID restaurantId, AuthenticatedCaller caller) {
    public boolean isCustomer() {
      return actorType == ActorType.CUSTOMER;
    }

    public boolean isStaff() {
      return actorType == ActorType.STAFF;
    }
  }
}
