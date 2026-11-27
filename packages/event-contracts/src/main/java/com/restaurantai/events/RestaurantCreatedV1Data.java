package com.restaurantai.events;

import java.util.UUID;

public record RestaurantCreatedV1Data(UUID restaurantId, String name, String slug) {}
