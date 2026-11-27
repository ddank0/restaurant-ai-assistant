package com.restaurantai.order.domain;

public enum OutboxStatus {
  PENDING,
  PUBLISHED,
  FAILED
}
