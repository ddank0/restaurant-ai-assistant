package com.restaurantai.ai.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.restaurantai.ai.guardrail.ExplicitConfirmationPolicy;
import com.restaurantai.ai.provider.AiProviderModels.AiChatMessage;
import com.restaurantai.ai.provider.AiProviderModels.AiMessageRole;
import com.restaurantai.ai.provider.AiProviderModels.AiProviderRequest;
import com.restaurantai.ai.provider.AiProviderModels.AiProviderResponse;
import com.restaurantai.ai.provider.AiProviderModels.AiToolCall;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class DeterministicMockAiProvider implements AIProvider {

  private static final Pattern UUID_PATTERN =
      Pattern.compile(
          "\\b([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})\\b");
  private static final Pattern NUMBER_PATTERN = Pattern.compile("\\b(\\d{1,2})\\b");

  private final ObjectMapper objectMapper;

  public DeterministicMockAiProvider(ObjectMapper objectMapper) {
    this.objectMapper = objectMapper;
  }

  @Override
  public String providerName() {
    return "mock";
  }

  @Override
  public AiProviderResponse generate(AiProviderRequest request) {
    List<AiChatMessage> messages = request.messages() != null ? request.messages() : List.of();
    int lastUserIdx = findLastUserMessageIndex(messages);
    String rawUserMessage = lastUserIdx >= 0 ? safeText(messages.get(lastUserIdx).content()) : "";
    String normalizedUser = ExplicitConfirmationPolicy.normalize(rawUserMessage);

    List<AiChatMessage> turnToolMessages = new ArrayList<>();
    for (int i = Math.max(0, lastUserIdx + 1); i < messages.size(); i++) {
      if (messages.get(i).role() == AiMessageRole.TOOL) {
        turnToolMessages.add(messages.get(i));
      }
    }

    boolean awaitingCheckout =
        request.systemPrompt() != null
            && request.systemPrompt().contains("awaitingCheckoutConfirmation=true");

    int estimatedInputTokens = estimateInputTokens(request);

    if (turnToolMessages.isEmpty()) {
      return handleInitialPass(
          rawUserMessage, normalizedUser, messages, awaitingCheckout, estimatedInputTokens);
    }

    return handlePostToolPass(
        rawUserMessage, normalizedUser, messages, turnToolMessages, estimatedInputTokens);
  }

  private AiProviderResponse handleInitialPass(
      String rawUserMessage,
      String normalizedUser,
      List<AiChatMessage> allMessages,
      boolean awaitingCheckout,
      int inputTokens) {
    // 1. Intencao de confirmar/fechar pedido quando aguardando confirmacao ou comando explicito de confirmacao
    if ((awaitingCheckout && ExplicitConfirmationPolicy.hasExplicitConsent(rawUserMessage))
        || isCheckoutIntent(normalizedUser)) {
      Map<String, Object> args = new LinkedHashMap<>();
      args.put("paymentMethod", extractPaymentMethod(normalizedUser));
      args.put("deliveryType", extractDeliveryType(normalizedUser, allMessages));
      AiToolCall call = new AiToolCall("call_checkout_1", "checkout_order", args);
      return new AiProviderResponse(null, List.of(call), inputTokens, 18, "tool_calls");
    }

    // 2. Intencao de montar/adicionar/calcular pedido -> primeiro consulta search_menu para obter IDs e catalogo real
    if (isOrderCalculationIntent(normalizedUser)) {
      AiToolCall call = new AiToolCall("call_search_1", "search_menu", Map.of("query", ""));
      return new AiProviderResponse(null, List.of(call), inputTokens, 14, "tool_calls");
    }

    // 3. Intencao de detalhes de produto especifico (por UUID ou pedido de detalhes/ingredientes/adicionais)
    Matcher uuidMatcher = UUID_PATTERN.matcher(rawUserMessage);
    if (uuidMatcher.find() || isProductDetailsIntent(normalizedUser)) {
      Map<String, Object> args = new LinkedHashMap<>();
      Matcher m = UUID_PATTERN.matcher(rawUserMessage);
      if (m.find()) {
        args.put("productId", m.group(1));
      } else {
        args.put("productName", extractSearchQuery(normalizedUser));
      }
      AiToolCall call = new AiToolCall("call_details_1", "product_details", args);
      return new AiProviderResponse(null, List.of(call), inputTokens, 15, "tool_calls");
    }

    // 4. Intencao sobre horario, funcionamento, entrega, taxa ou disponibilidade
    if (isAvailabilityIntent(normalizedUser)) {
      Map<String, Object> args = new LinkedHashMap<>();
      String productQuery = extractSearchQuery(normalizedUser);
      if (!productQuery.isEmpty()) {
        args.put("productName", productQuery);
      }
      AiToolCall call = new AiToolCall("call_avail_1", "check_availability", args);
      return new AiProviderResponse(null, List.of(call), inputTokens, 14, "tool_calls");
    }

    // 5. Consulta ao cardapio/menu/sabores/opcoes/precos
    String query = extractSearchQuery(normalizedUser);
    AiToolCall call = new AiToolCall("call_menu_1", "search_menu", Map.of("query", query));
    return new AiProviderResponse(null, List.of(call), inputTokens, 14, "tool_calls");
  }

  private AiProviderResponse handlePostToolPass(
      String rawUserMessage,
      String normalizedUser,
      List<AiChatMessage> allMessages,
      List<AiChatMessage> turnToolMessages,
      int inputTokens) {
    AiChatMessage lastTool = turnToolMessages.get(turnToolMessages.size() - 1);
    boolean alreadyCalculated =
        turnToolMessages.stream().anyMatch(m -> "calculate_order".equals(m.toolName()));

    // Passo intermediario do fluxo multi-step: search_menu -> calculate_order
    if ("search_menu".equals(lastTool.toolName())
        && isOrderCalculationIntent(normalizedUser)
        && !alreadyCalculated) {
      JsonNode menuNode = readJson(lastTool.content());
      List<Map<String, Object>> matchedItems =
          matchRequestedItemsFromCatalog(normalizedUser, menuNode.path("products"));

      if (!matchedItems.isEmpty()) {
        String deliveryType = extractDeliveryType(normalizedUser, allMessages);
        Map<String, Object> calcArgs = new LinkedHashMap<>();
        calcArgs.put("items", matchedItems);
        calcArgs.put("deliveryType", deliveryType);
        AiToolCall calcCall = new AiToolCall("call_calc_2", "calculate_order", calcArgs);
        return new AiProviderResponse(null, List.of(calcCall), inputTokens, 22, "tool_calls");
      }

      String notFoundReply = buildMenuNotMatchedReply(menuNode.path("products"));
      return new AiProviderResponse(
          notFoundReply, List.of(), inputTokens, estimateTokens(notFoundReply), "stop");
    }

    String reply =
        switch (safeText(lastTool.toolName())) {
          case "search_menu" -> formatSearchMenuReply(readJson(lastTool.content()));
          case "product_details" -> formatProductDetailsReply(readJson(lastTool.content()));
          case "check_availability" -> formatAvailabilityReply(readJson(lastTool.content()));
          case "calculate_order" -> formatCalculateOrderReply(readJson(lastTool.content()));
          case "checkout_order" -> formatCheckoutOrderReply(readJson(lastTool.content()));
          default -> "Posso ajudar consultando nosso cardapio, horarios ou calculando o seu pedido.";
        };

    return new AiProviderResponse(reply, List.of(), inputTokens, estimateTokens(reply), "stop");
  }

  private List<Map<String, Object>> matchRequestedItemsFromCatalog(
      String normalizedUser, JsonNode productsNode) {
    List<Map<String, Object>> items = new ArrayList<>();
    if (!productsNode.isArray()) {
      return items;
    }

    for (JsonNode product : productsNode) {
      boolean available = product.path("available").asBoolean(false);
      if (!available) {
        continue;
      }
      String id = product.path("id").asText("");
      String name = product.path("name").asText("");
      String normName = ExplicitConfirmationPolicy.normalize(name);
      if (id.isBlank() || normName.isBlank()) {
        continue;
      }

      boolean matched = normalizedUser.contains(normName);
      if (!matched) {
        String[] tokens = normName.split(" ");
        for (String token : tokens) {
          if (token.length() >= 5
              && !token.equals("pizza")
              && !token.equals("combo")
              && !token.equals("porcao")
              && normalizedUser.contains(token)) {
            matched = true;
            break;
          }
        }
      }

      if (matched) {
        int quantity = extractQuantityForProduct(normalizedUser, normName);
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("productId", id);
        item.put("quantity", quantity);

        List<Map<String, Object>> selectedOptions =
            matchOptionSelections(normalizedUser, product.path("options"));
        if (!selectedOptions.isEmpty()) {
          item.put("options", selectedOptions);
        }
        items.add(item);
      }
    }

    return items;
  }

  private List<Map<String, Object>> matchOptionSelections(
      String normalizedUser, JsonNode optionsNode) {
    List<Map<String, Object>> selections = new ArrayList<>();
    if (!optionsNode.isArray()) {
      return selections;
    }

    for (JsonNode opt : optionsNode) {
      String optionId = opt.path("id").asText("");
      boolean required = opt.path("required").asBoolean(false);
      JsonNode itemsNode = opt.path("items");
      if (!itemsNode.isArray() || itemsNode.isEmpty()) {
        continue;
      }

      String matchedItemId = null;
      String firstAvailableId = null;
      for (JsonNode optItem : itemsNode) {
        if (!optItem.path("available").asBoolean(false)) {
          continue;
        }
        String itemId = optItem.path("id").asText("");
        if (firstAvailableId == null && !itemId.isBlank()) {
          firstAvailableId = itemId;
        }
        String itemNameNorm = ExplicitConfirmationPolicy.normalize(optItem.path("name").asText(""));
        if (!itemNameNorm.isBlank() && normalizedUser.contains(itemNameNorm)) {
          matchedItemId = itemId;
          break;
        }
      }

      String chosenId = matchedItemId != null ? matchedItemId : (required ? firstAvailableId : null);
      if (chosenId != null && !chosenId.isBlank()) {
        Map<String, Object> sel = new LinkedHashMap<>();
        if (!optionId.isBlank()) {
          sel.put("optionId", optionId);
        }
        sel.put("optionItemId", chosenId);
        selections.add(sel);
      }
    }
    return selections;
  }

  private int extractQuantityForProduct(String normalizedUser, String normProductName) {
    Pattern beforeProduct =
        Pattern.compile("(\\d{1,2})\\s*(?:x\\s*)?" + Pattern.quote(normProductName));
    Matcher m = beforeProduct.matcher(normalizedUser);
    if (m.find()) {
      return Math.max(1, Integer.parseInt(m.group(1)));
    }
    Matcher anyNum = NUMBER_PATTERN.matcher(normalizedUser);
    if (anyNum.find()) {
      int val = Integer.parseInt(anyNum.group(1));
      if (val >= 1 && val <= 20) {
        return val;
      }
    }
    if (normalizedUser.contains("duas") || normalizedUser.contains("dois")) {
      return 2;
    }
    if (normalizedUser.contains("tres")) {
      return 3;
    }
    return 1;
  }

  private String formatSearchMenuReply(JsonNode root) {
    JsonNode products = root.path("products");
    if (!products.isArray() || products.isEmpty()) {
      return "No momento nao encontrei itens correspondentes no cardapio deste restaurante.";
    }

    StringBuilder sb = new StringBuilder("Aqui estao as opcoes disponiveis no nosso cardapio:\n");
    int count = 0;
    for (JsonNode p : products) {
      boolean available = p.path("available").asBoolean(true);
      if (!available) {
        continue;
      }
      count++;
      String name = p.path("name").asText("Item");
      String price = formatMoneyNode(p.path("price"));
      String desc = p.path("description").asText("");
      sb.append("- ").append(name).append(" - R$ ").append(price);
      if (!desc.isBlank()) {
        sb.append(" (").append(desc).append(")");
      }
      sb.append("\n");
    }

    if (count == 0) {
      return "No momento os itens consultados estao indisponiveis no cardapio.";
    }
    sb.append("Deseja que eu calcule um pedido com algum desses itens?");
    return sb.toString().trim();
  }

  private String formatProductDetailsReply(JsonNode root) {
    if (!root.path("found").asBoolean(false)) {
      return root.path("message").asText("Produto nao encontrado no cardapio deste restaurante.");
    }
    JsonNode p = root.path("product");
    String name = p.path("name").asText("Produto");
    String price = formatMoneyNode(p.path("price"));
    boolean available = p.path("available").asBoolean(false);
    String desc = p.path("description").asText("");

    StringBuilder sb = new StringBuilder();
    sb.append("Detalhes de ")
        .append(name)
        .append(": R$ ")
        .append(price)
        .append(" (")
        .append(available ? "Disponivel" : "Indisponivel")
        .append(").");
    if (!desc.isBlank()) {
      sb.append(" ").append(desc).append(".");
    }
    JsonNode options = p.path("options");
    if (options.isArray() && !options.isEmpty()) {
      sb.append(" Opcoes/adicionais: ");
      List<String> groups = new ArrayList<>();
      for (JsonNode opt : options) {
        groups.add(opt.path("name").asText("Opcao"));
      }
      sb.append(String.join(", ", groups)).append(".");
    }
    return sb.toString();
  }

  private String formatAvailabilityReply(JsonNode root) {
    StringBuilder sb = new StringBuilder();
    JsonNode prod = root.path("productAvailability");
    if (prod.isObject() && !prod.isEmpty()) {
      if (prod.path("found").asBoolean(false)) {
        sb.append("O item ")
            .append(prod.path("name").asText(""))
            .append(" (R$ ")
            .append(formatMoneyNode(prod.path("price")))
            .append(") esta ")
            .append(prod.path("available").asBoolean(false) ? "disponivel" : "indisponivel")
            .append(" no momento.\n");
      }
    }

    JsonNode zones = root.path("deliveryZones");
    if (zones.isArray() && !zones.isEmpty()) {
      sb.append("Zonas de entrega ativas:\n");
      for (JsonNode z : zones) {
        sb.append("- ")
            .append(z.path("name").asText("Zona"))
            .append(": taxa R$ ")
            .append(formatMoneyNode(z.path("fee")))
            .append("\n");
      }
    } else {
      sb.append("Atendemos para retirada no local.\n");
    }
    return sb.toString().trim();
  }

  private String formatCalculateOrderReply(JsonNode root) {
    if (root.path("error").asBoolean(false)) {
      return root.path("message").asText("Nao foi possivel calcular o pedido com os itens informados.");
    }
    StringBuilder sb = new StringBuilder("Resumo do seu pedido calculado:\n");
    JsonNode items = root.path("items");
    if (items.isArray()) {
      for (JsonNode item : items) {
        sb.append("- ")
            .append(item.path("quantity").asInt(1))
            .append("x ")
            .append(item.path("productName").asText("Item"))
            .append(": R$ ")
            .append(formatMoneyNode(item.path("subtotal")))
            .append("\n");
      }
    }
    String deliveryType = root.path("deliveryType").asText("PICKUP");
    sb.append("Modalidade: ")
        .append("DELIVERY".equalsIgnoreCase(deliveryType) ? "Entrega" : "Retirada")
        .append("\n");
    sb.append("Subtotal: R$ ").append(formatMoneyNode(root.path("subtotal"))).append("\n");
    sb.append("Taxa de entrega: R$ ").append(formatMoneyNode(root.path("deliveryFee"))).append("\n");
    sb.append("Total: R$ ").append(formatMoneyNode(root.path("total"))).append("\n");
    sb.append(
        "Nenhum pedido foi finalizado ainda. Para confirmar a criacao do pedido, responda explicitamente 'Confirmo o pedido' informando a forma de pagamento (PIX, cartao ou dinheiro).");
    return sb.toString();
  }

  private String formatCheckoutOrderReply(JsonNode root) {
    if (root.path("rejected").asBoolean(false) || root.path("error").asBoolean(false)) {
      return root.path("message")
          .asText(
              "Para finalizar seu pedido com seguranca, preciso do calculo previo e da sua confirmacao explicita dizendo 'Confirmo o pedido'.");
    }
    int orderNumber = root.path("orderNumber").asInt(0);
    String total = formatMoneyNode(root.path("total"));
    String status = root.path("status").asText("PLACED");
    String paymentMethod = root.path("paymentMethod").asText("PIX");
    String deliveryType = root.path("deliveryType").asText("PICKUP");
    return String.format(
        "Pedido #%d confirmado com sucesso! Total: R$ %s - Pagamento: %s - Modalidade: %s - Status: %s.",
        orderNumber,
        total,
        paymentMethod,
        "DELIVERY".equalsIgnoreCase(deliveryType) ? "Entrega" : "Retirada",
        status);
  }

  private String buildMenuNotMatchedReply(JsonNode productsNode) {
    StringBuilder sb =
        new StringBuilder(
            "Nao encontrei esse item disponivel no cardapio. No momento temos as seguintes opcoes:\n");
    if (productsNode.isArray()) {
      for (JsonNode p : productsNode) {
        if (p.path("available").asBoolean(false)) {
          sb.append("- ")
              .append(p.path("name").asText("Item"))
              .append(" - R$ ")
              .append(formatMoneyNode(p.path("price")))
              .append("\n");
        }
      }
    }
    return sb.toString().trim();
  }

  private boolean isCheckoutIntent(String normalized) {
    if (ExplicitConfirmationPolicy.hasExplicitConsent(normalized)) {
      return true;
    }
    return normalized.contains("finalizar pedido") || normalized.contains("finalizar o pedido");
  }

  private boolean isOrderCalculationIntent(String normalized) {
    if (isCheckoutIntent(normalized)) {
      return false;
    }
    if (normalized.startsWith("quais ")
        || normalized.startsWith("qual ")
        || normalized.contains("tem no cardapio")
        || normalized.contains("ver o cardapio")
        || normalized.contains("mostrar cardapio")) {
      return false;
    }
    return normalized.contains("quero ")
        || normalized.contains("pedir ")
        || normalized.contains("gostaria ")
        || normalized.contains("adicionar ")
        || normalized.contains("adiciona ")
        || normalized.contains("calcular ")
        || normalized.contains("calcula ")
        || normalized.contains("montar pedido")
        || normalized.contains("fazer pedido")
        || normalized.contains("vou querer");
  }

  private boolean isProductDetailsIntent(String normalized) {
    return normalized.contains("detalhe")
        || normalized.contains("ingrediente")
        || normalized.contains("adicionais")
        || normalized.contains("acompanha");
  }

  private boolean isAvailabilityIntent(String normalized) {
    if (normalized.contains("cardapio") || normalized.contains("menu")) {
      return false;
    }
    return normalized.contains("horario")
        || normalized.contains("funcionamento")
        || normalized.contains("aberto")
        || normalized.contains("fechado")
        || normalized.contains("taxa de entrega")
        || normalized.contains("frete")
        || normalized.contains("zona de entrega")
        || normalized.contains("disponibilidade")
        || normalized.contains("esta disponivel");
  }

  private String extractSearchQuery(String normalized) {
    if (normalized.contains("pizza")) {
      return "pizza";
    }
    if (normalized.contains("bebida") || normalized.contains("refrigerante") || normalized.contains("suco")) {
      return "bebida";
    }
    if (normalized.contains("sobremesa") || normalized.contains("doce")) {
      return "sobremesa";
    }
    if (normalized.contains("hamburguer") || normalized.contains("lanche")) {
      return "hamburguer";
    }
    return "";
  }

  private String extractPaymentMethod(String normalized) {
    if (normalized.contains("pix")) {
      return "PIX";
    }
    if (normalized.contains("dinheiro")
        || normalized.contains("especie")
        || normalized.contains("cash")) {
      return "CASH";
    }
    if (normalized.contains("debito")) {
      return "DEBIT_CARD";
    }
    if (normalized.contains("cartao na entrega") || normalized.contains("maquininha")) {
      return "CARD_ON_DELIVERY";
    }
    if (normalized.contains("cartao")
        || normalized.contains("credito")
        || normalized.contains("card")) {
      return "CREDIT_CARD";
    }
    return "PIX";
  }

  private String extractDeliveryType(String normalized, List<AiChatMessage> messages) {
    if (normalized.contains("entrega")
        || normalized.contains("delivery")
        || normalized.contains("entregar")) {
      return "DELIVERY";
    }
    if (normalized.contains("retirada")
        || normalized.contains("retirar")
        || normalized.contains("balcao")
        || normalized.contains("pickup")) {
      return "PICKUP";
    }
    for (int i = messages.size() - 1; i >= 0; i--) {
      AiChatMessage msg = messages.get(i);
      if (msg.role() == AiMessageRole.USER) {
        String prev = ExplicitConfirmationPolicy.normalize(msg.content());
        if (prev.contains("entrega") || prev.contains("delivery")) {
          return "DELIVERY";
        }
        if (prev.contains("retirada") || prev.contains("pickup")) {
          return "PICKUP";
        }
      }
    }
    return "PICKUP";
  }

  private int findLastUserMessageIndex(List<AiChatMessage> messages) {
    for (int i = messages.size() - 1; i >= 0; i--) {
      if (messages.get(i).role() == AiMessageRole.USER) {
        return i;
      }
    }
    return -1;
  }

  private JsonNode readJson(String content) {
    try {
      return objectMapper.readTree(content != null ? content : "{}");
    } catch (Exception ex) {
      return objectMapper.createObjectNode();
    }
  }

  private String formatMoneyNode(JsonNode node) {
    if (node == null || node.isMissingNode() || node.isNull()) {
      return "0.00";
    }
    try {
      return new java.math.BigDecimal(node.asText("0.00"))
          .setScale(2, java.math.RoundingMode.HALF_UP)
          .toPlainString();
    } catch (NumberFormatException ex) {
      return "0.00";
    }
  }

  private int estimateInputTokens(AiProviderRequest request) {
    int chars = safeText(request.systemPrompt()).length();
    if (request.messages() != null) {
      for (AiChatMessage m : request.messages()) {
        chars += safeText(m.content()).length() + 12;
      }
    }
    return Math.max(16, chars / 4);
  }

  private int estimateTokens(String text) {
    return Math.max(8, safeText(text).length() / 4);
  }

  private String safeText(String s) {
    return s != null ? s : "";
  }
}
