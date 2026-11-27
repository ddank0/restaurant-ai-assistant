package com.restaurantai.order.domain;

import com.restaurantai.contracts.OrderStatus;
import com.restaurantai.order.exception.OrderException;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class OrderStateMachine {

  private static final Map<OrderStatus, Set<OrderStatus>> ALLOWED_TRANSITIONS;

  static {
    Map<OrderStatus, Set<OrderStatus>> transitions = new EnumMap<>(OrderStatus.class);
    transitions.put(
        OrderStatus.PENDING_CONFIRMATION, EnumSet.of(OrderStatus.PLACED, OrderStatus.CANCELLED));
    transitions.put(OrderStatus.PLACED, EnumSet.of(OrderStatus.ACCEPTED, OrderStatus.CANCELLED));
    transitions.put(OrderStatus.ACCEPTED, EnumSet.of(OrderStatus.PREPARING, OrderStatus.CANCELLED));
    transitions.put(OrderStatus.PREPARING, EnumSet.of(OrderStatus.READY, OrderStatus.CANCELLED));
    transitions.put(
        OrderStatus.READY,
        EnumSet.of(OrderStatus.OUT_FOR_DELIVERY, OrderStatus.DELIVERED, OrderStatus.CANCELLED));
    transitions.put(
        OrderStatus.OUT_FOR_DELIVERY, EnumSet.of(OrderStatus.DELIVERED, OrderStatus.CANCELLED));
    transitions.put(OrderStatus.DELIVERED, EnumSet.noneOf(OrderStatus.class));
    transitions.put(OrderStatus.CANCELLED, EnumSet.noneOf(OrderStatus.class));
    ALLOWED_TRANSITIONS = Map.copyOf(transitions);
  }

  public boolean canTransition(OrderStatus current, OrderStatus target) {
    if (current == null || target == null) {
      return false;
    }
    return ALLOWED_TRANSITIONS.getOrDefault(current, Set.of()).contains(target);
  }

  public void validateTransition(OrderStatus current, OrderStatus target) {
    if (!canTransition(current, target)) {
      throw new OrderException(
          HttpStatus.CONFLICT,
          "INVALID_STATUS_TRANSITION",
          String.format("Invalid order status transition from %s to %s", current, target));
    }
  }
}
