package com.restaurantai.identity.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.restaurantai.identity.domain.UserEntity;
import com.restaurantai.identity.domain.UserStatus;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

  private final JwtService jwtService =
      new JwtService(
          new JwtProperties(
              "test-secret-key-with-more-than-thirty-two-characters-1234",
              "restaurant-ai-identity-test",
              900,
              604800));

  @Test
  void shouldGenerateAndParseValidAccessToken() {
    UUID userId = UUID.randomUUID();
    UserEntity user =
        new UserEntity(userId, "Gabriel", "gabriel@example.com", "hashed", UserStatus.ACTIVE);

    String token = jwtService.generateAccessToken(user);
    Optional<AuthenticatedUser> parsed = jwtService.parseAccessToken(token);

    assertThat(parsed).isPresent();
    assertThat(parsed.get().userId()).isEqualTo(userId);
    assertThat(parsed.get().email()).isEqualTo("gabriel@example.com");
    assertThat(parsed.get().name()).isEqualTo("Gabriel");
  }

  @Test
  void shouldRejectTamperedToken() {
    Optional<AuthenticatedUser> parsed = jwtService.parseAccessToken("invalid.jwt.token");
    assertThat(parsed).isEmpty();
  }
}
