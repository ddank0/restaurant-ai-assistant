package com.restaurantai.conversation.security;

import java.util.Arrays;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "cors")
public record ConversationCorsProperties(String origin) {

  public String[] allowedOriginsArray() {
    if (origin == null || origin.isBlank()) {
      return new String[] {"http://localhost:5173"};
    }
    return Arrays.stream(origin.split(","))
        .map(String::trim)
        .filter(s -> !s.isEmpty())
        .toArray(String[]::new);
  }
}
