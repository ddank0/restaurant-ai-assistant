package com.restaurantai.identity.security;

import com.restaurantai.identity.domain.UserEntity;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

  private final JwtProperties properties;
  private final SecretKey signingKey;

  public JwtService(JwtProperties properties) {
    this.properties = properties;
    this.signingKey = Keys.hmacShaKeyFor(properties.secret().getBytes(StandardCharsets.UTF_8));
  }

  public String generateAccessToken(UserEntity user) {
    Instant now = Instant.now();
    Instant expiresAt = now.plusSeconds(properties.accessTokenExpirationSeconds());

    return Jwts.builder()
        .issuer(properties.issuer())
        .subject(user.getId().toString())
        .claim("email", user.getEmail())
        .claim("name", user.getName())
        .issuedAt(Date.from(now))
        .expiration(Date.from(expiresAt))
        .signWith(signingKey)
        .compact();
  }

  public Optional<AuthenticatedUser> parseAccessToken(String token) {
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
      String name = claims.get("name", String.class);
      return Optional.of(new AuthenticatedUser(userId, email, name));
    } catch (JwtException | IllegalArgumentException ex) {
      return Optional.empty();
    }
  }

  public long getAccessTokenExpirationSeconds() {
    return properties.accessTokenExpirationSeconds();
  }

  public long getRefreshTokenExpirationSeconds() {
    return properties.refreshTokenExpirationSeconds();
  }
}
