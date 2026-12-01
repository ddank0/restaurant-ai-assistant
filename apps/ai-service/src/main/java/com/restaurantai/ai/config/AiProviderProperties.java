package com.restaurantai.ai.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "ai")
public record AiProviderProperties(
    @NotBlank String provider,
    String baseUrl,
    String apiKey,
    String model,
    @Positive int requestTimeoutMs,
    @Positive int maxTokens) {

  public String effectiveBaseUrl() {
    if (baseUrl == null || baseUrl.isBlank()) {
      return "https://api.openai.com";
    }
    String trimmed = baseUrl.trim();
    return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
  }

  public String effectiveModel() {
    if (model == null || model.isBlank()) {
      return "gpt-4o-mini";
    }
    return model.trim();
  }

  @Override
  public String toString() {
    // Nunca expor apiKey em logs ou representacoes textuais.
    return "AiProviderProperties[provider="
        + provider
        + ", baseUrl="
        + effectiveBaseUrl()
        + ", model="
        + effectiveModel()
        + ", requestTimeoutMs="
        + requestTimeoutMs
        + ", maxTokens="
        + maxTokens
        + "]";
  }
}
