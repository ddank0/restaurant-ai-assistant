package com.restaurantai.events;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record OrderCreatedV1Data(
    UUID orderId, int orderNumber, BigDecimal total, String status, UUID conversationId) {

  public OrderCreatedV1Data(UUID orderId, int orderNumber, BigDecimal total, String status) {
    this(orderId, orderNumber, total, status, null);
  }
}
