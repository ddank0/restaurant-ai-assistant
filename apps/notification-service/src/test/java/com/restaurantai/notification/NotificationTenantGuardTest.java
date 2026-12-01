package com.restaurantai.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.restaurantai.contracts.RoleName;
import com.restaurantai.notification.exception.NotificationException;
import com.restaurantai.notification.security.AuthenticatedCaller;
import com.restaurantai.notification.security.IdentityTenantClient;
import com.restaurantai.notification.security.NotificationTenantGuard;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class NotificationTenantGuardTest {

  private IdentityTenantClient identityTenantClient;
  private NotificationTenantGuard guard;

  @BeforeEach
  void setUp() {
    identityTenantClient = mock(IdentityTenantClient.class);
    guard = new NotificationTenantGuard(identityTenantClient);
  }

  @Test
  void shouldRejectMissingTenantHeader() {
    AuthenticatedCaller caller =
        new AuthenticatedCaller(UUID.randomUUID(), "admin@demo.com", "raw-token");

    assertThatThrownBy(() -> guard.requireMember(null, caller))
        .isInstanceOf(NotificationException.class)
        .satisfies(
            ex -> {
              NotificationException ne = (NotificationException) ex;
              assertThat(ne.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
              assertThat(ne.getCode()).isEqualTo("MISSING_TENANT_ID");
            });
  }

  @Test
  void shouldPropagateForbiddenTenantAccessDenied() {
    UUID restaurantId = UUID.randomUUID();
    AuthenticatedCaller caller =
        new AuthenticatedCaller(UUID.randomUUID(), "outsider@demo.com", "raw-token");

    when(identityTenantClient.resolveUserRole(restaurantId, "raw-token"))
        .thenThrow(
            new NotificationException(
                HttpStatus.FORBIDDEN,
                "TENANT_ACCESS_DENIED",
                "User does not have access to this restaurant"));

    assertThatThrownBy(() -> guard.requireMember(restaurantId.toString(), caller))
        .isInstanceOf(NotificationException.class)
        .satisfies(
            ex -> {
              NotificationException ne = (NotificationException) ex;
              assertThat(ne.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
              assertThat(ne.getCode()).isEqualTo("TENANT_ACCESS_DENIED");
            });
  }

  @Test
  void shouldAllowValidTenantMember() {
    UUID restaurantId = UUID.randomUUID();
    AuthenticatedCaller caller =
        new AuthenticatedCaller(UUID.randomUUID(), "staff@demo.com", "raw-token");

    when(identityTenantClient.resolveUserRole(restaurantId, "raw-token"))
        .thenReturn(RoleName.RESTAURANT_STAFF);

    UUID resolved = guard.requireMember(restaurantId.toString(), caller);

    assertThat(resolved).isEqualTo(restaurantId);
  }
}
