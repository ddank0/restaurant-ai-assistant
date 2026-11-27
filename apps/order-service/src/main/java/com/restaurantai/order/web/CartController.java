package com.restaurantai.order.web;

import com.restaurantai.contracts.HttpHeadersConstants;
import com.restaurantai.order.dto.OrderDtos.AddCartItemRequest;
import com.restaurantai.order.dto.OrderDtos.CartResponse;
import com.restaurantai.order.dto.OrderDtos.CheckoutRequest;
import com.restaurantai.order.dto.OrderDtos.CheckoutResponse;
import com.restaurantai.order.dto.OrderDtos.CreateCartRequest;
import com.restaurantai.order.dto.OrderDtos.UpdateCartItemRequest;
import com.restaurantai.order.messaging.OutboxRelayScheduler;
import com.restaurantai.order.service.CartService;
import com.restaurantai.order.service.OrderCheckoutService;
import com.restaurantai.order.service.OrderCheckoutService.CheckoutResult;
import jakarta.validation.Valid;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/carts")
public class CartController {

  private static final Logger log = LoggerFactory.getLogger(CartController.class);

  private final CartService cartService;
  private final OrderCheckoutService checkoutService;
  private final OutboxRelayScheduler outboxRelayScheduler;

  public CartController(
      CartService cartService,
      OrderCheckoutService checkoutService,
      OutboxRelayScheduler outboxRelayScheduler) {
    this.cartService = cartService;
    this.checkoutService = checkoutService;
    this.outboxRelayScheduler = outboxRelayScheduler;
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public CartResponse create(@Valid @RequestBody CreateCartRequest request) {
    return cartService.createCart(request);
  }

  @GetMapping("/{id}")
  public CartResponse getById(@PathVariable UUID id) {
    return cartService.getCart(id);
  }

  @PostMapping("/{id}/items")
  @ResponseStatus(HttpStatus.CREATED)
  public CartResponse addItem(
      @PathVariable UUID id, @Valid @RequestBody AddCartItemRequest request) {
    return cartService.addItem(id, request);
  }

  @PatchMapping("/{id}/items/{itemId}")
  public CartResponse updateItem(
      @PathVariable UUID id,
      @PathVariable UUID itemId,
      @Valid @RequestBody UpdateCartItemRequest request) {
    return cartService.updateItem(id, itemId, request);
  }

  @DeleteMapping("/{id}/items/{itemId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void removeItem(@PathVariable UUID id, @PathVariable UUID itemId) {
    cartService.removeItem(id, itemId);
  }

  @PostMapping("/{id}/checkout")
  public ResponseEntity<CheckoutResponse> checkout(
      @PathVariable UUID id,
      @RequestHeader(name = HttpHeadersConstants.IDEMPOTENCY_KEY, required = false)
          String idempotencyKey,
      @Valid @RequestBody CheckoutRequest request) {
    CheckoutResult result = checkoutService.checkout(id, idempotencyKey, request);
    if (!result.idempotentReplay()) {
      flushOutboxBestEffort();
      return ResponseEntity.status(HttpStatus.CREATED).body(result.response());
    }
    return ResponseEntity.ok(result.response());
  }

  private void flushOutboxBestEffort() {
    try {
      outboxRelayScheduler.relayPendingEvents();
    } catch (Exception ex) {
      log.warn("Immediate outbox flush skipped; scheduler will retry: {}", ex.getMessage());
    }
  }
}
