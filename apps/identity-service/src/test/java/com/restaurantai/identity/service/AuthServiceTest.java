package com.restaurantai.identity.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.restaurantai.identity.domain.RefreshTokenEntity;
import com.restaurantai.identity.domain.UserEntity;
import com.restaurantai.identity.domain.UserStatus;
import com.restaurantai.identity.dto.IdentityDtos.AuthResponse;
import com.restaurantai.identity.dto.IdentityDtos.LoginRequest;
import com.restaurantai.identity.dto.IdentityDtos.RefreshTokenRequest;
import com.restaurantai.identity.dto.IdentityDtos.RegisterRequest;
import com.restaurantai.identity.exception.IdentityException;
import com.restaurantai.identity.repository.RefreshTokenRepository;
import com.restaurantai.identity.repository.UserRepository;
import com.restaurantai.identity.security.JwtProperties;
import com.restaurantai.identity.security.JwtService;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class AuthServiceTest {

  private UserRepository userRepository;
  private RefreshTokenRepository refreshTokenRepository;
  private PasswordEncoder passwordEncoder;
  private JwtService jwtService;
  private AuthService authService;

  @BeforeEach
  void setUp() {
    userRepository = mock(UserRepository.class);
    refreshTokenRepository = mock(RefreshTokenRepository.class);
    passwordEncoder = new BCryptPasswordEncoder(4);
    jwtService =
        new JwtService(
            new JwtProperties(
                "test-secret-key-with-more-than-thirty-two-characters-1234",
                "restaurant-ai-identity-test",
                900,
                604800));
    authService = new AuthService(userRepository, refreshTokenRepository, passwordEncoder, jwtService);
  }

  @Test
  void shouldRegisterUserWithHashedPasswordAndIssueTokens() {
    when(userRepository.existsByEmailIgnoreCase("admin@pizza.com")).thenReturn(false);
    when(userRepository.save(any(UserEntity.class)))
        .thenAnswer(
            inv -> {
              UserEntity u = inv.getArgument(0);
              return new UserEntity(
                  UUID.randomUUID(), u.getName(), u.getEmail(), u.getPasswordHash(), u.getStatus());
            });
    when(refreshTokenRepository.save(any(RefreshTokenEntity.class)))
        .thenAnswer(inv -> inv.getArgument(0));

    AuthResponse response =
        authService.register(new RegisterRequest("Admin", "Admin@Pizza.com", "StrongPass123!"));

    assertThat(response.accessToken()).isNotBlank();
    assertThat(response.refreshToken()).isNotBlank();
    assertThat(response.tokenType()).isEqualTo("Bearer");
    assertThat(response.user().email()).isEqualTo("admin@pizza.com");
    verify(refreshTokenRepository).save(any(RefreshTokenEntity.class));
  }

  @Test
  void shouldRejectDuplicateEmailOnRegister() {
    when(userRepository.existsByEmailIgnoreCase("admin@pizza.com")).thenReturn(true);

    assertThatThrownBy(
            () ->
                authService.register(
                    new RegisterRequest("Admin", "admin@pizza.com", "StrongPass123!")))
        .isInstanceOf(IdentityException.class)
        .satisfies(
            ex ->
                assertThat(((IdentityException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));
  }

  @Test
  void shouldRejectInvalidPasswordOnLogin() {
    UserEntity user =
        new UserEntity(
            UUID.randomUUID(),
            "Admin",
            "admin@pizza.com",
            passwordEncoder.encode("CorrectPass123!"),
            UserStatus.ACTIVE);
    when(userRepository.findByEmailIgnoreCase("admin@pizza.com")).thenReturn(Optional.of(user));

    assertThatThrownBy(
            () -> authService.login(new LoginRequest("admin@pizza.com", "WrongPassword")))
        .isInstanceOf(IdentityException.class)
        .satisfies(
            ex ->
                assertThat(((IdentityException) ex).getStatus())
                    .isEqualTo(HttpStatus.UNAUTHORIZED));
  }

  @Test
  void shouldRejectRevokedRefreshToken() {
    UserEntity user =
        new UserEntity(UUID.randomUUID(), "Admin", "admin@pizza.com", "hash", UserStatus.ACTIVE);
    RefreshTokenEntity revoked =
        new RefreshTokenEntity(
            UUID.randomUUID(), user, "token-hash", Instant.now().plusSeconds(3600));
    revoked.revoke();

    when(refreshTokenRepository.findByTokenHash(any())).thenReturn(Optional.of(revoked));

    assertThatThrownBy(() -> authService.refresh(new RefreshTokenRequest("raw-token")))
        .isInstanceOf(IdentityException.class)
        .satisfies(
            ex ->
                assertThat(((IdentityException) ex).getStatus())
                    .isEqualTo(HttpStatus.UNAUTHORIZED));
  }
}
