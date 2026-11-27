package com.restaurantai.order.security;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "security.jwt")
public record OrderJwtProperties(
    @NotBlank @Size(min = 32) String secret, @NotBlank String issuer) {}
