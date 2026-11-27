package com.restaurantai.identity.dto;

import com.restaurantai.contracts.RoleName;
import com.restaurantai.identity.domain.RestaurantStatus;
import com.restaurantai.identity.domain.UserStatus;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class IdentityDtos {

  private IdentityDtos() {}

  public record RegisterRequest(
      @NotBlank @Size(min = 2, max = 150) String name,
      @NotBlank @Email @Size(max = 255) String email,
      @NotBlank @Size(min = 8, max = 100) String password) {}

  public record LoginRequest(
      @NotBlank @Email String email, @NotBlank @Size(min = 1, max = 100) String password) {}

  public record RefreshTokenRequest(@NotBlank String refreshToken) {}

  public record LogoutRequest(@NotBlank String refreshToken) {}

  public record UserResponse(
      UUID id, String name, String email, UserStatus status, Instant createdAt) {}

  public record AuthResponse(
      String accessToken,
      String refreshToken,
      String tokenType,
      long expiresInSeconds,
      UserResponse user) {}

  public record MembershipSummary(
      UUID membershipId,
      UUID restaurantId,
      String restaurantName,
      String restaurantSlug,
      RoleName role) {}

  public record CurrentUserResponse(
      UUID id,
      String name,
      String email,
      UserStatus status,
      Instant createdAt,
      List<MembershipSummary> memberships) {}

  public record CreateRestaurantRequest(
      @NotBlank @Size(min = 2, max = 150) String name,
      @NotBlank
          @Size(min = 2, max = 120)
          @Pattern(
              regexp = "^[a-z0-9]+(?:-[a-z0-9]+)*$",
              message = "slug must contain only lowercase letters, numbers, and hyphens")
          String slug,
      @Size(max = 30) String phone,
      Map<String, Object> address) {}

  public record UpdateRestaurantRequest(
      @Size(min = 2, max = 150) String name,
      @Size(max = 30) String phone,
      Map<String, Object> address,
      RestaurantStatus status) {}

  public record RestaurantResponse(
      UUID id,
      String name,
      String slug,
      String phone,
      Map<String, Object> address,
      RestaurantStatus status,
      RoleName role,
      Instant createdAt,
      Instant updatedAt) {}

  public record AddMemberRequest(
      @NotBlank @Email String email, @NotNull RoleName role) {}

  public record MemberResponse(
      UUID membershipId,
      UUID userId,
      String name,
      String email,
      RoleName role,
      Instant createdAt) {}

  public record PublicRestaurantResponse(
      UUID id, String name, String slug, RestaurantStatus status) {}
}
