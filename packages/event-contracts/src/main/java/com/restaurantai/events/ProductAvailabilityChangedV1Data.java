package com.restaurantai.events;

import java.util.UUID;

public record ProductAvailabilityChangedV1Data(UUID productId, boolean available) {}
