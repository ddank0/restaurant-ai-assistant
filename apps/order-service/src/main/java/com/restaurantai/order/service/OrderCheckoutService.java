package com.restaurantai.order.service;

import com.restaurantai.contracts.OrderStatus;
import com.restaurantai.order.client.CatalogClient;
import com.restaurantai.order.client.CatalogClient.CatalogDeliveryZone;
import com.restaurantai.order.client.CatalogClient.CatalogSnapshot;
import com.restaurantai.order.domain.CartEntity;
import com.restaurantai.order.domain.CartItemEntity;
import com.restaurantai.order.domain.CartStatus;
import com.restaurantai.order.domain.DeliveryType;
import com.restaurantai.order.domain.OrderEntity;
import com.restaurantai.order.domain.OrderItemEntity;
import com.restaurantai.order.domain.OrderItemOptionEntity;
import com.restaurantai.order.domain.OrderStatusHistoryEntity;
import com.restaurantai.order.domain.PaymentEntity;
import com.restaurantai.order.domain.PaymentStatus;
import com.restaurantai.order.dto.OrderDtos.CartItemOptionRequest;
import com.restaurantai.order.dto.OrderDtos.CheckoutRequest;
import com.restaurantai.order.dto.OrderDtos.CheckoutResponse;
import com.restaurantai.order.dto.OrderDtos.OrderItemOptionResponse;
import com.restaurantai.order.dto.OrderDtos.OrderItemResponse;
import com.restaurantai.order.exception.OrderException;
import com.restaurantai.order.messaging.OutboxService;
import com.restaurantai.order.repository.CartRepository;
import com.restaurantai.order.repository.OrderItemRepository;
import com.restaurantai.order.repository.OrderRepository;
import com.restaurantai.order.repository.OrderStatusHistoryRepository;
import com.restaurantai.order.repository.PaymentRepository;
import com.restaurantai.order.service.CatalogPricingValidator.ValidatedOptionSelection;
import com.restaurantai.order.service.CatalogPricingValidator.ValidatedProductSelection;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderCheckoutService {

  private static final int DEFAULT_INITIAL_ORDER_NUMBER = 1000;
  private static final BigDecimal ZERO_AMOUNT = new BigDecimal("0.00");

  private final CartRepository cartRepository;
  private final OrderRepository orderRepository;
  private final OrderItemRepository orderItemRepository;
  private final OrderStatusHistoryRepository statusHistoryRepository;
  private final PaymentRepository paymentRepository;
  private final CatalogClient catalogClient;
  private final CatalogPricingValidator pricingValidator;
  private final OutboxService outboxService;

  public OrderCheckoutService(
      CartRepository cartRepository,
      OrderRepository orderRepository,
      OrderItemRepository orderItemRepository,
      OrderStatusHistoryRepository statusHistoryRepository,
      PaymentRepository paymentRepository,
      CatalogClient catalogClient,
      CatalogPricingValidator pricingValidator,
      OutboxService outboxService) {
    this.cartRepository = cartRepository;
    this.orderRepository = orderRepository;
    this.orderItemRepository = orderItemRepository;
    this.statusHistoryRepository = statusHistoryRepository;
    this.paymentRepository = paymentRepository;
    this.catalogClient = catalogClient;
    this.pricingValidator = pricingValidator;
    this.outboxService = outboxService;
  }

  @Transactional
  public CheckoutResult checkout(
      UUID cartId, String idempotencyKeyHeader, CheckoutRequest request) {
    String idempotencyKey = validateIdempotencyKey(idempotencyKeyHeader);

    CartEntity cart =
        cartRepository
            .findById(cartId)
            .orElseThrow(
                () -> new OrderException(HttpStatus.NOT_FOUND, "CART_NOT_FOUND", "Cart not found"));

    UUID restaurantId = cart.getRestaurantId();
    MDC.put("tenantId", restaurantId.toString());

    // Serializa checkouts por restaurante na transacao atual para evitar colisao de order_number e corrida de idempotencia.
    orderRepository.acquireRestaurantOrderLock(restaurantId);

    Optional<OrderEntity> existing =
        orderRepository.findByRestaurantIdAndIdempotencyKey(restaurantId, idempotencyKey);
    if (existing.isPresent()) {
      OrderEntity existingOrder = existing.get();
      List<OrderItemEntity> existingItems =
          orderItemRepository.findByOrderId(existingOrder.getId());
      return new CheckoutResult(toCheckoutResponse(existingOrder, existingItems), true);
    }

    if (cart.getStatus() != CartStatus.OPEN) {
      throw new OrderException(
          HttpStatus.CONFLICT, "CART_NOT_OPEN", "Cart is already checked out or closed");
    }

    if (cart.getItems().isEmpty()) {
      throw new OrderException(
          HttpStatus.BAD_REQUEST, "EMPTY_CART", "Cannot checkout an empty cart");
    }

    // Revalida catalogo real no momento do checkout sem confiar em precos previamente armazenados ou enviados pelo cliente.
    CatalogSnapshot catalog = catalogClient.getPublicCatalog(restaurantId);

    BigDecimal deliveryFee = resolveDeliveryFee(request, catalog);
    Map<String, Object> deliveryAddressSnapshot =
        request.deliveryType() == DeliveryType.DELIVERY ? request.deliveryAddress() : null;

    List<RevalidatedCartLine> revalidatedLines = new ArrayList<>();
    BigDecimal subtotal = ZERO_AMOUNT;

    for (CartItemEntity cartItem : cart.getItems()) {
      List<CartItemOptionRequest> optionSelections =
          cartItem.getOptions().stream()
              .map(opt -> new CartItemOptionRequest(opt.getOptionId(), opt.getOptionItemId()))
              .toList();

      ValidatedProductSelection validated =
          pricingValidator.validateSelection(catalog, cartItem.getProductId(), optionSelections);

      BigDecimal lineSubtotal =
          validated
              .unitPrice()
              .multiply(BigDecimal.valueOf(cartItem.getQuantity()))
              .setScale(2, RoundingMode.HALF_UP);

      subtotal = subtotal.add(lineSubtotal).setScale(2, RoundingMode.HALF_UP);
      revalidatedLines.add(
          new RevalidatedCartLine(
              validated, cartItem.getQuantity(), lineSubtotal, cartItem.getNotes()));
    }

    BigDecimal total = subtotal.add(deliveryFee).setScale(2, RoundingMode.HALF_UP);
    int nextOrderNumber =
        orderRepository
                .findMaxOrderNumberByRestaurantId(restaurantId)
                .orElse(DEFAULT_INITIAL_ORDER_NUMBER)
            + 1;

    OrderEntity order =
        new OrderEntity(
            UUID.randomUUID(),
            restaurantId,
            cart.getCustomerId(),
            cart.getConversationId(),
            nextOrderNumber,
            OrderStatus.PLACED,
            request.deliveryType(),
            subtotal,
            deliveryFee,
            total,
            request.paymentMethod(),
            PaymentStatus.PENDING,
            deliveryAddressSnapshot,
            request.notes(),
            idempotencyKey);

    for (RevalidatedCartLine line : revalidatedLines) {
      OrderItemEntity orderItem =
          new OrderItemEntity(
              UUID.randomUUID(),
              order,
              line.product().productId(),
              line.product().productName(),
              line.quantity(),
              line.product().unitPrice(),
              line.lineSubtotal(),
              line.notes());

      for (ValidatedOptionSelection opt : line.product().options()) {
        orderItem
            .getOptions()
            .add(
                new OrderItemOptionEntity(
                    UUID.randomUUID(),
                    orderItem,
                    opt.optionName(),
                    opt.itemName(),
                    opt.priceDelta()));
      }

      order.getItems().add(orderItem);
    }

    OrderEntity savedOrder = orderRepository.save(order);

    paymentRepository.save(
        new PaymentEntity(
            UUID.randomUUID(),
            savedOrder,
            request.paymentMethod(),
            PaymentStatus.PENDING,
            total));

    statusHistoryRepository.save(
        new OrderStatusHistoryEntity(
            UUID.randomUUID(), savedOrder, null, OrderStatus.PLACED, "CUSTOMER"));

    cart.setStatus(CartStatus.CHECKED_OUT);
    cartRepository.save(cart);

    outboxService.enqueueOrderCreated(
        restaurantId,
        savedOrder.getId(),
        savedOrder.getOrderNumber(),
        savedOrder.getTotal(),
        savedOrder.getStatus().name(),
        savedOrder.getConversationId());

    return new CheckoutResult(toCheckoutResponse(savedOrder, savedOrder.getItems()), false);
  }

  private String validateIdempotencyKey(String header) {
    if (header == null || header.isBlank()) {
      throw new OrderException(
          HttpStatus.BAD_REQUEST,
          "MISSING_IDEMPOTENCY_KEY",
          "Idempotency-Key header is required");
    }
    String trimmed = header.trim();
    if (trimmed.length() > 120) {
      throw new OrderException(
          HttpStatus.BAD_REQUEST,
          "INVALID_IDEMPOTENCY_KEY",
          "Idempotency-Key must not exceed 120 characters");
    }
    return trimmed;
  }

  private BigDecimal resolveDeliveryFee(CheckoutRequest request, CatalogSnapshot catalog) {
    if (request.deliveryType() == DeliveryType.PICKUP) {
      return ZERO_AMOUNT;
    }

    if (request.deliveryZoneId() == null) {
      throw new OrderException(
          HttpStatus.BAD_REQUEST,
          "MISSING_DELIVERY_ZONE",
          "deliveryZoneId is required when deliveryType is DELIVERY");
    }

    if (request.deliveryAddress() == null || request.deliveryAddress().isEmpty()) {
      throw new OrderException(
          HttpStatus.BAD_REQUEST,
          "MISSING_DELIVERY_ADDRESS",
          "deliveryAddress is required when deliveryType is DELIVERY");
    }

    CatalogDeliveryZone zone =
        catalog.activeDeliveryZonesById().get(request.deliveryZoneId());
    if (zone == null || !zone.active()) {
      throw new OrderException(
          HttpStatus.BAD_REQUEST,
          "INVALID_DELIVERY_ZONE",
          "Delivery zone is invalid or inactive for this restaurant");
    }

    return zone.fee().setScale(2, RoundingMode.HALF_UP);
  }

  static CheckoutResponse toCheckoutResponse(OrderEntity order, List<OrderItemEntity> items) {
    List<OrderItemResponse> itemResponses =
        items.stream().map(OrderCheckoutService::toOrderItemResponse).toList();

    return new CheckoutResponse(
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
        order.getIdempotencyKey(),
        itemResponses,
        order.getCreatedAt());
  }

  static OrderItemResponse toOrderItemResponse(OrderItemEntity item) {
    List<OrderItemOptionResponse> optionResponses =
        item.getOptions().stream()
            .map(
                opt ->
                    new OrderItemOptionResponse(
                        opt.getId(),
                        opt.getOptionName(),
                        opt.getItemName(),
                        opt.getPriceDelta()))
            .toList();

    return new OrderItemResponse(
        item.getId(),
        item.getProductId(),
        item.getProductName(),
        item.getQuantity(),
        item.getUnitPrice(),
        item.getSubtotal(),
        item.getNotes(),
        optionResponses);
  }

  private record RevalidatedCartLine(
      ValidatedProductSelection product, int quantity, BigDecimal lineSubtotal, String notes) {}

  public record CheckoutResult(CheckoutResponse response, boolean idempotentReplay) {}
}
