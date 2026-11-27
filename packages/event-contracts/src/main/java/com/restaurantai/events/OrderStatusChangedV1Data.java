package com.restaurantai.events;

import java.util.UUID;

public record OrderStatusChangedV1Data(UUID orderId, String previousStatus, String newStatus) {}
