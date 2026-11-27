package com.restaurantai.order.security;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "clients")
public record OrderClientsProperties(
    @NotBlank String identityServiceUrl, @NotBlank String catalogServiceUrl) {}
