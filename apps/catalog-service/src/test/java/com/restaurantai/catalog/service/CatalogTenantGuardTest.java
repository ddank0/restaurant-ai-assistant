package com.restaurantai.catalog.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.restaurantai.catalog.exception.CatalogException;
import com.restaurantai.catalog.security.AuthenticatedCaller;
import com.restaurantai.catalog.security.CatalogTenantGuard;
import com.restaurantai.catalog.security.IdentityTenantClient;
import com.restaurantai.contracts.RoleName;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;

class CatalogTenantGuardTest {

  private IdentityTenantClient identityTenantClient;
  private CatalogTenantGuard tenantGuard;
  private AuthenticatedCaller caller;

  @BeforeEach
  void setUp() {
    identityTenantClient = mock(IdentityTenantClient.class);
    tenantGuard = new CatalogTenantGuard(identityTenantClient);
    caller = new AuthenticatedCaller(UUID.randomUUID(), "user@restaurant.com", "jwt-token");
  }

  @AfterEach
  void tearDown() {
    MDC.clear();
  }

  @Test
  void shouldRejectMissingTenantIdHeader() {
    assertThatThrownBy(() -> tenantGuard.requireMember(null, caller))
        .isInstanceOf(CatalogException.class)
        .satisfies(
            ex -> {
              CatalogException ce = (CatalogException) ex;
              assertThat(ce.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
              assertThat(ce.getCode()).isEqualTo("MISSING_TENANT_ID");
            });

    assertThatThrownBy(() -> tenantGuard.requireAdmin("   ", caller))
        .isInstanceOf(CatalogException.class)
        .satisfies(
            ex -> {
              CatalogException ce = (CatalogException) ex;
              assertThat(ce.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
              assertThat(ce.getCode()).isEqualTo("MISSING_TENANT_ID");
            });
  }

  @Test
  void shouldBlockRestaurantStaffInRequireAdmin() {
    UUID restaurantId = UUID.randomUUID();
    when(identityTenantClient.resolveUserRole(restaurantId, caller.rawToken()))
        .thenReturn(RoleName.RESTAURANT_STAFF);

    assertThatThrownBy(() -> tenantGuard.requireAdmin(restaurantId.toString(), caller))
        .isInstanceOf(CatalogException.class)
        .satisfies(
            ex -> {
              CatalogException ce = (CatalogException) ex;
              assertThat(ce.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
              assertThat(ce.getCode()).isEqualTo("INSUFFICIENT_ROLE");
            });
  }

  @Test
  void shouldAllowRestaurantAdminInRequireAdmin() {
    UUID restaurantId = UUID.randomUUID();
    when(identityTenantClient.resolveUserRole(restaurantId, caller.rawToken()))
        .thenReturn(RoleName.RESTAURANT_ADMIN);

    UUID resolved = tenantGuard.requireAdmin(restaurantId.toString(), caller);

    assertThat(resolved).isEqualTo(restaurantId);
    assertThat(MDC.get("tenantId")).isEqualTo(restaurantId.toString());
  }
}
