package com.restaurantai.order.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.restaurantai.contracts.OrderStatus;
import com.restaurantai.events.EventTypes;
import com.restaurantai.order.client.CatalogClient;
import com.restaurantai.order.client.CatalogClient.CatalogDeliveryZone;
import com.restaurantai.order.client.CatalogClient.CatalogOption;
import com.restaurantai.order.client.CatalogClient.CatalogOptionItem;
import com.restaurantai.order.client.CatalogClient.CatalogProduct;
import com.restaurantai.order.client.CatalogClient.CatalogSnapshot;
import com.restaurantai.order.domain.CartEntity;
import com.restaurantai.order.domain.CartItemEntity;
import com.restaurantai.order.domain.CartItemOptionEntity;
import com.restaurantai.order.domain.CartStatus;
import com.restaurantai.order.domain.DeliveryType;
import com.restaurantai.order.domain.OrderEntity;
import com.restaurantai.order.domain.OrderItemEntity;
import com.restaurantai.order.domain.OrderStatusHistoryEntity;
import com.restaurantai.order.domain.OutboxEventEntity;
import com.restaurantai.order.domain.OutboxStatus;
import com.restaurantai.order.domain.PaymentEntity;
import com.restaurantai.order.domain.PaymentMethod;
import com.restaurantai.order.domain.PaymentStatus;
import com.restaurantai.order.dto.OrderDtos.CheckoutRequest;
import com.restaurantai.order.exception.OrderException;
import com.restaurantai.order.messaging.OutboxService;
import com.restaurantai.order.repository.CartRepository;
import com.restaurantai.order.repository.OrderItemRepository;
import com.restaurantai.order.repository.OrderRepository;
import com.restaurantai.order.repository.OrderStatusHistoryRepository;
import com.restaurantai.order.repository.OutboxEventRepository;
import com.restaurantai.order.repository.PaymentRepository;
import com.restaurantai.order.service.OrderCheckoutService.CheckoutResult;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;

class OrderCheckoutServiceTest {

  private CartRepository cartRepository;
  private OrderRepository orderRepository;
  private OrderItemRepository orderItemRepository;
  private OrderStatusHistoryRepository statusHistoryRepository;
  private PaymentRepository paymentRepository;
  private OutboxEventRepository outboxEventRepository;
  private CatalogClient catalogClient;
  private OrderCheckoutService checkoutService;

  @BeforeEach
  void setUp() {
    cartRepository = mock(CartRepository.class);
    orderRepository = mock(OrderRepository.class);
    orderItemRepository = mock(OrderItemRepository.class);
    statusHistoryRepository = mock(OrderStatusHistoryRepository.class);
    paymentRepository = mock(PaymentRepository.class);
    outboxEventRepository = mock(OutboxEventRepository.class);
    catalogClient = mock(CatalogClient.class);

    ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
    OutboxService outboxService = new OutboxService(outboxEventRepository, objectMapper);
    CatalogPricingValidator pricingValidator = new CatalogPricingValidator();

    checkoutService =
        new OrderCheckoutService(
            cartRepository,
            orderRepository,
            orderItemRepository,
            statusHistoryRepository,
            paymentRepository,
            catalogClient,
            pricingValidator,
            outboxService);

    when(orderRepository.save(any(OrderEntity.class))).thenAnswer(inv -> inv.getArgument(0));
    when(cartRepository.save(any(CartEntity.class))).thenAnswer(inv -> inv.getArgument(0));
    when(paymentRepository.save(any(PaymentEntity.class))).thenAnswer(inv -> inv.getArgument(0));
    when(statusHistoryRepository.save(any(OrderStatusHistoryEntity.class)))
        .thenAnswer(inv -> inv.getArgument(0));
    when(outboxEventRepository.save(any(OutboxEventEntity.class)))
        .thenAnswer(inv -> inv.getArgument(0));
  }

  @AfterEach
  void tearDown() {
    MDC.clear();
  }

