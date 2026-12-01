package com.restaurantai.ai.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "clients")
public record AiClientsProperties(
    @NotBlank String identityServiceUrl,
    @NotBlank String catalogServiceUrl,
    @NotBlank String orderServiceUrl,
    @NotBlank String conversationServiceUrl) {}
