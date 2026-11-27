package com.restaurantai.contracts;

public enum OrderStatus {
  PENDING_CONFIRMATION,
  PLACED,
  ACCEPTED,
  PREPARING,
  READY,
  OUT_FOR_DELIVERY,
  DELIVERED,
  CANCELLED
}
