package com.restaurantai.order.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.restaurantai.contracts.OrderStatus;
import com.restaurantai.order.exception.OrderException;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpStatus;

class OrderStateMachineTest {

  private final OrderStateMachine stateMachine = new OrderStateMachine();

  static Stream<Arguments> validTransitions() {
    return Stream.of(
        Arguments.of(OrderStatus.PENDING_CONFIRMATION, OrderStatus.PLACED),
        Arguments.of(OrderStatus.PENDING_CONFIRMATION, OrderStatus.CANCELLED),
        Arguments.of(OrderStatus.PLACED, OrderStatus.ACCEPTED),
        Arguments.of(OrderStatus.PLACED, OrderStatus.CANCELLED),
        Arguments.of(OrderStatus.ACCEPTED, OrderStatus.PREPARING),
        Arguments.of(OrderStatus.ACCEPTED, OrderStatus.CANCELLED),
        Arguments.of(OrderStatus.PREPARING, OrderStatus.READY),
        Arguments.of(OrderStatus.PREPARING, OrderStatus.CANCELLED),
        Arguments.of(OrderStatus.READY, OrderStatus.OUT_FOR_DELIVERY),
        Arguments.of(OrderStatus.READY, OrderStatus.DELIVERED),
        Arguments.of(OrderStatus.READY, OrderStatus.CANCELLED),
        Arguments.of(OrderStatus.OUT_FOR_DELIVERY, OrderStatus.DELIVERED),
        Arguments.of(OrderStatus.OUT_FOR_DELIVERY, OrderStatus.CANCELLED));
  }

  static Stream<Arguments> invalidTransitions() {
    return Stream.of(
        Arguments.of(OrderStatus.PLACED, OrderStatus.DELIVERED),
        Arguments.of(OrderStatus.PLACED, OrderStatus.PREPARING),
        Arguments.of(OrderStatus.PLACED, OrderStatus.READY),
        Arguments.of(OrderStatus.ACCEPTED, OrderStatus.DELIVERED),
        Arguments.of(OrderStatus.PREPARING, OrderStatus.DELIVERED),
        Arguments.of(OrderStatus.OUT_FOR_DELIVERY, OrderStatus.ACCEPTED),
        Arguments.of(OrderStatus.PLACED, OrderStatus.PLACED),
        Arguments.of(OrderStatus.DELIVERED, OrderStatus.CANCELLED),
        Arguments.of(OrderStatus.DELIVERED, OrderStatus.PLACED),
        Arguments.of(OrderStatus.CANCELLED, OrderStatus.PLACED),
        Arguments.of(OrderStatus.CANCELLED, OrderStatus.ACCEPTED));
  }

  @ParameterizedTest
  @MethodSource("validTransitions")
  void shouldAllowValidStatusTransitions(OrderStatus current, OrderStatus target) {
    assertThat(stateMachine.canTransition(current, target)).isTrue();
    assertThatCode(() -> stateMachine.validateTransition(current, target))
        .doesNotThrowAnyException();
  }

  @ParameterizedTest
  @MethodSource("invalidTransitions")
  void shouldRejectInvalidJumpsAndTerminalStates(OrderStatus current, OrderStatus target) {
    assertThat(stateMachine.canTransition(current, target)).isFalse();
    assertThatThrownBy(() -> stateMachine.validateTransition(current, target))
        .isInstanceOf(OrderException.class)
        .satisfies(
            ex -> {
              OrderException oe = (OrderException) ex;
              assertThat(oe.getStatus()).isEqualTo(HttpStatus.CONFLICT);
              assertThat(oe.getCode()).isEqualTo("INVALID_STATUS_TRANSITION");
            });
  }

  @Test
  void shouldRejectAllOutgoingTransitionsFromTerminalStates() {
    for (OrderStatus target : OrderStatus.values()) {
      assertThat(stateMachine.canTransition(OrderStatus.DELIVERED, target)).isFalse();
      assertThat(stateMachine.canTransition(OrderStatus.CANCELLED, target)).isFalse();
    }
  }
}
