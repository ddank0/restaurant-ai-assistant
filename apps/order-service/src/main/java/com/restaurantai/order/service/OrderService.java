package com.restaurantai.order.service;

import com.restaurantai.contracts.OrderStatus;
import com.restaurantai.order.domain.OrderEntity;
import com.restaurantai.order.domain.OrderItemEntity;
import com.restaurantai.order.domain.OrderStateMachine;
import com.restaurantai.order.domain.OrderStatusHistoryEntity;
import com.restaurantai.order.domain.PaymentEntity;
import com.restaurantai.order.domain.PaymentStatus;
import com.restaurantai.order.dto.OrderDtos.OrderItemResponse;
import com.restaurantai.order.dto.OrderDtos.OrderResponse;
import com.restaurantai.order.dto.OrderDtos.OrderStatusHistoryResponse;
import com.restaurantai.order.dto.OrderDtos.PaymentResponse;
import com.restaurantai.order.exception.OrderException;
import com.restaurantai.order.messaging.OutboxService;
import com.restaurantai.order.repository.OrderItemRepository;
import com.restaurantai.order.repository.OrderRepository;
import com.restaurantai.order.repository.OrderStatusHistoryRepository;
import com.restaurantai.order.repository.PaymentRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {

  private final OrderRepository orderRepository;
  private final OrderItemRepository orderItemRepository;
  private final OrderStatusHistoryRepository statusHistoryRepository;
  private final PaymentRepository paymentRepository;
  private final OrderStateMachine stateMachine;
  private final OutboxService outboxService;

  public OrderService(
      OrderRepository orderRepository,
      OrderItemRepository orderItemRepository,
      OrderStatusHistoryRepository statusHistoryRepository,
      PaymentRepository paymentRepository,
      OrderStateMachine stateMachine,
      OutboxService outboxService) {
    this.orderRepository = orderRepository;
    this.orderItemRepository = orderItemRepository;
    this.statusHistoryRepository = statusHistoryRepository;
    this.paymentRepository = paymentRepository;
    this.stateMachine = stateMachine;
    this.outboxService = outboxService;
  }

  @Transactional(readOnly = true)
  public List<OrderResponse> listOrders(
      UUID restaurantId, OrderStatus status, UUID customerId) {
    List<OrderEntity> orders =
        status != null
            ? orderRepository.findByRestaurantIdAndStatusOrderByCreatedAtDesc(restaurantId, status)
            : orderRepository.findByRestaurantIdOrderByCreatedAtDesc(restaurantId);

    if (customerId != null) {
      orders = orders.stream().filter(o -> customerId.equals(o.getCustomerId())).toList();
    }

    if (orders.isEmpty()) {
      return List.of();
    }

    List<UUID> orderIds = orders.stream().map(OrderEntity::getId).toList();

    Map<UUID, List<OrderItemEntity>> itemsByOrder =
        orderItemRepository.findByOrderIdIn(orderIds).stream()
            .collect(Collectors.groupingBy(item -> item.getOrder().getId()));

    Map<UUID, List<OrderStatusHistoryEntity>> historyByOrder =
        statusHistoryRepository.findByOrderIdInOrderByCreatedAtAsc(orderIds).stream()
            .collect(Collectors.groupingBy(h -> h.getOrder().getId()));

    Map<UUID, List<PaymentEntity>> paymentsByOrder =
        paymentRepository.findByOrderIdInOrderByCreatedAtAsc(orderIds).stream()
            .collect(Collectors.groupingBy(p -> p.getOrder().getId()));

    return orders.stream()
        .map(
            order ->
                toOrderResponse(
                    order,
                    itemsByOrder.getOrDefault(order.getId(), List.of()),
                    historyByOrder.getOrDefault(order.getId(), List.of()),
                    paymentsByOrder.getOrDefault(order.getId(), List.of())))
        .toList();
  }

  @Transactional(readOnly = true)
  public OrderResponse getById(UUID restaurantId, UUID orderId) {
    OrderEntity order = findOrderOrThrow(restaurantId, orderId);
    return loadAndMapOrderResponse(order);
  }

  @Transactional
  public OrderResponse updateStatus(
      UUID restaurantId, UUID orderId, OrderStatus targetStatus, String changedBy) {
    OrderEntity order = findOrderOrThrow(restaurantId, orderId);
    OrderStatus previousStatus = order.getStatus();

    stateMachine.validateTransition(previousStatus, targetStatus);

    order.setStatus(targetStatus);

    if (targetStatus == OrderStatus.CANCELLED
        && order.getPaymentStatus() == PaymentStatus.PENDING) {
      order.setPaymentStatus(PaymentStatus.CANCELLED);
      List<PaymentEntity> payments =
          paymentRepository.findByOrderIdOrderByCreatedAtAsc(order.getId());
      for (PaymentEntity payment : payments) {
        if (payment.getStatus() == PaymentStatus.PENDING) {
          payment.setStatus(PaymentStatus.CANCELLED);
          paymentRepository.save(payment);
        }
      }
    }

    OrderEntity saved = orderRepository.save(order);

    statusHistoryRepository.save(
        new OrderStatusHistoryEntity(
            UUID.randomUUID(), saved, previousStatus, targetStatus, changedBy));

    outboxService.enqueueOrderStatusChanged(
        restaurantId,
        saved.getId(),
        previousStatus.name(),
        targetStatus.name(),
        saved.getConversationId(),
        saved.getOrderNumber());

    return loadAndMapOrderResponse(saved);
  }

  @Transactional
  public OrderResponse cancelOrder(UUID restaurantId, UUID orderId, String changedBy) {
    return updateStatus(restaurantId, orderId, OrderStatus.CANCELLED, changedBy);
  }

  private OrderEntity findOrderOrThrow(UUID restaurantId, UUID orderId) {
    return orderRepository
        .findByIdAndRestaurantId(orderId, restaurantId)
        .orElseThrow(
            () ->
                new OrderException(
                    HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order not found for this restaurant"));
  }

  private OrderResponse loadAndMapOrderResponse(OrderEntity order) {
    List<OrderItemEntity> items = orderItemRepository.findByOrderId(order.getId());
    List<OrderStatusHistoryEntity> history =
        statusHistoryRepository.findByOrderIdOrderByCreatedAtAsc(order.getId());
    List<PaymentEntity> payments =
        paymentRepository.findByOrderIdOrderByCreatedAtAsc(order.getId());
    return toOrderResponse(order, items, history, payments);
  }

  private OrderResponse toOrderResponse(
      OrderEntity order,
      List<OrderItemEntity> items,
      List<OrderStatusHistoryEntity> history,
      List<PaymentEntity> payments) {
    List<OrderItemResponse> itemResponses =
        items.stream().map(OrderCheckoutService::toOrderItemResponse).toList();

    List<OrderStatusHistoryResponse> historyResponses =
        history.stream()
            .map(
                h ->
                    new OrderStatusHistoryResponse(
                        h.getId(),
                        h.getPreviousStatus(),
                        h.getNewStatus(),
                        h.getChangedBy(),
                        h.getCreatedAt()))
            .toList();

    List<PaymentResponse> paymentResponses =
        payments.stream()
            .map(
                p ->
                    new PaymentResponse(
                        p.getId(),
                        p.getMethod(),
                        p.getStatus(),
                        p.getAmount(),
                        p.getCreatedAt()))
            .toList();

    return new OrderResponse(
        order.getId(),
        order.getRestaurantId(),
        order.getCustomerId(),
        order.getConversationId(),
        order.getOrderNumber(),
        order.getStatus(),
        order.getDeliveryType(),
        order.getSubtotal(),
        order.getDeliveryFee(),
        order.getTotal(),
        order.getPaymentMethod(),
        order.getPaymentStatus(),
        order.getDeliveryAddressSnapshot(),
        order.getNotes(),
        itemResponses,
        historyResponses,
        paymentResponses,
        order.getCreatedAt(),
        order.getUpdatedAt());
  }
}
