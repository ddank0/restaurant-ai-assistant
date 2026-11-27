package com.restaurantai.conversation.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Component;

@Component
public class ConversationJwtTokenValidator {

  private static final String BEARER_PREFIX = "Bearer ";

  private final ConversationJwtProperties properties;
  private final SecretKey signingKey;

  public ConversationJwtTokenValidator(ConversationJwtProperties properties) {
    this.properties = properties;
    this.signingKey = Keys.hmacShaKeyFor(properties.secret().getBytes(StandardCharsets.UTF_8));
  }

  public Optional<AuthenticatedCaller> parseBearerHeader(String authorizationHeader) {
    if (authorizationHeader == null || !authorizationHeader.startsWith(BEARER_PREFIX)) {
      return Optional.empty();
    }
    String token = authorizationHeader.substring(BEARER_PREFIX.length()).trim();
    if (token.isEmpty()) {
      return Optional.empty();
    }
    try {
      Claims claims =
          Jwts.parser()
              .verifyWith(signingKey)
              .requireIssuer(properties.issuer())
              .build()
              .parseSignedClaims(token)
              .getPayload();

      UUID userId = UUID.fromString(claims.getSubject());
      String email = claims.get("email", String.class);
      return Optional.of(new AuthenticatedCaller(userId, email, token));
    } catch (JwtException | IllegalArgumentException ex) {
      return Optional.empty();
    }
  }
}
