package com.restaurantai.catalog.security;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "clients")
public record CatalogClientsProperties(@NotBlank String identityServiceUrl) {}
