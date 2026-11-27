package com.restaurantai.catalog.security;

import java.util.UUID;

public record AuthenticatedCaller(UUID userId, String email, String rawToken) {}
