package com.restaurantai.conversation.security;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "internal")
public record InternalServiceProperties(@NotBlank String serviceKey) {

  @Override
  public String toString() {
    return "InternalServiceProperties[serviceKey=***]";
  }
}
