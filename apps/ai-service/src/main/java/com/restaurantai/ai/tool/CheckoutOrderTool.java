package com.restaurantai.ai.tool;

import com.restaurantai.ai.client.CatalogClient;
import com.restaurantai.ai.client.CatalogClient.CatalogDeliveryZone;
import com.restaurantai.ai.client.CatalogClient.PublicCatalogPayload;
import com.restaurantai.ai.client.ConversationContextClient.CustomerAddressDto;
import com.restaurantai.ai.client.OrderClient;
import com.restaurantai.ai.client.OrderClient.CheckoutPayload;
import com.restaurantai.ai.client.OrderClient.CheckoutPayloadResponse;
import com.restaurantai.ai.domain.ConversationAiStateEntity;
import com.restaurantai.ai.guardrail.ExplicitConfirmationPolicy;
import com.restaurantai.ai.repository.ConversationAiStateRepository;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class CheckoutOrderTool implements AiTool {

  private static final Logger log = LoggerFactory.getLogger(CheckoutOrderTool.class);

  private final OrderClient orderClient;
  private final CatalogClient catalogClient;
  private final ConversationAiStateRepository stateRepository;

  public CheckoutOrderTool(
      OrderClient orderClient,
      CatalogClient catalogClient,
      ConversationAiStateRepository stateRepository) {
    this.orderClient = orderClient;
    this.catalogClient = catalogClient;
    this.stateRepository = stateRepository;
  }

  @Override
  public String name() {
    return "checkout_order";
  }

  @Override
  public String description() {
    return "Finaliza o carrinho ativo e cria o pedido real no order-service APENAS quando houver calculo previo ativo e confirmacao explicita do cliente na ultima mensagem.";
  }

  @Override
  public int sortOrder() {
    return 5;
  }

  @Override
  public Map<String, Object> parametersSchema() {
    Map<String, Object> props = new LinkedHashMap<>();
    props.put(
        "paymentMethod",
        Map.of(
            "type",
            "string",
            "enum",
            List.of("PIX", "CASH", "CREDIT_CARD", "DEBIT_CARD", "CARD_ON_DELIVERY", "CARD"),
            "description",
            "Metodo de pagamento escolhido pelo cliente."));
    props.put(
        "deliveryType",
        Map.of(
            "type",
            "string",
            "enum",
            List.of("PICKUP", "DELIVERY"),
            "description",
            "Modalidade do pedido: PICKUP ou DELIVERY."));
    props.put(
        "deliveryZoneId",
        Map.of("type", "string", "description", "UUID da zona de entrega quando DELIVERY."));
    props.put(
        "deliveryAddress",
        Map.of("type", "object", "description", "Objeto opcional de endereco quando DELIVERY."));
    props.put("notes", Map.of("type", "string", "description", "Observacoes opcionais do pedido."));

    Map<String, Object> schema = new LinkedHashMap<>();
    schema.put("type", "object");
    schema.put("properties", props);
    schema.put("required", List.of("paymentMethod", "deliveryType"));
    return schema;
  }

  @Override
  public ToolExecutionOutcome execute(
      Map<String, Object> arguments, ToolExecutionContext context) {
    // 1. Valida estado calculado ativo da conversa para este restaurante no backend
    Optional<ConversationAiStateEntity> maybeState =
        stateRepository.findByConversationIdAndRestaurantId(
            context.conversationId(), context.restaurantId());

    if (maybeState.isEmpty()
        || maybeState.get().getActiveCartId() == null
        || !maybeState.get().isAwaitingCheckoutConfirmation()) {
      log.warn(
          "Rejected checkout_order: missing active calculated cart or awaitingCheckoutConfirmation=false for conversationId={} restaurantId={}",
          context.conversationId(),
          context.restaurantId());
      return buildRejectedOutcome(
          "Nao existe um pedido calculado aguardando confirmacao nesta conversa. Calcule o pedido primeiro e solicite confirmacao explicita do cliente.");
    }

    // 2. Valida consentimento explicito real na ultima mensagem do cliente (nunca confiando no LLM)
    if (!ExplicitConfirmationPolicy.hasExplicitConsent(context.latestCustomerMessage())) {
      log.warn(
          "Rejected checkout_order: explicit customer consent not present in latest message for conversationId={} restaurantId={}",
          context.conversationId(),
          context.restaurantId());
      return buildRejectedOutcome(
          "Confirmacao explicita obrigatoria: o cliente deve confirmar claramente na mensagem (ex.: 'Confirmo o pedido') antes de finalizar.");
    }

    ConversationAiStateEntity state = maybeState.get();
    UUID activeCartId = state.getActiveCartId();
    String deliveryType =
        normalizeDeliveryType(arguments != null ? arguments.get("deliveryType") : null);
    String paymentMethod =
        normalizePaymentMethod(arguments != null ? arguments.get("paymentMethod") : null);
    String notes =
        arguments != null && arguments.get("notes") != null
            ? String.valueOf(arguments.get("notes"))
            : null;

    UUID deliveryZoneId = null;
    Map<String, Object> deliveryAddress = null;

    if ("DELIVERY".equals(deliveryType)) {
      deliveryZoneId =
          resolveDeliveryZoneId(
              context.restaurantId(),
              arguments != null ? arguments.get("deliveryZoneId") : null,
              context.addresses());
      deliveryAddress =
          resolveDeliveryAddress(
              arguments != null ? arguments.get("deliveryAddress") : null, context.addresses());

      if (deliveryZoneId == null || deliveryAddress == null || deliveryAddress.isEmpty()) {
        return ToolExecutionOutcome.error(
            Map.of(
                "error",
                true,
                "reason",
                "DELIVERY_DETAILS_REQUIRED",
                "message",
                "Para entrega em domicilio, informe o endereco completo e uma zona de entrega ativa, ou opte por retirada (PICKUP)."));
      }
    }

    String idempotencyKey = "ai-checkout-" + context.conversationId() + "-" + activeCartId;

    CheckoutPayload checkoutPayload =
        new CheckoutPayload(deliveryType, deliveryZoneId, deliveryAddress, paymentMethod, notes);
    CheckoutPayloadResponse createdOrder =
        orderClient.checkout(activeCartId, idempotencyKey, checkoutPayload);

    // Limpa o carrinho ativo e a flag de confirmacao pendente para evitar reuso acidental
    state.setActiveCartId(null);
    state.setAwaitingCheckoutConfirmation(false);
    state.setUpdatedAt(Instant.now());
    stateRepository.save(state);

    Map<String, Object> result = new LinkedHashMap<>();
    result.put("rejected", false);
    result.put("orderId", createdOrder.orderId().toString());
    result.put("orderNumber", createdOrder.orderNumber());
    result.put("status", createdOrder.status());
    result.put("deliveryType", createdOrder.deliveryType());
    result.put("paymentMethod", createdOrder.paymentMethod());
    result.put("subtotal", createdOrder.subtotal().setScale(2, RoundingMode.HALF_UP));
    result.put("deliveryFee", createdOrder.deliveryFee().setScale(2, RoundingMode.HALF_UP));
    result.put("total", createdOrder.total().setScale(2, RoundingMode.HALF_UP));
    return ToolExecutionOutcome.success(result);
  }

  private ToolExecutionOutcome buildRejectedOutcome(String message) {
    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("rejected", true);
    payload.put("reason", "EXPLICIT_CONFIRMATION_REQUIRED");
    payload.put("message", message);
    return ToolExecutionOutcome.rejected(payload);
  }

  private String normalizeDeliveryType(Object raw) {
    if (raw != null && "DELIVERY".equalsIgnoreCase(String.valueOf(raw).trim())) {
      return "DELIVERY";
    }
    return "PICKUP";
  }

  static String normalizePaymentMethod(Object raw) {
    if (raw == null) {
      return "PIX";
    }
    String upper = String.valueOf(raw).trim().toUpperCase(Locale.ROOT);
    return switch (upper) {
      case "PIX" -> "PIX";
      case "CASH", "DINHEIRO" -> "CASH";
      case "CARD", "CREDIT_CARD", "CARTAO" -> "CREDIT_CARD";
      case "DEBIT_CARD", "DEBITO" -> "DEBIT_CARD";
      case "CARD_ON_DELIVERY" -> "CARD_ON_DELIVERY";
      default -> "PIX";
    };
  }

  private UUID resolveDeliveryZoneId(
      UUID restaurantId, Object rawZoneId, List<CustomerAddressDto> addresses) {
    UUID explicit = parseUuidOrNull(rawZoneId);
    PublicCatalogPayload catalog = catalogClient.getPublicCatalog(restaurantId);
    if (catalog.deliveryZones() == null) {
      return null;
    }

    CatalogDeliveryZone firstActive = null;
    String customerDistrictNorm =
        addresses != null && !addresses.isEmpty() && addresses.get(0).district() != null
            ? ExplicitConfirmationPolicy.normalize(addresses.get(0).district())
            : "";

    for (CatalogDeliveryZone z : catalog.deliveryZones()) {
      if (!z.active()) {
        continue;
      }
      if (firstActive == null) {
        firstActive = z;
      }
      if (explicit != null && explicit.equals(z.id())) {
        return z.id();
      }
      if (explicit == null
          && !customerDistrictNorm.isBlank()
          && ExplicitConfirmationPolicy.normalize(z.name()).contains(customerDistrictNorm)) {
        return z.id();
      }
    }
    return firstActive != null ? firstActive.id() : null;
  }

  @SuppressWarnings("unchecked")
  private Map<String, Object> resolveDeliveryAddress(
      Object rawAddress, List<CustomerAddressDto> savedAddresses) {
    if (rawAddress instanceof Map<?, ?> map && !map.isEmpty()) {
      Map<String, Object> converted = new LinkedHashMap<>();
      map.forEach((k, v) -> converted.put(String.valueOf(k), v));
      return converted;
    }
    if (savedAddresses != null && !savedAddresses.isEmpty()) {
      CustomerAddressDto addr = savedAddresses.get(0);
      Map<String, Object> snapshot = new LinkedHashMap<>();
      snapshot.put("street", addr.street());
      snapshot.put("number", addr.number());
      if (addr.complement() != null) {
        snapshot.put("complement", addr.complement());
      }
      if (addr.district() != null) {
        snapshot.put("district", addr.district());
      }
      snapshot.put("city", addr.city());
      snapshot.put("state", addr.state());
      snapshot.put("postalCode", addr.postalCode());
      return snapshot;
    }
    return null;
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
