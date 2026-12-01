package com.restaurantai.ai.tool;

import com.restaurantai.ai.client.CatalogClient;
import com.restaurantai.ai.client.CatalogClient.CatalogCategory;
import com.restaurantai.ai.client.CatalogClient.CatalogDeliveryZone;
import com.restaurantai.ai.client.CatalogClient.CatalogProduct;
import com.restaurantai.ai.client.CatalogClient.PublicCatalogPayload;
import com.restaurantai.ai.client.OrderClient;
import com.restaurantai.ai.client.OrderClient.AddCartItemPayload;
import com.restaurantai.ai.client.OrderClient.CartItemPayload;
import com.restaurantai.ai.client.OrderClient.CartOptionSelectionPayload;
import com.restaurantai.ai.client.OrderClient.CartPayload;
import com.restaurantai.ai.domain.ConversationAiStateEntity;
import com.restaurantai.ai.guardrail.ExplicitConfirmationPolicy;
import com.restaurantai.ai.repository.ConversationAiStateRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class CalculateOrderTool implements AiTool {

  private static final BigDecimal ZERO_AMOUNT = new BigDecimal("0.00");

  private final OrderClient orderClient;
  private final CatalogClient catalogClient;
  private final ConversationAiStateRepository stateRepository;

  public CalculateOrderTool(
      OrderClient orderClient,
      CatalogClient catalogClient,
      ConversationAiStateRepository stateRepository) {
    this.orderClient = orderClient;
    this.catalogClient = catalogClient;
    this.stateRepository = stateRepository;
  }

  @Override
  public String name() {
    return "calculate_order";
  }

  @Override
  public String description() {
    return "Monta ou atualiza o carrinho no order-service com validacao real de precos no catalogo, calcula subtotal, taxa de entrega e total, e habilita aguardo de confirmacao explicita.";
  }

  @Override
  public int sortOrder() {
    return 4;
  }

  @Override
  public Map<String, Object> parametersSchema() {
    Map<String, Object> optionItemProps = new LinkedHashMap<>();
    optionItemProps.put("optionId", Map.of("type", "string"));
    optionItemProps.put("optionItemId", Map.of("type", "string"));

    Map<String, Object> itemProps = new LinkedHashMap<>();
    itemProps.put("productId", Map.of("type", "string", "description", "UUID do produto."));
    itemProps.put(
        "quantity", Map.of("type", "integer", "minimum", 1, "description", "Quantidade (>= 1)."));
    itemProps.put("notes", Map.of("type", "string"));
    itemProps.put(
        "options",
        Map.of(
            "type",
            "array",
            "items",
            Map.of(
                "type",
                "object",
                "properties",
                optionItemProps,
                "required",
                List.of("optionItemId"))));

    Map<String, Object> props = new LinkedHashMap<>();
    props.put(
        "items",
        Map.of(
            "type",
            "array",
            "items",
            Map.of(
                "type",
                "object",
                "properties",
                itemProps,
                "required",
                List.of("productId", "quantity"))));
    props.put(
        "deliveryType",
        Map.of(
            "type",
            "string",
            "enum",
            List.of("PICKUP", "DELIVERY"),
            "description",
            "Modalidade: PICKUP ou DELIVERY."));
    props.put(
        "deliveryZoneId",
        Map.of("type", "string", "description", "UUID opcional da zona de entrega."));

    Map<String, Object> schema = new LinkedHashMap<>();
    schema.put("type", "object");
    schema.put("properties", props);
    schema.put("required", List.of("items"));
    return schema;
  }

  @Override
  @SuppressWarnings("unchecked")
  public ToolExecutionOutcome execute(
      Map<String, Object> arguments, ToolExecutionContext context) {
    if (arguments == null || !(arguments.get("items") instanceof List<?> rawItems) || rawItems.isEmpty()) {
      return ToolExecutionOutcome.error(
          Map.of(
              "error",
              true,
              "reason",
              "INVALID_ITEMS",
              "message",
              "A lista de itens do pedido e obrigatoria para calcular o total."));
    }

    PublicCatalogPayload catalog = catalogClient.getPublicCatalog(context.restaurantId());
    List<AddCartItemPayload> parsedItems = new ArrayList<>();

    for (Object rawObj : rawItems) {
      if (!(rawObj instanceof Map<?, ?> itemMap)) {
        continue;
      }
      UUID productId = parseUuidOrNull(itemMap.get("productId"));
      if (productId == null && itemMap.get("productName") != null) {
        productId = resolveProductIdByName(catalog, String.valueOf(itemMap.get("productName")));
      }
      if (productId == null) {
        return ToolExecutionOutcome.error(
            Map.of(
                "error",
                true,
                "reason",
                "PRODUCT_NOT_FOUND",
                "message",
                "Um dos produtos solicitados nao foi encontrado no cardapio."));
      }

      int quantity = parsePositiveQuantity(itemMap.get("quantity"));
      String notes = itemMap.get("notes") != null ? String.valueOf(itemMap.get("notes")) : null;

      List<CartOptionSelectionPayload> options = new ArrayList<>();
      if (itemMap.get("options") instanceof List<?> rawOpts) {
        for (Object optObj : rawOpts) {
          if (optObj instanceof Map<?, ?> optMap) {
            UUID optionId = parseUuidOrNull(optMap.get("optionId"));
            UUID optionItemId = parseUuidOrNull(optMap.get("optionItemId"));
            if (optionItemId != null) {
              options.add(new CartOptionSelectionPayload(optionId, optionItemId));
            }
          }
        }
      }

      // Nota: qualquer campo de preco enviado pelo modelo e completamente descartado; o order-service calcula pelo catalogo real.
      parsedItems.add(new AddCartItemPayload(productId, quantity, notes, options));
    }

    if (parsedItems.isEmpty()) {
      return ToolExecutionOutcome.error(
          Map.of(
              "error",
              true,
              "reason",
              "INVALID_ITEMS",
              "message",
              "Nenhum item valido informado para calculo."));
    }

    ConversationAiStateEntity existingState =
        stateRepository
            .findByConversationIdAndRestaurantId(context.conversationId(), context.restaurantId())
            .orElse(null);

    CartPayload activeCart = resolveOrCreateCleanOpenCart(existingState, context);

    CartPayload updatedCart = activeCart;
    for (AddCartItemPayload addPayload : parsedItems) {
      updatedCart = orderClient.addItem(activeCart.id(), addPayload);
    }

    String deliveryType = normalizeDeliveryType(arguments.get("deliveryType"));
    UUID requestedZoneId = parseUuidOrNull(arguments.get("deliveryZoneId"));
    CatalogDeliveryZone chosenZone = null;
    BigDecimal deliveryFee = ZERO_AMOUNT;

    if ("DELIVERY".equals(deliveryType)) {
      chosenZone = selectActiveZone(catalog, requestedZoneId);
      if (chosenZone != null && chosenZone.fee() != null) {
        deliveryFee = chosenZone.fee().setScale(2, RoundingMode.HALF_UP);
      }
    }

    BigDecimal subtotal =
        (updatedCart.subtotal() != null ? updatedCart.subtotal() : ZERO_AMOUNT)
            .setScale(2, RoundingMode.HALF_UP);
    BigDecimal total = subtotal.add(deliveryFee).setScale(2, RoundingMode.HALF_UP);

    ConversationAiStateEntity stateToSave =
        existingState != null
            ? existingState
            : new ConversationAiStateEntity(
                context.conversationId(), context.restaurantId(), updatedCart.id(), true, total);
    stateToSave.setActiveCartId(updatedCart.id());
    stateToSave.setAwaitingCheckoutConfirmation(true);
    stateToSave.setLastCalculatedTotal(total);
    stateToSave.setUpdatedAt(Instant.now());
    stateRepository.save(stateToSave);

    List<Map<String, Object>> responseItems = new ArrayList<>();
    if (updatedCart.items() != null) {
      for (CartItemPayload ci : updatedCart.items()) {
        Map<String, Object> line = new LinkedHashMap<>();
        line.put("productId", ci.productId().toString());
        line.put("productName", ci.productName());
        line.put("quantity", ci.quantity());
        line.put("unitPrice", ci.unitPrice().setScale(2, RoundingMode.HALF_UP));
        line.put("subtotal", ci.subtotal().setScale(2, RoundingMode.HALF_UP));
        responseItems.add(line);
      }
    }

    Map<String, Object> result = new LinkedHashMap<>();
    result.put("cartId", updatedCart.id().toString());
    result.put("deliveryType", deliveryType);
    if (chosenZone != null) {
      result.put("deliveryZoneId", chosenZone.id().toString());
      result.put("deliveryZoneName", chosenZone.name());
    }
    result.put("items", responseItems);
    result.put("subtotal", subtotal);
    result.put("deliveryFee", deliveryFee);
    result.put("total", total);
    result.put("awaitingConfirmation", true);
    result.put(
        "message",
        "Pedido calculado com sucesso. Solicite confirmacao explicita do cliente antes de chamar checkout_order.");
    return ToolExecutionOutcome.success(result);
  }

  private CartPayload resolveOrCreateCleanOpenCart(
      ConversationAiStateEntity existingState, ToolExecutionContext context) {
    if (existingState != null && existingState.getActiveCartId() != null) {
      Optional<CartPayload> maybeCart = orderClient.getCart(existingState.getActiveCartId());
      if (maybeCart.isPresent()) {
        CartPayload existing = maybeCart.get();
        if (context.restaurantId().equals(existing.restaurantId())
            && "OPEN".equalsIgnoreCase(existing.status())) {
          if (existing.items() != null) {
            for (CartItemPayload item : existing.items()) {
              orderClient.removeItem(existing.id(), item.id());
            }
          }
          return existing;
        }
      }
    }
    return orderClient.createCart(
        context.restaurantId(), context.customerId(), context.conversationId());
  }

  private CatalogDeliveryZone selectActiveZone(PublicCatalogPayload catalog, UUID requestedZoneId) {
    if (catalog.deliveryZones() == null) {
      return null;
    }
    CatalogDeliveryZone firstActive = null;
    for (CatalogDeliveryZone z : catalog.deliveryZones()) {
      if (!z.active()) {
        continue;
      }
      if (firstActive == null) {
        firstActive = z;
      }
      if (requestedZoneId != null && requestedZoneId.equals(z.id())) {
        return z;
      }
    }
    return firstActive;
  }

  private UUID resolveProductIdByName(PublicCatalogPayload catalog, String rawName) {
    String norm = ExplicitConfirmationPolicy.normalize(rawName);
    if (norm.isBlank() || catalog.categories() == null) {
      return null;
    }
    for (CatalogCategory cat : catalog.categories()) {
      if (cat.products() == null) {
        continue;
      }
      for (CatalogProduct p : cat.products()) {
        String pNorm = ExplicitConfirmationPolicy.normalize(p.name());
        if (pNorm.equals(norm) || pNorm.contains(norm)) {
          return p.id();
        }
      }
    }
    return null;
  }

  private String normalizeDeliveryType(Object raw) {
    if (raw != null && "DELIVERY".equalsIgnoreCase(String.valueOf(raw).trim())) {
      return "DELIVERY";
    }
    return "PICKUP";
  }

  private int parsePositiveQuantity(Object raw) {
    if (raw instanceof Number n) {
      return Math.max(1, n.intValue());
    }
    if (raw != null) {
      try {
        return Math.max(1, Integer.parseInt(String.valueOf(raw).trim()));
      } catch (NumberFormatException ignored) {
        return 1;
      }
    }
    return 1;
  }

  private UUID parseUuidOrNull(Object raw) {
    if (raw == null) {
      return null;
    }
    try {
      return UUID.fromString(String.valueOf(raw).trim());
    } catch (IllegalArgumentException ex) {
      return null;
    }
  }
}
