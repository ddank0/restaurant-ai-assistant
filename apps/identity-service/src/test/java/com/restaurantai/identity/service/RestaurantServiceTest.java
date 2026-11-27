package com.restaurantai.identity.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.restaurantai.contracts.RoleName;
import com.restaurantai.identity.domain.MembershipEntity;
import com.restaurantai.identity.domain.RestaurantEntity;
import com.restaurantai.identity.domain.RestaurantStatus;
import com.restaurantai.identity.domain.RoleEntity;
import com.restaurantai.identity.domain.UserEntity;
import com.restaurantai.identity.domain.UserStatus;
import com.restaurantai.identity.dto.IdentityDtos.AddMemberRequest;
import com.restaurantai.identity.dto.IdentityDtos.CreateRestaurantRequest;
import com.restaurantai.identity.dto.IdentityDtos.PublicRestaurantResponse;
import com.restaurantai.identity.dto.IdentityDtos.RestaurantResponse;
import com.restaurantai.identity.dto.IdentityDtos.UpdateRestaurantRequest;
import com.restaurantai.identity.exception.IdentityException;
import com.restaurantai.identity.messaging.IdentityEventPublisher;
import com.restaurantai.identity.repository.MembershipRepository;
import com.restaurantai.identity.repository.RestaurantRepository;
import com.restaurantai.identity.repository.RoleRepository;
import com.restaurantai.identity.repository.UserRepository;
import com.restaurantai.identity.security.TenantAuthorizationService;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class RestaurantServiceTest {

  private RestaurantRepository restaurantRepository;
  private MembershipRepository membershipRepository;
  private RoleRepository roleRepository;
  private UserRepository userRepository;
  private TenantAuthorizationService tenantAuthorizationService;
  private IdentityEventPublisher eventPublisher;
  private RestaurantService restaurantService;

  @BeforeEach
  void setUp() {
    restaurantRepository = mock(RestaurantRepository.class);
    membershipRepository = mock(MembershipRepository.class);
    roleRepository = mock(RoleRepository.class);
    userRepository = mock(UserRepository.class);
    tenantAuthorizationService = new TenantAuthorizationService(membershipRepository);
    eventPublisher = mock(IdentityEventPublisher.class);
    restaurantService =
        new RestaurantService(
            restaurantRepository,
            membershipRepository,
            roleRepository,
            userRepository,
            tenantAuthorizationService,
            eventPublisher);
  }

  @Test
  void shouldCreateRestaurantAssignAdminRoleAndPublishEvent() {
    UUID userId = UUID.randomUUID();
    UserEntity creator =
        new UserEntity(userId, "Owner", "owner@pizza.com", "hash", UserStatus.ACTIVE);
    RoleEntity adminRole = new RoleEntity(UUID.randomUUID(), RoleName.RESTAURANT_ADMIN);

    when(restaurantRepository.existsBySlugIgnoreCase("pizzaria-demo")).thenReturn(false);
    when(userRepository.findById(userId)).thenReturn(Optional.of(creator));
    when(roleRepository.findByName(RoleName.RESTAURANT_ADMIN)).thenReturn(Optional.of(adminRole));
    when(restaurantRepository.save(any(RestaurantEntity.class)))
        .thenAnswer(
            inv -> {
              RestaurantEntity r = inv.getArgument(0);
              return new RestaurantEntity(
                  UUID.randomUUID(),
                  r.getName(),
                  r.getSlug(),
                  r.getPhone(),
                  r.getAddress(),
                  r.getStatus());
            });
    when(membershipRepository.save(any(MembershipEntity.class)))
        .thenAnswer(inv -> inv.getArgument(0));

    RestaurantResponse response =
        restaurantService.createRestaurant(
            userId,
            new CreateRestaurantRequest(
                "Pizzaria Demo", "pizzaria-demo", "21999999999", Map.of("city", "Rio")));

    assertThat(response.slug()).isEqualTo("pizzaria-demo");
    assertThat(response.role()).isEqualTo(RoleName.RESTAURANT_ADMIN);
    verify(eventPublisher).publishRestaurantCreated(any(RestaurantEntity.class));
  }

  @Test
  void shouldDenyAccessToRestaurantWithoutMembership() {
    UUID restaurantId = UUID.randomUUID();
    UUID outsiderUserId = UUID.randomUUID();
    when(membershipRepository.findByRestaurantIdAndUserId(restaurantId, outsiderUserId))
        .thenReturn(Optional.empty());

    assertThatThrownBy(() -> restaurantService.getRestaurant(restaurantId, outsiderUserId))
        .isInstanceOf(IdentityException.class)
        .satisfies(
            ex -> {
              IdentityException ie = (IdentityException) ex;
              assertThat(ie.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
              assertThat(ie.getCode()).isEqualTo("TENANT_ACCESS_DENIED");
            });
  }

  @Test
  void shouldDenyRestaurantUpdateForStaffRole() {
    UUID restaurantId = UUID.randomUUID();
    UUID staffUserId = UUID.randomUUID();
    RestaurantEntity restaurant =
        new RestaurantEntity(
            restaurantId, "Pizzaria", "pizzaria", null, null, RestaurantStatus.ACTIVE);
    UserEntity staff =
        new UserEntity(staffUserId, "Staff", "staff@pizza.com", "hash", UserStatus.ACTIVE);
    RoleEntity staffRole = new RoleEntity(UUID.randomUUID(), RoleName.RESTAURANT_STAFF);
    MembershipEntity membership =
        new MembershipEntity(UUID.randomUUID(), restaurant, staff, staffRole);

    when(membershipRepository.findByRestaurantIdAndUserId(restaurantId, staffUserId))
        .thenReturn(Optional.of(membership));

    assertThatThrownBy(
            () ->
                restaurantService.updateRestaurant(
                    restaurantId,
                    staffUserId,
                    new UpdateRestaurantRequest("Novo Nome", null, null, null)))
        .isInstanceOf(IdentityException.class)
        .satisfies(
            ex -> {
              IdentityException ie = (IdentityException) ex;
              assertThat(ie.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
              assertThat(ie.getCode()).isEqualTo("INSUFFICIENT_ROLE");
            });
  }

  @Test
  void shouldPreventRestaurantAdminFromAssigningPlatformAdminRole() {
    UUID restaurantId = UUID.randomUUID();
    UUID adminUserId = UUID.randomUUID();
    RestaurantEntity restaurant =
        new RestaurantEntity(
            restaurantId, "Pizzaria", "pizzaria", null, null, RestaurantStatus.ACTIVE);
    UserEntity admin =
        new UserEntity(adminUserId, "Admin", "admin@pizza.com", "hash", UserStatus.ACTIVE);
    RoleEntity adminRole = new RoleEntity(UUID.randomUUID(), RoleName.RESTAURANT_ADMIN);
    MembershipEntity membership =
        new MembershipEntity(UUID.randomUUID(), restaurant, admin, adminRole);

    when(membershipRepository.findByRestaurantIdAndUserId(restaurantId, adminUserId))
        .thenReturn(Optional.of(membership));

    assertThatThrownBy(
            () ->
                restaurantService.addMember(
                    restaurantId,
                    adminUserId,
                    new AddMemberRequest("other@pizza.com", RoleName.PLATFORM_ADMIN)))
        .isInstanceOf(IdentityException.class)
        .satisfies(
            ex -> {
              IdentityException ie = (IdentityException) ex;
              assertThat(ie.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
              assertThat(ie.getCode()).isEqualTo("INSUFFICIENT_ROLE");
            });
  }

  @Test
  void shouldResolvePublicRestaurantBySlugWhenActive() {
    UUID restaurantId = UUID.randomUUID();
    RestaurantEntity activeRestaurant =
        new RestaurantEntity(
            restaurantId,
            "Burger Lab",
            "burger-lab",
            "11999999999",
            null,
            RestaurantStatus.ACTIVE);

    when(restaurantRepository.findBySlugIgnoreCase("burger-lab"))
        .thenReturn(Optional.of(activeRestaurant));

    PublicRestaurantResponse response = restaurantService.getPublicRestaurantBySlug("burger-lab");

    assertThat(response.id()).isEqualTo(restaurantId);
    assertThat(response.name()).isEqualTo("Burger Lab");
    assertThat(response.slug()).isEqualTo("burger-lab");
    assertThat(response.status()).isEqualTo(RestaurantStatus.ACTIVE);
  }

  @Test
  void shouldReturnNotFoundWhenPublicRestaurantIsInactiveOrMissing() {
    RestaurantEntity inactive =
        new RestaurantEntity(
            UUID.randomUUID(),
            "Burger Inativo",
            "burger-inativo",
            null,
            null,
            RestaurantStatus.INACTIVE);

    when(restaurantRepository.findBySlugIgnoreCase("burger-inativo"))
        .thenReturn(Optional.of(inactive));
    when(restaurantRepository.findBySlugIgnoreCase("inexistente")).thenReturn(Optional.empty());

    assertThatThrownBy(() -> restaurantService.getPublicRestaurantBySlug("burger-inativo"))
        .isInstanceOf(IdentityException.class)
        .satisfies(
            ex -> {
              IdentityException ie = (IdentityException) ex;
              assertThat(ie.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
              assertThat(ie.getCode()).isEqualTo("RESTAURANT_NOT_FOUND");
            });

    assertThatThrownBy(() -> restaurantService.getPublicRestaurantBySlug("inexistente"))
        .isInstanceOf(IdentityException.class)
        .satisfies(
            ex -> {
              IdentityException ie = (IdentityException) ex;
              assertThat(ie.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
              assertThat(ie.getCode()).isEqualTo("RESTAURANT_NOT_FOUND");
            });
  }
}
