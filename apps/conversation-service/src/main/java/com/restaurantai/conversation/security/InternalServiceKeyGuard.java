package com.restaurantai.conversation.security;

import com.restaurantai.conversation.exception.ConversationException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class InternalServiceKeyGuard {

  private final byte[] expectedKeyDigest;

  public InternalServiceKeyGuard(InternalServiceProperties properties) {
    this.expectedKeyDigest = sha256(properties.serviceKey().trim());
  }

  public void requireValidKey(String providedKey) {
    if (providedKey == null || providedKey.isBlank()) {
      throw new ConversationException(
          HttpStatus.UNAUTHORIZED,
          "INVALID_INTERNAL_SERVICE_KEY",
          "Missing or invalid internal service key");
    }

    // Compara hashes SHA-256 em tempo constante para evitar vazamento por timing ou tamanho.
    byte[] providedDigest = sha256(providedKey.trim());
    if (!MessageDigest.isEqual(providedDigest, expectedKeyDigest)) {
      throw new ConversationException(
          HttpStatus.UNAUTHORIZED,
          "INVALID_INTERNAL_SERVICE_KEY",
          "Missing or invalid internal service key");
    }
  }

  private static byte[] sha256(String value) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return digest.digest(value.getBytes(StandardCharsets.UTF_8));
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException("SHA-256 algorithm not available", ex);
    }
  }
}
