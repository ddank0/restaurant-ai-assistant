package com.restaurantai.ai.security;

import java.util.UUID;

public record AuthenticatedCaller(UUID userId, String email, String rawToken) {

  @Override
  public String toString() {
    return "AuthenticatedCaller[userId=" + userId + ", email=" + email + "]";
  }
}
