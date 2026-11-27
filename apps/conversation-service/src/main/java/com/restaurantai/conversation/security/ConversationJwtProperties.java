package com.restaurantai.conversation.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "security.jwt")
public record ConversationJwtProperties(String secret, String issuer) {}
