package com.restaurantai.identity.service;

import com.restaurantai.identity.domain.RefreshTokenEntity;
import com.restaurantai.identity.domain.UserEntity;
import com.restaurantai.identity.domain.UserStatus;
import com.restaurantai.identity.dto.IdentityDtos.AuthResponse;
import com.restaurantai.identity.dto.IdentityDtos.LoginRequest;
import com.restaurantai.identity.dto.IdentityDtos.LogoutRequest;
import com.restaurantai.identity.dto.IdentityDtos.RefreshTokenRequest;
import com.restaurantai.identity.dto.IdentityDtos.RegisterRequest;
import com.restaurantai.identity.dto.IdentityDtos.UserResponse;
import com.restaurantai.identity.exception.IdentityException;
import com.restaurantai.identity.repository.RefreshTokenRepository;
import com.restaurantai.identity.repository.UserRepository;
import com.restaurantai.identity.security.JwtService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

  private static final Logger log = LoggerFactory.getLogger(AuthService.class);
  private static final SecureRandom SECURE_RANDOM = new SecureRandom();

  private final UserRepository userRepository;
  private final RefreshTokenRepository refreshTokenRepository;
  private final PasswordEncoder passwordEncoder;
  private final JwtService jwtService;

  public AuthService(
      UserRepository userRepository,
      RefreshTokenRepository refreshTokenRepository,
      PasswordEncoder passwordEncoder,
      JwtService jwtService) {
    this.userRepository = userRepository;
    this.refreshTokenRepository = refreshTokenRepository;
    this.passwordEncoder = passwordEncoder;
    this.jwtService = jwtService;
  }

  @Transactional
  public AuthResponse register(RegisterRequest request) {
    String normalizedEmail = request.email().trim().toLowerCase();
    if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
      throw new IdentityException(
          HttpStatus.CONFLICT, "EMAIL_ALREADY_EXISTS", "Email is already registered");
    }

    String passwordHash = passwordEncoder.encode(request.password());
    UserEntity user =
        userRepository.save(
            new UserEntity(
                null, request.name().trim(), normalizedEmail, passwordHash, UserStatus.ACTIVE));

    log.info("Registered user id={} email={}", user.getId(), user.getEmail());
    return issueTokens(user);
  }

  @Transactional
  public AuthResponse login(LoginRequest request) {
    String normalizedEmail = request.email().trim().toLowerCase();
    UserEntity user =
        userRepository
            .findByEmailIgnoreCase(normalizedEmail)
            .orElseThrow(
                () ->
                    new IdentityException(
                        HttpStatus.UNAUTHORIZED,
                        "INVALID_CREDENTIALS",
                        "Invalid email or password"));

    if (user.getStatus() != UserStatus.ACTIVE) {
      throw new IdentityException(
          HttpStatus.FORBIDDEN, "USER_INACTIVE", "User account is not active");
    }

    if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
      throw new IdentityException(
          HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid email or password");
    }

    log.info("Authenticated user id={}", user.getId());
    return issueTokens(user);
  }

  @Transactional
  public AuthResponse refresh(RefreshTokenRequest request) {
    String tokenHash = sha256Hex(request.refreshToken());
    RefreshTokenEntity storedToken =
        refreshTokenRepository
            .findByTokenHash(tokenHash)
            .orElseThrow(
                () ->
                    new IdentityException(
                        HttpStatus.UNAUTHORIZED,
                        "INVALID_REFRESH_TOKEN",
                        "Refresh token is invalid or expired"));

    if (!storedToken.isActive()) {
      throw new IdentityException(
          HttpStatus.UNAUTHORIZED,
          "INVALID_REFRESH_TOKEN",
          "Refresh token is revoked or expired");
    }

    UserEntity user = storedToken.getUser();
    if (user.getStatus() != UserStatus.ACTIVE) {
      throw new IdentityException(
          HttpStatus.FORBIDDEN, "USER_INACTIVE", "User account is not active");
    }

    storedToken.revoke();
    refreshTokenRepository.save(storedToken);

    log.info("Rotated refresh token for user id={}", user.getId());
    return issueTokens(user);
  }

  @Transactional
  public void logout(LogoutRequest request) {
    String tokenHash = sha256Hex(request.refreshToken());
    refreshTokenRepository
        .findByTokenHash(tokenHash)
        .ifPresent(
            token -> {
              if (token.getRevokedAt() == null) {
                token.revoke();
                refreshTokenRepository.save(token);
                log.info("Revoked refresh token for user id={}", token.getUser().getId());
              }
            });
  }

  private AuthResponse issueTokens(UserEntity user) {
    String accessToken = jwtService.generateAccessToken(user);
    String rawRefreshToken = generateOpaqueRefreshToken();
    String refreshTokenHash = sha256Hex(rawRefreshToken);

    Instant expiresAt = Instant.now().plusSeconds(jwtService.getRefreshTokenExpirationSeconds());
    refreshTokenRepository.save(new RefreshTokenEntity(null, user, refreshTokenHash, expiresAt));

    return new AuthResponse(
        accessToken,
        rawRefreshToken,
        "Bearer",
        jwtService.getAccessTokenExpirationSeconds(),
        toUserResponse(user));
  }

  private UserResponse toUserResponse(UserEntity user) {
    return new UserResponse(
        user.getId(), user.getName(), user.getEmail(), user.getStatus(), user.getCreatedAt());
  }

  private String generateOpaqueRefreshToken() {
    byte[] bytes = new byte[48];
    SECURE_RANDOM.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  private String sha256Hex(String value) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(hash);
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException("SHA-256 algorithm not available", ex);
    }
  }
}
