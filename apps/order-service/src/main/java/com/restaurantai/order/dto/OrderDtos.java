package com.restaurantai.order.dto;

import com.restaurantai.contracts.OrderStatus;
import com.restaurantai.order.domain.CartStatus;
import com.restaurantai.order.domain.DeliveryType;
import com.restaurantai.order.domain.PaymentMethod;
import com.restaurantai.order.domain.PaymentStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class OrderDtos {

  private OrderDtos() {}

  public record CreateCartRequest(
      @NotNull UUID restaurantId, UUID customerId, UUID conversationId) {}

  public record CartItemOptionRequest(UUID optionId, @NotNull UUID optionItemId) {}

  public record AddCartItemRequest(
      @NotNull UUID productId,
      @NotNull @Min(1) Integer quantity,
      String notes,
      @Valid List<CartItemOptionRequest> options) {}

  public record UpdateCartItemRequest(
      @Min(1) Integer quantity, String notes, @Valid List<CartItemOptionRequest> options) {}

  public record CartItemOptionResponse(
      UUID id,
      UUID optionId,
      UUID optionItemId,
      String optionName,
      String itemName,
      BigDecimal priceDelta) {}

  public record CartItemResponse(
      UUID id,
      UUID productId,
      String productName,
      int quantity,
      BigDecimal unitPrice,
      BigDecimal subtotal,
      String notes,
      List<CartItemOptionResponse> options) {}

  public record CartResponse(
      UUID id,
      UUID restaurantId,
      UUID customerId,
      UUID conversationId,
      CartStatus status,
      List<CartItemResponse> items,
      BigDecimal subtotal,
      Instant createdAt,
      Instant updatedAt) {}

  public record CheckoutRequest(
      @NotNull DeliveryType deliveryType,
      UUID deliveryZoneId,
      Map<String, Object> deliveryAddress,
      @NotNull PaymentMethod paymentMethod,
      String notes) {}

  public record OrderItemOptionResponse(
      UUID id, String optionName, String itemName, BigDecimal priceDelta) {}

  public record OrderItemResponse(
      UUID id,
      UUID productId,
      String productName,
      int quantity,
      BigDecimal unitPrice,
      BigDecimal subtotal,
      String notes,
      List<OrderItemOptionResponse> options) {}

  public record OrderStatusHistoryResponse(
      UUID id,
      OrderStatus previousStatus,
      OrderStatus newStatus,
      String changedBy,
      Instant createdAt) {}

  public record PaymentResponse(
      UUID id, PaymentMethod method, PaymentStatus status, BigDecimal amount, Instant createdAt) {}

  public record CheckoutResponse(
      UUID orderId,
      UUID restaurantId,
      UUID customerId,
      UUID conversationId,
      int orderNumber,
      OrderStatus status,
      DeliveryType deliveryType,
      BigDecimal subtotal,
      BigDecimal deliveryFee,
      BigDecimal total,
      PaymentMethod paymentMethod,
      PaymentStatus paymentStatus,
      Map<String, Object> deliveryAddressSnapshot,
      String notes,
      String idempotencyKey,
      List<OrderItemResponse> items,
      Instant createdAt) {}

  public record OrderResponse(
      UUID id,
      UUID restaurantId,
      UUID customerId,
      UUID conversationId,
      int orderNumber,
      OrderStatus status,
      DeliveryType deliveryType,
      BigDecimal subtotal,
      BigDecimal deliveryFee,
      BigDecimal total,
      PaymentMethod paymentMethod,
      PaymentStatus paymentStatus,
      Map<String, Object> deliveryAddressSnapshot,
      String notes,
      List<OrderItemResponse> items,
      List<OrderStatusHistoryResponse> statusHistory,
      List<PaymentResponse> payments,
      Instant createdAt,
      Instant updatedAt) {}

  public record UpdateOrderStatusRequest(@NotNull OrderStatus status) {}

  public record CancelOrderRequest(String reason) {}
}
