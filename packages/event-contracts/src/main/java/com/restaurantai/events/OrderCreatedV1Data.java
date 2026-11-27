package com.restaurantai.events;

import java.math.BigDecimal;
import java.util.UUID;

public record OrderCreatedV1Data(UUID orderId, int orderNumber, BigDecimal total, String status) {}
