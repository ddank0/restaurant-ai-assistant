package com.restaurantai.identity.service;

import com.restaurantai.contracts.RoleName;
import com.restaurantai.identity.domain.MembershipEntity;
import com.restaurantai.identity.domain.RestaurantEntity;
import com.restaurantai.identity.domain.RestaurantStatus;
import com.restaurantai.identity.domain.RoleEntity;
import com.restaurantai.identity.domain.UserEntity;
import com.restaurantai.identity.dto.IdentityDtos.AddMemberRequest;
import com.restaurantai.identity.dto.IdentityDtos.CreateRestaurantRequest;
import com.restaurantai.identity.dto.IdentityDtos.MemberResponse;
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
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RestaurantService {

  private static final Logger log = LoggerFactory.getLogger(RestaurantService.class);

  private final RestaurantRepository restaurantRepository;
  private final MembershipRepository membershipRepository;
  private final RoleRepository roleRepository;
  private final UserRepository userRepository;
  private final TenantAuthorizationService tenantAuthorizationService;
  private final IdentityEventPublisher eventPublisher;

  public RestaurantService(
      RestaurantRepository restaurantRepository,
      MembershipRepository membershipRepository,
      RoleRepository roleRepository,
      UserRepository userRepository,
      TenantAuthorizationService tenantAuthorizationService,
      IdentityEventPublisher eventPublisher) {
    this.restaurantRepository = restaurantRepository;
    this.membershipRepository = membershipRepository;
    this.roleRepository = roleRepository;
    this.userRepository = userRepository;
    this.tenantAuthorizationService = tenantAuthorizationService;
    this.eventPublisher = eventPublisher;
  }

  @Transactional(readOnly = true)
  public List<RestaurantResponse> listAccessibleRestaurants(UUID userId) {
    return membershipRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
        .map(m -> toRestaurantResponse(m.getRestaurant(), m.getRole().getName()))
        .toList();
  }

  @Transactional
  public RestaurantResponse createRestaurant(UUID userId, CreateRestaurantRequest request) {
    String normalizedSlug = request.slug().trim().toLowerCase();
    if (restaurantRepository.existsBySlugIgnoreCase(normalizedSlug)) {
      throw new IdentityException(
          HttpStatus.CONFLICT, "SLUG_ALREADY_EXISTS", "Restaurant slug is already in use");
    }

    UserEntity creator =
        userRepository
            .findById(userId)
            .orElseThrow(
                () ->
                    new IdentityException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found"));

    RoleEntity adminRole =
        roleRepository
            .findByName(RoleName.RESTAURANT_ADMIN)
            .orElseThrow(
                () ->
                    new IdentityException(
                        HttpStatus.INTERNAL_SERVER_ERROR,
                        "ROLE_NOT_FOUND",
                        "Default RESTAURANT_ADMIN role is not configured"));

    RestaurantEntity restaurant =
        restaurantRepository.save(
            new RestaurantEntity(
                null,
                request.name().trim(),
                normalizedSlug,
                request.phone() != null ? request.phone().trim() : null,
                request.address(),
                RestaurantStatus.ACTIVE));

    membershipRepository.save(new MembershipEntity(null, restaurant, creator, adminRole));
    log.info(
        "Created restaurant id={} slug={} by userId={}",
        restaurant.getId(),
        restaurant.getSlug(),
        userId);

    eventPublisher.publishRestaurantCreated(restaurant);

    return toRestaurantResponse(restaurant, RoleName.RESTAURANT_ADMIN);
  }

  @Transactional(readOnly = true)
  public RestaurantResponse getRestaurant(UUID restaurantId, UUID userId) {
    MembershipEntity membership =
        tenantAuthorizationService.requireMembership(restaurantId, userId);
    return toRestaurantResponse(membership.getRestaurant(), membership.getRole().getName());
  }

  @Transactional(readOnly = true)
  public PublicRestaurantResponse getPublicRestaurantBySlug(String slug) {
    if (slug == null || slug.isBlank()) {
      throw new IdentityException(
          HttpStatus.NOT_FOUND, "RESTAURANT_NOT_FOUND", "Restaurant not found");
    }

    RestaurantEntity restaurant =
        restaurantRepository
            .findBySlugIgnoreCase(slug.trim())
            .filter(r -> r.getStatus() == RestaurantStatus.ACTIVE)
            .orElseThrow(
                () ->
                    new IdentityException(
                        HttpStatus.NOT_FOUND, "RESTAURANT_NOT_FOUND", "Restaurant not found"));

    return new PublicRestaurantResponse(
        restaurant.getId(), restaurant.getName(), restaurant.getSlug(), restaurant.getStatus());
  }

  @Transactional
  public RestaurantResponse updateRestaurant(
      UUID restaurantId, UUID userId, UpdateRestaurantRequest request) {
    MembershipEntity membership =
        tenantAuthorizationService.requireRole(
            restaurantId, userId, RoleName.RESTAURANT_ADMIN, RoleName.PLATFORM_ADMIN);

    RestaurantEntity restaurant = membership.getRestaurant();
    if (request.name() != null && !request.name().isBlank()) {
      restaurant.setName(request.name().trim());
    }
    if (request.phone() != null) {
      restaurant.setPhone(request.phone().trim());
    }
    if (request.address() != null) {
      restaurant.setAddress(request.address());
    }
    if (request.status() != null) {
      restaurant.setStatus(request.status());
    }

    RestaurantEntity saved = restaurantRepository.save(restaurant);
    log.info("Updated restaurant id={} by userId={}", saved.getId(), userId);
    return toRestaurantResponse(saved, membership.getRole().getName());
  }

  @Transactional(readOnly = true)
  public List<MemberResponse> listMembers(UUID restaurantId, UUID userId) {
    tenantAuthorizationService.requireMembership(restaurantId, userId);

    return membershipRepository.findByRestaurantIdOrderByCreatedAtAsc(restaurantId).stream()
        .map(this::toMemberResponse)
        .toList();
  }

  @Transactional
  public MemberResponse addMember(UUID restaurantId, UUID userId, AddMemberRequest request) {
    MembershipEntity requesterMembership =
        tenantAuthorizationService.requireRole(
            restaurantId, userId, RoleName.RESTAURANT_ADMIN, RoleName.PLATFORM_ADMIN);

    if (request.role() == RoleName.PLATFORM_ADMIN
        && requesterMembership.getRole().getName() != RoleName.PLATFORM_ADMIN) {
      throw new IdentityException(
          HttpStatus.FORBIDDEN,
          "INSUFFICIENT_ROLE",
          "Only PLATFORM_ADMIN can assign PLATFORM_ADMIN role");
    }

    UserEntity targetUser =
        userRepository
            .findByEmailIgnoreCase(request.email().trim().toLowerCase())
            .orElseThrow(
                () ->
                    new IdentityException(
                        HttpStatus.NOT_FOUND,
                        "USER_NOT_FOUND",
                        "No user found with the provided email"));

    if (membershipRepository.existsByRestaurantIdAndUserId(restaurantId, targetUser.getId())) {
      throw new IdentityException(
          HttpStatus.CONFLICT,
          "MEMBER_ALREADY_EXISTS",
          "User is already a member of this restaurant");
    }

    RoleEntity role =
        roleRepository
            .findByName(request.role())
            .orElseThrow(
                () ->
                    new IdentityException(
                        HttpStatus.BAD_REQUEST, "INVALID_ROLE", "Specified role does not exist"));

    MembershipEntity saved =
        membershipRepository.save(
            new MembershipEntity(null, requesterMembership.getRestaurant(), targetUser, role));

    log.info(
        "Added member userId={} role={} to restaurantId={} by userId={}",
        targetUser.getId(),
        role.getName(),
        restaurantId,
        userId);

    return toMemberResponse(saved);
  }

  private RestaurantResponse toRestaurantResponse(RestaurantEntity restaurant, RoleName role) {
    return new RestaurantResponse(
        restaurant.getId(),
        restaurant.getName(),
        restaurant.getSlug(),
        restaurant.getPhone(),
        restaurant.getAddress(),
        restaurant.getStatus(),
        role,
        restaurant.getCreatedAt(),
        restaurant.getUpdatedAt());
  }

  private MemberResponse toMemberResponse(MembershipEntity membership) {
    return new MemberResponse(
        membership.getId(),
        membership.getUser().getId(),
        membership.getUser().getName(),
        membership.getUser().getEmail(),
        membership.getRole().getName(),
        membership.getCreatedAt());
  }
}
