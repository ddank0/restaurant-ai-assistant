package com.restaurantai.order.web;

import com.restaurantai.contracts.HttpHeadersConstants;
import com.restaurantai.contracts.OrderStatus;
import com.restaurantai.order.dto.OrderDtos.CancelOrderRequest;
import com.restaurantai.order.dto.OrderDtos.OrderResponse;
import com.restaurantai.order.dto.OrderDtos.UpdateOrderStatusRequest;
import com.restaurantai.order.messaging.OutboxRelayScheduler;
import com.restaurantai.order.security.AuthenticatedCaller;
import com.restaurantai.order.security.OrderTenantGuard;
import com.restaurantai.order.service.OrderService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/orders")
public class OrderController {

  private static final Logger log = LoggerFactory.getLogger(OrderController.class);

  private final OrderService orderService;
  private final OrderTenantGuard tenantGuard;
  private final OutboxRelayScheduler outboxRelayScheduler;

  public OrderController(
      OrderService orderService,
      OrderTenantGuard tenantGuard,
      OutboxRelayScheduler outboxRelayScheduler) {
    this.orderService = orderService;
    this.tenantGuard = tenantGuard;
    this.outboxRelayScheduler = outboxRelayScheduler;
  }

  @GetMapping
  public List<OrderResponse> list(
      @RequestHeader(name = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller,
      @RequestParam(required = false) OrderStatus status,
      @RequestParam(required = false) UUID customerId) {
    UUID restaurantId = tenantGuard.requireMember(tenantId, caller);
    return orderService.listOrders(restaurantId, status, customerId);
  }

  @GetMapping("/{id}")
  public OrderResponse getById(
      @RequestHeader(name = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller,
      @PathVariable UUID id) {
    UUID restaurantId = tenantGuard.requireMember(tenantId, caller);
    return orderService.getById(restaurantId, id);
  }

  @PatchMapping("/{id}/status")
  public OrderResponse updateStatus(
      @RequestHeader(name = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller,
      @PathVariable UUID id,
      @Valid @RequestBody UpdateOrderStatusRequest request) {
    UUID restaurantId = tenantGuard.requireMember(tenantId, caller);
    OrderResponse response =
        orderService.updateStatus(
            restaurantId, id, request.status(), caller.userId().toString());
    flushOutboxBestEffort();
    return response;
  }

  @RequestMapping(
      path = "/{id}/cancel",
      method = {RequestMethod.POST, RequestMethod.PATCH})
  public OrderResponse cancel(
      @RequestHeader(name = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller,
      @PathVariable UUID id,
      @RequestBody(required = false) CancelOrderRequest request) {
    UUID restaurantId = tenantGuard.requireMember(tenantId, caller);
    OrderResponse response =
        orderService.cancelOrder(restaurantId, id, caller.userId().toString());
    flushOutboxBestEffort();
    return response;
  }

  private void flushOutboxBestEffort() {
    try {
      outboxRelayScheduler.relayPendingEvents();
    } catch (Exception ex) {
      log.warn("Immediate outbox flush skipped; scheduler will retry: {}", ex.getMessage());
    }
  }
}
