package com.restaurantai.events;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record OrderStatusChangedV1Data(
    UUID orderId,
    String previousStatus,
    String newStatus,
    UUID conversationId,
    Integer orderNumber) {

  public OrderStatusChangedV1Data(UUID orderId, String previousStatus, String newStatus) {
    this(orderId, previousStatus, newStatus, null, null);
  }

  public OrderStatusChangedV1Data(
      UUID orderId, String previousStatus, String newStatus, UUID conversationId) {
    this(orderId, previousStatus, newStatus, conversationId, null);
  }
}
