package com.restaurantai.conversation.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "clients")
public record ConversationClientsProperties(String identityServiceUrl) {}
