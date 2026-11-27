package com.restaurantai.conversation.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import org.springframework.stereotype.Component;

@Component
public class SessionTokenService {

  private static final int TOKEN_BYTE_LENGTH = 32;
  private final SecureRandom secureRandom = new SecureRandom();

  public String generateToken() {
    byte[] bytes = new byte[TOKEN_BYTE_LENGTH];
    secureRandom.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  public String hashToken(String rawToken) {
    if (rawToken == null || rawToken.isBlank()) {
      throw new IllegalArgumentException("Session token must not be blank");
    }
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      byte[] hashed = digest.digest(rawToken.trim().getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(hashed);
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException("SHA-256 algorithm not available", ex);
    }
  }

  public boolean matches(String rawToken, String expectedHash) {
    if (rawToken == null || rawToken.isBlank() || expectedHash == null || expectedHash.isBlank()) {
      return false;
    }
    byte[] actualBytes = hashToken(rawToken).getBytes(StandardCharsets.UTF_8);
    byte[] expectedBytes = expectedHash.trim().toLowerCase().getBytes(StandardCharsets.UTF_8);
    return MessageDigest.isEqual(actualBytes, expectedBytes);
  }
}
