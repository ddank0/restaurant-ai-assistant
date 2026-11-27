package com.restaurantai.ai.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "ai")
public record AiProviderProperties(
    @NotBlank String provider,
    String apiKey,
    String model,
    @Positive int requestTimeoutMs,
    @Positive int maxTokens) {}