  @Test
  void shouldRecalculateRealCatalogPricesDeliveryFeeHistoryAndOutboxOnCheckout() {
    UUID restaurantId = UUID.randomUUID();
    UUID customerId = UUID.randomUUID();
    UUID cartId = UUID.randomUUID();
    UUID productId = UUID.randomUUID();
    UUID optionId = UUID.randomUUID();
    UUID optionItemId = UUID.randomUUID();
    UUID zoneId = UUID.randomUUID();

    CartEntity cart =
        new CartEntity(cartId, restaurantId, customerId, null, CartStatus.OPEN);
    // Preco antigo no carrinho (10.00) deve ser ignorado e substituido pelo preco real do catalogo (32.50 + 4.00 = 36.50).
    CartItemEntity cartItem =
        new CartItemEntity(
            UUID.randomUUID(),
            cart,
            productId,
            "Burger Antigo",
            2,
            new BigDecimal("10.00"),
            "Sem cebola");
    cartItem
        .getOptions()
        .add(
            new CartItemOptionEntity(
                UUID.randomUUID(),
                cartItem,
                optionId,
                optionItemId,
                "Adicionais",
                "Bacon",
                new BigDecimal("1.00")));
    cart.getItems().add(cartItem);

    CatalogOptionItem baconOption =
        new CatalogOptionItem(optionItemId, "Bacon Crocante", new BigDecimal("4.00"), true);
    CatalogOption extrasGroup =
        new CatalogOption(optionId, "Adicionais", false, 0, 3, List.of(baconOption));
    CatalogProduct realProduct =
        new CatalogProduct(
            productId,
            restaurantId,
            UUID.randomUUID(),
            "Burger Artesanal",
            new BigDecimal("32.50"),
            true,
            List.of(extrasGroup));
    CatalogDeliveryZone realZone =
        new CatalogDeliveryZone(zoneId, restaurantId, "Centro", new BigDecimal("8.50"), true);

    CatalogSnapshot snapshot =
        new CatalogSnapshot(
            restaurantId, Map.of(productId, realProduct), Map.of(zoneId, realZone));

    when(cartRepository.findById(cartId)).thenReturn(Optional.of(cart));
    when(orderRepository.findByRestaurantIdAndIdempotencyKey(restaurantId, "idem-001"))
        .thenReturn(Optional.empty());
    when(orderRepository.findMaxOrderNumberByRestaurantId(restaurantId))
        .thenReturn(Optional.empty());
    when(catalogClient.getPublicCatalog(restaurantId)).thenReturn(snapshot);

    CheckoutRequest request =
        new CheckoutRequest(
            DeliveryType.DELIVERY,
            zoneId,
            Map.of("street", "Rua das Flores", "number", "123"),
            PaymentMethod.PIX,
            "Tocar interfone");

    CheckoutResult result = checkoutService.checkout(cartId, "idem-001", request);

    // 2 * (32.50 + 4.00) = 73.00; total = 73.00 + 8.50 = 81.50
    assertThat(result.idempotentReplay()).isFalse();
    assertThat(result.response().orderNumber()).isEqualTo(1001);
    assertThat(result.response().status()).isEqualTo(OrderStatus.PLACED);
    assertThat(result.response().subtotal()).isEqualByComparingTo("73.00");
    assertThat(result.response().deliveryFee()).isEqualByComparingTo("8.50");
    assertThat(result.response().total()).isEqualByComparingTo("81.50");
    assertThat(result.response().paymentStatus()).isEqualTo(PaymentStatus.PENDING);
    assertThat(result.response().items()).hasSize(1);
    assertThat(result.response().items().get(0).unitPrice()).isEqualByComparingTo("36.50");
    assertThat(cart.getStatus()).isEqualTo(CartStatus.CHECKED_OUT);

    ArgumentCaptor<OrderStatusHistoryEntity> historyCaptor =
        ArgumentCaptor.forClass(OrderStatusHistoryEntity.class);
    verify(statusHistoryRepository).save(historyCaptor.capture());
    assertThat(historyCaptor.getValue().getPreviousStatus()).isNull();
    assertThat(historyCaptor.getValue().getNewStatus()).isEqualTo(OrderStatus.PLACED);

    ArgumentCaptor<OutboxEventEntity> outboxCaptor =
        ArgumentCaptor.forClass(OutboxEventEntity.class);
    verify(outboxEventRepository).save(outboxCaptor.capture());
    assertThat(outboxCaptor.getValue().getEventType()).isEqualTo(EventTypes.ORDER_CREATED_V1);
    assertThat(outboxCaptor.getValue().getStatus()).isEqualTo(OutboxStatus.PENDING);
    assertThat(outboxCaptor.getValue().getRestaurantId()).isEqualTo(restaurantId);
  }

