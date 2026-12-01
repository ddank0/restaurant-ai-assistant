package com.restaurantai.ai.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "internal")
public record AiInternalProperties(@NotBlank String serviceKey) {

  @Override
  public String toString() {
    return "AiInternalProperties[serviceKey=***]";
  }
}
