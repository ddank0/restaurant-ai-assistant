package com.restaurantai.ai.client;

import com.restaurantai.ai.config.AiClientsProperties;
import com.restaurantai.ai.exception.AiException;
import com.restaurantai.contracts.HttpHeadersConstants;
import com.restaurantai.observability.CorrelationIdFilter;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

@Component
public class OrderClient {

  private final RestClient restClient;
  private final AiClientsProperties properties;

  public OrderClient(AiClientsProperties properties) {
    this.properties = properties;
    SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
    factory.setConnectTimeout(Duration.ofMillis(3000));
    factory.setReadTimeout(Duration.ofMillis(5000));
    this.restClient = RestClient.builder().requestFactory(factory).build();
  }

  public CartPayload createCart(UUID restaurantId, UUID customerId, UUID conversationId) {
    String url = properties.orderServiceUrl() + "/api/v1/carts";
    try {
      CartPayload cart =
          restClient
              .post()
              .uri(url)
              .contentType(MediaType.APPLICATION_JSON)
              .header(HttpHeadersConstants.CORRELATION_ID, correlationId())
              .body(new CreateCartPayload(restaurantId, customerId, conversationId))
              .retrieve()
              .body(CartPayload.class);
      if (cart == null) {
        throw new AiException(
            HttpStatus.SERVICE_UNAVAILABLE, "ORDER_SERVICE_UNAVAILABLE", "Empty cart response");
      }
      return cart;
    } catch (AiException ex) {
      throw ex;
    } catch (Exception ex) {
      throw new AiException(
          HttpStatus.SERVICE_UNAVAILABLE,
          "ORDER_SERVICE_UNAVAILABLE",
          "Unable to create cart in Order Service: " + ex.getMessage());
    }
  }

  public Optional<CartPayload> getCart(UUID cartId) {
    String url = properties.orderServiceUrl() + "/api/v1/carts/" + cartId;
    try {
      CartPayload cart =
          restClient
              .get()
              .uri(url)
              .header(HttpHeadersConstants.CORRELATION_ID, correlationId())
              .retrieve()
              .body(CartPayload.class);
      return Optional.ofNullable(cart);
    } catch (HttpClientErrorException.NotFound ex) {
      return Optional.empty();
    } catch (Exception ex) {
      throw new AiException(
          HttpStatus.SERVICE_UNAVAILABLE,
          "ORDER_SERVICE_UNAVAILABLE",
          "Unable to fetch cart from Order Service");
    }
  }

  public CartPayload addItem(UUID cartId, AddCartItemPayload item) {
    String url = properties.orderServiceUrl() + "/api/v1/carts/" + cartId + "/items";
    try {
      CartPayload cart =
          restClient
              .post()
              .uri(url)
              .contentType(MediaType.APPLICATION_JSON)
              .header(HttpHeadersConstants.CORRELATION_ID, correlationId())
              .body(item)
              .retrieve()
              .body(CartPayload.class);
      if (cart == null) {
        throw new AiException(
            HttpStatus.SERVICE_UNAVAILABLE, "ORDER_SERVICE_UNAVAILABLE", "Empty cart response");
      }
      return cart;
    } catch (HttpClientErrorException ex) {
      throw new AiException(
          HttpStatus.valueOf(ex.getStatusCode().value()),
          "ORDER_CART_ITEM_ERROR",
          "Order Service rejected cart item: " + ex.getStatusText());
    } catch (AiException ex) {
      throw ex;
    } catch (Exception ex) {
      throw new AiException(
          HttpStatus.SERVICE_UNAVAILABLE,
          "ORDER_SERVICE_UNAVAILABLE",
          "Unable to add item to cart in Order Service");
    }
  }

