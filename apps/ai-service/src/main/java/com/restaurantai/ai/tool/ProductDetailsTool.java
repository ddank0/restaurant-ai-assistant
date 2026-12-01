package com.restaurantai.ai.tool;

import com.restaurantai.ai.client.CatalogClient;
import com.restaurantai.ai.client.CatalogClient.CatalogCategory;
import com.restaurantai.ai.client.CatalogClient.CatalogProduct;
import com.restaurantai.ai.client.CatalogClient.PublicCatalogPayload;
import com.restaurantai.ai.guardrail.ExplicitConfirmationPolicy;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class ProductDetailsTool implements AiTool {

  private final CatalogClient catalogClient;

  public ProductDetailsTool(CatalogClient catalogClient) {
    this.catalogClient = catalogClient;
  }

  @Override
  public String name() {
    return "product_details";
  }

  @Override
  public String description() {
    return "Retorna os detalhes completos, opcoes e adicionais disponiveis de um produto especifico do restaurante.";
  }

  @Override
  public int sortOrder() {
    return 2;
  }

  @Override
  public Map<String, Object> parametersSchema() {
    Map<String, Object> props = new LinkedHashMap<>();
    props.put(
        "productId",
        Map.of("type", "string", "description", "UUID do produto no catalogo."));
    props.put(
        "productName",
        Map.of("type", "string", "description", "Nome do produto caso o UUID nao seja informado."));

    Map<String, Object> schema = new LinkedHashMap<>();
    schema.put("type", "object");
    schema.put("properties", props);
    schema.put("required", List.of());
    return schema;
  }

  @Override
  public ToolExecutionOutcome execute(
      Map<String, Object> arguments, ToolExecutionContext context) {
    PublicCatalogPayload catalog = catalogClient.getPublicCatalog(context.restaurantId());
    UUID targetId = parseUuidOrNull(arguments != null ? arguments.get("productId") : null);
    String targetNameNorm =
        ExplicitConfirmationPolicy.normalize(
            arguments != null && arguments.get("productName") != null
                ? String.valueOf(arguments.get("productName"))
                : "");

    CatalogProduct found = null;
    String foundCategory = "";

    if (catalog.categories() != null) {
      for (CatalogCategory cat : catalog.categories()) {
        if (cat.products() == null) {
          continue;
        }
        for (CatalogProduct p : cat.products()) {
          if (targetId != null && targetId.equals(p.id())) {
            found = p;
            foundCategory = cat.name();
            break;
          }
          String pNorm = ExplicitConfirmationPolicy.normalize(p.name());
          if (targetId == null
              && !targetNameNorm.isBlank()
              && (pNorm.equals(targetNameNorm) || pNorm.contains(targetNameNorm))) {
            found = p;
            foundCategory = cat.name();
            break;
          }
        }
        if (found != null) {
          break;
        }
      }
    }

    Map<String, Object> result = new LinkedHashMap<>();
    result.put("restaurantId", context.restaurantId().toString());
    if (found == null) {
      result.put("found", false);
      result.put("message", "Produto nao encontrado no cardapio deste restaurante.");
      return ToolExecutionOutcome.success(result);
    }

    result.put("found", true);
    result.put("product", SearchMenuTool.toProductMap(found, foundCategory));
    return ToolExecutionOutcome.success(result);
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