  @Test
  void shouldReturnExistingOrderWithoutDuplicatingWhenIdempotencyKeyAlreadyUsed() {
    UUID restaurantId = UUID.randomUUID();
    UUID customerId = UUID.randomUUID();
    UUID cartId = UUID.randomUUID();
    UUID existingOrderId = UUID.randomUUID();

    CartEntity checkedOutCart =
        new CartEntity(cartId, restaurantId, customerId, null, CartStatus.CHECKED_OUT);
    OrderEntity existingOrder =
        new OrderEntity(
            existingOrderId,
            restaurantId,
            customerId,
            null,
            1005,
            OrderStatus.PLACED,
            DeliveryType.PICKUP,
            new BigDecimal("45.00"),
            new BigDecimal("0.00"),
            new BigDecimal("45.00"),
            PaymentMethod.PIX,
            PaymentStatus.PENDING,
            null,
            null,
            "idem-duplicate");
    OrderItemEntity existingItem =
        new OrderItemEntity(
            UUID.randomUUID(),
            existingOrder,
            UUID.randomUUID(),
            "Pizza Margherita",
            1,
            new BigDecimal("45.00"),
            new BigDecimal("45.00"),
            null);

    when(cartRepository.findById(cartId)).thenReturn(Optional.of(checkedOutCart));
    when(orderRepository.findByRestaurantIdAndIdempotencyKey(restaurantId, "idem-duplicate"))
        .thenReturn(Optional.of(existingOrder));
    when(orderItemRepository.findByOrderId(existingOrderId)).thenReturn(List.of(existingItem));

    CheckoutRequest request =
        new CheckoutRequest(DeliveryType.PICKUP, null, null, PaymentMethod.PIX, null);

    CheckoutResult result = checkoutService.checkout(cartId, "idem-duplicate", request);

    assertThat(result.idempotentReplay()).isTrue();
    assertThat(result.response().orderId()).isEqualTo(existingOrderId);
    assertThat(result.response().orderNumber()).isEqualTo(1005);
    assertThat(result.response().total()).isEqualByComparingTo("45.00");

    verify(catalogClient, never()).getPublicCatalog(any());
    verify(orderRepository, never()).save(any());
    verify(outboxEventRepository, never()).save(any());
  }

  @Test
  void shouldRejectCheckoutWhenProductBecomesUnavailableInCatalog() {
    UUID restaurantId = UUID.randomUUID();
    UUID cartId = UUID.randomUUID();
    UUID unavailableProductId = UUID.randomUUID();

    CartEntity cart =
        new CartEntity(cartId, restaurantId, UUID.randomUUID(), null, CartStatus.OPEN);
    cart.getItems()
        .add(
            new CartItemEntity(
                UUID.randomUUID(),
                cart,
                unavailableProductId,
                "Refrigerante Esgotado",
                1,
                new BigDecimal("7.00"),
                null));

    // Produto indisponivel nao aparece (ou vem available=false) no snapshot publico do catalogo.
    CatalogSnapshot emptyCatalog = new CatalogSnapshot(restaurantId, Map.of(), Map.of());

    when(cartRepository.findById(cartId)).thenReturn(Optional.of(cart));
    when(orderRepository.findByRestaurantIdAndIdempotencyKey(restaurantId, "idem-unavail"))
        .thenReturn(Optional.empty());
    when(catalogClient.getPublicCatalog(restaurantId)).thenReturn(emptyCatalog);

    CheckoutRequest request =
        new CheckoutRequest(DeliveryType.PICKUP, null, null, PaymentMethod.CASH, null);

    assertThatThrownBy(() -> checkoutService.checkout(cartId, "idem-unavail", request))
        .isInstanceOf(OrderException.class)
        .satisfies(
            ex -> {
              OrderException oe = (OrderException) ex;
              assertThat(oe.getStatus()).isEqualTo(HttpStatus.CONFLICT);
              assertThat(oe.getCode()).isEqualTo("PRODUCT_UNAVAILABLE");
            });

    verify(orderRepository, never()).save(any());
    verify(outboxEventRepository, never()).save(any());
    assertThat(cart.getStatus()).isEqualTo(CartStatus.OPEN);
  }

  @Test
  void shouldRejectMissingIdempotencyKey() {
    CheckoutRequest request =
        new CheckoutRequest(DeliveryType.PICKUP, null, null, PaymentMethod.PIX, null);

    assertThatThrownBy(() -> checkoutService.checkout(UUID.randomUUID(), "  ", request))
        .isInstanceOf(OrderException.class)
        .satisfies(
            ex -> {
              OrderException oe = (OrderException) ex;
              assertThat(oe.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
              assertThat(oe.getCode()).isEqualTo("MISSING_IDEMPOTENCY_KEY");
            });
  }
}