  public void removeItem(UUID cartId, UUID itemId) {
    String url = properties.orderServiceUrl() + "/api/v1/carts/" + cartId + "/items/" + itemId;
    try {
      restClient
          .delete()
          .uri(url)
          .header(HttpHeadersConstants.CORRELATION_ID, correlationId())
          .retrieve()
          .toBodilessEntity();
    } catch (HttpClientErrorException.NotFound ignored) {
      // Item ja removido anteriormente.
    } catch (Exception ex) {
      throw new AiException(
          HttpStatus.SERVICE_UNAVAILABLE,
          "ORDER_SERVICE_UNAVAILABLE",
          "Unable to remove cart item in Order Service");
    }
  }

  public CheckoutPayloadResponse checkout(
      UUID cartId, String idempotencyKey, CheckoutPayload request) {
    String url = properties.orderServiceUrl() + "/api/v1/carts/" + cartId + "/checkout";
    try {
      CheckoutPayloadResponse response =
          restClient
              .post()
              .uri(url)
              .contentType(MediaType.APPLICATION_JSON)
              .header(HttpHeadersConstants.IDEMPOTENCY_KEY, idempotencyKey)
              .header(HttpHeadersConstants.CORRELATION_ID, correlationId())
              .body(request)
              .retrieve()
              .body(CheckoutPayloadResponse.class);
      if (response == null) {
        throw new AiException(
            HttpStatus.SERVICE_UNAVAILABLE,
            "ORDER_SERVICE_UNAVAILABLE",
            "Empty checkout response from Order Service");
      }
      return response;
    } catch (HttpClientErrorException ex) {
      throw new AiException(
          HttpStatus.valueOf(ex.getStatusCode().value()),
          "ORDER_CHECKOUT_REJECTED",
          "Order Service rejected checkout: " + ex.getResponseBodyAsString());
    } catch (AiException ex) {
      throw ex;
    } catch (Exception ex) {
      throw new AiException(
          HttpStatus.SERVICE_UNAVAILABLE,
          "ORDER_SERVICE_UNAVAILABLE",
          "Unable to execute checkout in Order Service");
    }
  }

  private String correlationId() {
    String id = MDC.get(CorrelationIdFilter.MDC_KEY);
    return id != null ? id : "";
  }

  public record CreateCartPayload(UUID restaurantId, UUID customerId, UUID conversationId) {}

  public record CartOptionSelectionPayload(UUID optionId, UUID optionItemId) {}

  public record AddCartItemPayload(
      UUID productId,
      Integer quantity,
      String notes,
      List<CartOptionSelectionPayload> options) {}

  public record CartItemOptionPayload(
      UUID id,
      UUID optionId,
      UUID optionItemId,
      String optionName,
      String itemName,
      BigDecimal priceDelta) {}

  public record CartItemPayload(
      UUID id,
      UUID productId,
      String productName,
      int quantity,
      BigDecimal unitPrice,
      BigDecimal subtotal,
      String notes,
      List<CartItemOptionPayload> options) {}

  public record CartPayload(
      UUID id,
      UUID restaurantId,
      UUID customerId,
      UUID conversationId,
      String status,
      List<CartItemPayload> items,
      BigDecimal subtotal,
      Instant createdAt,
      Instant updatedAt) {}

  public record CheckoutPayload(
      String deliveryType,
      UUID deliveryZoneId,
      Map<String, Object> deliveryAddress,
      String paymentMethod,
      String notes) {}

  public record OrderItemPayload(
      UUID id,
      UUID productId,
      String productName,
      int quantity,
      BigDecimal unitPrice,
      BigDecimal subtotal,
      String notes) {}

  public record CheckoutPayloadResponse(
      UUID orderId,
      UUID restaurantId,
      UUID customerId,
      UUID conversationId,
      int orderNumber,
      String status,
      String deliveryType,
      BigDecimal subtotal,
      BigDecimal deliveryFee,
      BigDecimal total,
      String paymentMethod,
      String paymentStatus,
      Map<String, Object> deliveryAddressSnapshot,
      String notes,
      String idempotencyKey,
      List<OrderItemPayload> items,
      Instant createdAt) {}
}
