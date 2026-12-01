package com.restaurantai.notification.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "security.jwt")
public record NotificationJwtProperties(String secret, String issuer) {}
