package com.restaurantai.order.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.restaurantai.contracts.RoleName;
import com.restaurantai.order.exception.OrderException;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;

class OrderTenantGuardTest {

  private IdentityTenantClient identityTenantClient;
  private OrderTenantGuard tenantGuard;
  private AuthenticatedCaller caller;

  @BeforeEach
  void setUp() {
    identityTenantClient = mock(IdentityTenantClient.class);
    tenantGuard = new OrderTenantGuard(identityTenantClient);
    caller = new AuthenticatedCaller(UUID.randomUUID(), "staff@restaurant.com", "jwt-token");
  }

  @AfterEach
  void tearDown() {
    MDC.clear();
  }

  @Test
  void shouldRejectMissingOrInvalidTenantHeader() {
    assertThatThrownBy(() -> tenantGuard.requireMember(null, caller))
        .isInstanceOf(OrderException.class)
        .satisfies(
            ex -> {
              OrderException oe = (OrderException) ex;
              assertThat(oe.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
              assertThat(oe.getCode()).isEqualTo("MISSING_TENANT_ID");
            });

    assertThatThrownBy(() -> tenantGuard.requireMember("not-a-uuid", caller))
        .isInstanceOf(OrderException.class)
        .satisfies(
            ex -> {
              OrderException oe = (OrderException) ex;
              assertThat(oe.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
              assertThat(oe.getCode()).isEqualTo("INVALID_TENANT_ID");
            });
  }

  @Test
  void shouldAllowRestaurantStaffAndAdminForOwnTenant() {
    UUID restaurantId = UUID.randomUUID();
    when(identityTenantClient.resolveUserRole(restaurantId, caller.rawToken()))
        .thenReturn(RoleName.RESTAURANT_STAFF);

    UUID resolved = tenantGuard.requireMember(restaurantId.toString(), caller);

    assertThat(resolved).isEqualTo(restaurantId);
    assertThat(MDC.get("tenantId")).isEqualTo(restaurantId.toString());
  }

  @Test
  void shouldBlockAccessToAnotherTenantWithoutMembership() {
    UUID otherRestaurantId = UUID.randomUUID();
    when(identityTenantClient.resolveUserRole(otherRestaurantId, caller.rawToken()))
        .thenThrow(
            new OrderException(
                HttpStatus.FORBIDDEN,
                "TENANT_ACCESS_DENIED",
                "User does not have access to this restaurant"));

    assertThatThrownBy(() -> tenantGuard.requireMember(otherRestaurantId.toString(), caller))
        .isInstanceOf(OrderException.class)
        .satisfies(
            ex -> {
              OrderException oe = (OrderException) ex;
              assertThat(oe.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
              assertThat(oe.getCode()).isEqualTo("TENANT_ACCESS_DENIED");
            });
  }
}
