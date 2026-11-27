package com.restaurantai.conversation.security;

import java.security.Principal;
import java.util.UUID;

public record AuthenticatedCaller(UUID userId, String email, String rawToken)
    implements Principal {

  @Override
  public String getName() {
    return userId != null ? userId.toString() : "";
  }
}
