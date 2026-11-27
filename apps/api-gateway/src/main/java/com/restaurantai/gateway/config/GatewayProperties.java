package com.restaurantai.gateway.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "gateway")
public record GatewayProperties(
    @NotBlank String corsOrigin,
    @NotBlank String identityServiceUrl,
    @NotBlank String catalogServiceUrl,
    @NotBlank String orderServiceUrl,
    @NotBlank String conversationServiceUrl,
    @NotBlank String aiServiceUrl,
    @NotBlank String notificationServiceUrl) {}
