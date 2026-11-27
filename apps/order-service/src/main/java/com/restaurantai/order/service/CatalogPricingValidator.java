package com.restaurantai.order.service;

import com.restaurantai.order.client.CatalogClient.CatalogOption;
import com.restaurantai.order.client.CatalogClient.CatalogOptionItem;
import com.restaurantai.order.client.CatalogClient.CatalogProduct;
import com.restaurantai.order.client.CatalogClient.CatalogSnapshot;
import com.restaurantai.order.dto.OrderDtos.CartItemOptionRequest;
import com.restaurantai.order.exception.OrderException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class CatalogPricingValidator {

  public ValidatedProductSelection validateSelection(
      CatalogSnapshot catalog, UUID productId, List<CartItemOptionRequest> requestedOptions) {
    CatalogProduct product = catalog.productsById().get(productId);
    if (product == null || !product.available()) {
      throw new OrderException(
          HttpStatus.CONFLICT,
          "PRODUCT_UNAVAILABLE",
          "Product is not available in restaurant catalog: " + productId);
    }

    List<CatalogOption> productOptions =
        product.options() != null ? product.options() : List.of();
    Map<UUID, CatalogOption> optionsById = new LinkedHashMap<>();
    Map<UUID, OptionItemLookup> itemsById = new LinkedHashMap<>();

    for (CatalogOption option : productOptions) {
      optionsById.put(option.id(), option);
      if (option.items() != null) {
        for (CatalogOptionItem item : option.items()) {
          itemsById.put(item.id(), new OptionItemLookup(option, item));
        }
      }
    }

    List<CartItemOptionRequest> selections =
        requestedOptions != null ? requestedOptions : List.of();
    Set<UUID> seenOptionItems = new HashSet<>();
    Map<UUID, Integer> countByOptionId = new HashMap<>();
    List<ValidatedOptionSelection> validatedOptions = new ArrayList<>();

    BigDecimal unitPrice = product.price().setScale(2, RoundingMode.HALF_UP);

    for (CartItemOptionRequest req : selections) {
      if (!seenOptionItems.add(req.optionItemId())) {
        throw new OrderException(
            HttpStatus.BAD_REQUEST,
            "DUPLICATE_OPTION_ITEM",
            "Duplicate option item selected: " + req.optionItemId());
      }

      OptionItemLookup lookup = itemsById.get(req.optionItemId());
      if (lookup == null || !lookup.item().available()) {
        throw new OrderException(
            HttpStatus.CONFLICT,
            "OPTION_UNAVAILABLE",
            "Selected product option item is not available: " + req.optionItemId());
      }

      if (req.optionId() != null && !req.optionId().equals(lookup.option().id())) {
        throw new OrderException(
            HttpStatus.BAD_REQUEST,
            "INVALID_PRODUCT_OPTION",
            "Option item does not belong to specified option group");
      }

      UUID optionId = lookup.option().id();
      countByOptionId.merge(optionId, 1, Integer::sum);

      BigDecimal delta = lookup.item().priceDelta().setScale(2, RoundingMode.HALF_UP);
      unitPrice = unitPrice.add(delta).setScale(2, RoundingMode.HALF_UP);

      validatedOptions.add(
          new ValidatedOptionSelection(
              optionId,
              lookup.item().id(),
              lookup.option().name(),
              lookup.item().name(),
              delta));
    }

    for (CatalogOption option : productOptions) {
      int selectedCount = countByOptionId.getOrDefault(option.id(), 0);
      int minRequired =
          option.required() ? Math.max(1, option.minSelections()) : option.minSelections();

      if (selectedCount < minRequired) {
        throw new OrderException(
            HttpStatus.BAD_REQUEST,
            "MISSING_REQUIRED_OPTION",
            String.format(
                "Option '%s' requires at least %d selection(s)", option.name(), minRequired));
      }

      if (selectedCount > option.maxSelections()) {
        throw new OrderException(
            HttpStatus.BAD_REQUEST,
            "MAX_OPTIONS_EXCEEDED",
            String.format(
                "Option '%s' allows at most %d selection(s)",
                option.name(), option.maxSelections()));
      }
    }

    return new ValidatedProductSelection(
        product.id(), product.name(), unitPrice, validatedOptions);
  }

  private record OptionItemLookup(CatalogOption option, CatalogOptionItem item) {}

  public record ValidatedOptionSelection(
      UUID optionId,
      UUID optionItemId,
      String optionName,
      String itemName,
      BigDecimal priceDelta) {}

  public record ValidatedProductSelection(
      UUID productId,
      String productName,
      BigDecimal unitPrice,
      List<ValidatedOptionSelection> options) {}
}
