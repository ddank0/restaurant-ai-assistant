package com.restaurantai.notification.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "clients")
public record NotificationClientsProperties(String identityServiceUrl) {}
