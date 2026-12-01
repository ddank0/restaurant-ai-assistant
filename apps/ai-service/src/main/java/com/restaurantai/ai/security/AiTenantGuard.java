package com.restaurantai.ai.security;

import com.restaurantai.ai.exception.AiException;
import com.restaurantai.contracts.RoleName;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class AiTenantGuard {

  private final IdentityTenantClient identityTenantClient;

  public AiTenantGuard(IdentityTenantClient identityTenantClient) {
    this.identityTenantClient = identityTenantClient;
  }

  public UUID requireMember(String tenantHeader, AuthenticatedCaller caller) {
    if (caller == null) {
      throw new AiException(
          HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication required");
    }
    UUID restaurantId = parseTenantId(tenantHeader);
    RoleName role = identityTenantClient.resolveUserRole(restaurantId, caller.rawToken());
    if (role != RoleName.RESTAURANT_STAFF
        && role != RoleName.RESTAURANT_ADMIN
        && role != RoleName.PLATFORM_ADMIN) {
      throw new AiException(
          HttpStatus.FORBIDDEN,
          "TENANT_ACCESS_DENIED",
          "User does not have access to this restaurant");
    }
    MDC.put("tenantId", restaurantId.toString());
    return restaurantId;
  }

  public UUID requireAdmin(String tenantHeader, AuthenticatedCaller caller) {
    if (caller == null) {
      throw new AiException(
          HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication required");
    }
    UUID restaurantId = parseTenantId(tenantHeader);
    RoleName role = identityTenantClient.resolveUserRole(restaurantId, caller.rawToken());

    if (role != RoleName.RESTAURANT_ADMIN && role != RoleName.PLATFORM_ADMIN) {
      throw new AiException(
          HttpStatus.FORBIDDEN,
          "INSUFFICIENT_ROLE",
          "User role does not have permission to perform this action");
    }

    MDC.put("tenantId", restaurantId.toString());
    return restaurantId;
  }

  private UUID parseTenantId(String tenantHeader) {
    if (tenantHeader == null || tenantHeader.isBlank()) {
      throw new AiException(
          HttpStatus.BAD_REQUEST, "MISSING_TENANT_ID", "X-Tenant-Id header is required");
    }
    try {
      return UUID.fromString(tenantHeader.trim());
    } catch (IllegalArgumentException ex) {
      throw new AiException(
          HttpStatus.BAD_REQUEST, "INVALID_TENANT_ID", "X-Tenant-Id must be a valid UUID");
    }
  }
}
