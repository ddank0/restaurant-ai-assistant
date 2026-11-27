package com.restaurantai.order.service;

import com.restaurantai.order.client.CatalogClient;
import com.restaurantai.order.client.CatalogClient.CatalogSnapshot;
import com.restaurantai.order.domain.CartEntity;
import com.restaurantai.order.domain.CartItemEntity;
import com.restaurantai.order.domain.CartItemOptionEntity;
import com.restaurantai.order.domain.CartStatus;
import com.restaurantai.order.dto.OrderDtos.AddCartItemRequest;
import com.restaurantai.order.dto.OrderDtos.CartItemOptionRequest;
import com.restaurantai.order.dto.OrderDtos.CartItemOptionResponse;
import com.restaurantai.order.dto.OrderDtos.CartItemResponse;
import com.restaurantai.order.dto.OrderDtos.CartResponse;
import com.restaurantai.order.dto.OrderDtos.CreateCartRequest;
import com.restaurantai.order.dto.OrderDtos.UpdateCartItemRequest;
import com.restaurantai.order.exception.OrderException;
import com.restaurantai.order.repository.CartItemRepository;
import com.restaurantai.order.repository.CartRepository;
import com.restaurantai.order.service.CatalogPricingValidator.ValidatedOptionSelection;
import com.restaurantai.order.service.CatalogPricingValidator.ValidatedProductSelection;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CartService {

  private final CartRepository cartRepository;
  private final CartItemRepository cartItemRepository;
  private final CatalogClient catalogClient;
  private final CatalogPricingValidator pricingValidator;

  public CartService(
      CartRepository cartRepository,
      CartItemRepository cartItemRepository,
      CatalogClient catalogClient,
      CatalogPricingValidator pricingValidator) {
    this.cartRepository = cartRepository;
    this.cartItemRepository = cartItemRepository;
    this.catalogClient = catalogClient;
    this.pricingValidator = pricingValidator;
  }

  @Transactional
  public CartResponse createCart(CreateCartRequest request) {
    MDC.put("tenantId", request.restaurantId().toString());
    UUID customerId =
        request.customerId() != null ? request.customerId() : UUID.randomUUID();

    CartEntity cart =
        new CartEntity(
            UUID.randomUUID(),
            request.restaurantId(),
            customerId,
            request.conversationId(),
            CartStatus.OPEN);

    CartEntity saved = cartRepository.save(cart);
    return toResponse(saved);
  }

  @Transactional(readOnly = true)
  public CartResponse getCart(UUID cartId) {
    CartEntity cart = findCartOrThrow(cartId);
    MDC.put("tenantId", cart.getRestaurantId().toString());
    return toResponse(cart);
  }

  @Transactional
  public CartResponse addItem(UUID cartId, AddCartItemRequest request) {
    CartEntity cart = findOpenCartOrThrow(cartId);
    MDC.put("tenantId", cart.getRestaurantId().toString());

    CatalogSnapshot catalog = catalogClient.getPublicCatalog(cart.getRestaurantId());
    ValidatedProductSelection validated =
        pricingValidator.validateSelection(catalog, request.productId(), request.options());

    CartItemEntity item =
        new CartItemEntity(
            UUID.randomUUID(),
            cart,
            validated.productId(),
            validated.productName(),
            request.quantity(),
            validated.unitPrice(),
            request.notes());

    for (ValidatedOptionSelection opt : validated.options()) {
      item.getOptions()
          .add(
              new CartItemOptionEntity(
                  UUID.randomUUID(),
                  item,
                  opt.optionId(),
                  opt.optionItemId(),
                  opt.optionName(),
                  opt.itemName(),
                  opt.priceDelta()));
    }

    cart.getItems().add(item);
    CartEntity saved = cartRepository.save(cart);
    return toResponse(saved);
  }

  @Transactional
  public CartResponse updateItem(UUID cartId, UUID itemId, UpdateCartItemRequest request) {
    CartEntity cart = findOpenCartOrThrow(cartId);
    MDC.put("tenantId", cart.getRestaurantId().toString());

    CartItemEntity item =
        cart.getItems().stream()
            .filter(ci -> ci.getId().equals(itemId))
            .findFirst()
            .orElseThrow(
                () ->
                    new OrderException(
                        HttpStatus.NOT_FOUND,
                        "CART_ITEM_NOT_FOUND",
                        "Cart item not found in this cart"));

    List<CartItemOptionRequest> targetOptions =
        request.options() != null
            ? request.options()
            : item.getOptions().stream()
                .map(opt -> new CartItemOptionRequest(opt.getOptionId(), opt.getOptionItemId()))
                .toList();

    CatalogSnapshot catalog = catalogClient.getPublicCatalog(cart.getRestaurantId());
    ValidatedProductSelection validated =
        pricingValidator.validateSelection(catalog, item.getProductId(), targetOptions);

    if (request.quantity() != null) {
      item.setQuantity(request.quantity());
    }
    if (request.notes() != null) {
      item.setNotes(request.notes());
    }
    item.setProductName(validated.productName());
    item.setUnitPrice(validated.unitPrice());

    item.getOptions().clear();
    for (ValidatedOptionSelection opt : validated.options()) {
      item.getOptions()
          .add(
              new CartItemOptionEntity(
                  UUID.randomUUID(),
                  item,
                  opt.optionId(),
                  opt.optionItemId(),
                  opt.optionName(),
                  opt.itemName(),
                  opt.priceDelta()));
    }

    CartEntity saved = cartRepository.save(cart);
    return toResponse(saved);
  }

  @Transactional
  public void removeItem(UUID cartId, UUID itemId) {
    CartEntity cart = findOpenCartOrThrow(cartId);
    MDC.put("tenantId", cart.getRestaurantId().toString());

    boolean removed = cart.getItems().removeIf(ci -> ci.getId().equals(itemId));
    if (!removed) {
      throw new OrderException(
          HttpStatus.NOT_FOUND, "CART_ITEM_NOT_FOUND", "Cart item not found in this cart");
    }

    cartItemRepository.deleteById(itemId);
    cartRepository.save(cart);
  }

  private CartEntity findCartOrThrow(UUID cartId) {
    return cartRepository
        .findById(cartId)
        .orElseThrow(
            () -> new OrderException(HttpStatus.NOT_FOUND, "CART_NOT_FOUND", "Cart not found"));
  }

  private CartEntity findOpenCartOrThrow(UUID cartId) {
    CartEntity cart = findCartOrThrow(cartId);
    if (cart.getStatus() != CartStatus.OPEN) {
      throw new OrderException(
          HttpStatus.CONFLICT, "CART_NOT_OPEN", "Cart is already checked out or closed");
    }
    return cart;
  }

  private CartResponse toResponse(CartEntity cart) {
    BigDecimal subtotal = new BigDecimal("0.00");
    List<CartItemResponse> items = new java.util.ArrayList<>();

    for (CartItemEntity item : cart.getItems()) {
      BigDecimal itemSubtotal =
          item.getUnitPrice()
              .multiply(BigDecimal.valueOf(item.getQuantity()))
              .setScale(2, RoundingMode.HALF_UP);
      subtotal = subtotal.add(itemSubtotal).setScale(2, RoundingMode.HALF_UP);

      List<CartItemOptionResponse> optionResponses =
          item.getOptions().stream()
              .map(
                  opt ->
                      new CartItemOptionResponse(
                          opt.getId(),
                          opt.getOptionId(),
                          opt.getOptionItemId(),
                          opt.getOptionName(),
                          opt.getItemName(),
                          opt.getPriceDelta()))
              .toList();

      items.add(
          new CartItemResponse(
              item.getId(),
              item.getProductId(),
              item.getProductName(),
              item.getQuantity(),
              item.getUnitPrice(),
              itemSubtotal,
              item.getNotes(),
              optionResponses));
    }

    return new CartResponse(
        cart.getId(),
        cart.getRestaurantId(),
        cart.getCustomerId(),
        cart.getConversationId(),
        cart.getStatus(),
        items,
        subtotal,
        cart.getCreatedAt(),
        cart.getUpdatedAt());
  }
}
