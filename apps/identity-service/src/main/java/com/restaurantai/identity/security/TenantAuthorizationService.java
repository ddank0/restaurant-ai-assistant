package com.restaurantai.identity.security;

import com.restaurantai.contracts.RoleName;
import com.restaurantai.identity.domain.MembershipEntity;
import com.restaurantai.identity.exception.IdentityException;
import com.restaurantai.identity.repository.MembershipRepository;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class TenantAuthorizationService {

  private final MembershipRepository membershipRepository;

  public TenantAuthorizationService(MembershipRepository membershipRepository) {
    this.membershipRepository = membershipRepository;
  }

  public MembershipEntity requireMembership(UUID restaurantId, UUID userId) {
    MembershipEntity membership =
        membershipRepository
            .findByRestaurantIdAndUserId(restaurantId, userId)
            .orElseThrow(
                () ->
                    new IdentityException(
                        HttpStatus.FORBIDDEN,
                        "TENANT_ACCESS_DENIED",
                        "User does not have access to this restaurant"));

    MDC.put("tenantId", restaurantId.toString());
    return membership;
  }

  public MembershipEntity requireRole(UUID restaurantId, UUID userId, RoleName... allowedRoles) {
    MembershipEntity membership = requireMembership(restaurantId, userId);
    Set<RoleName> allowed = Arrays.stream(allowedRoles).collect(Collectors.toSet());

    if (!allowed.contains(membership.getRole().getName())) {
      throw new IdentityException(
          HttpStatus.FORBIDDEN,
          "INSUFFICIENT_ROLE",
          "User role does not have permission for this operation");
    }

    return membership;
  }
}
