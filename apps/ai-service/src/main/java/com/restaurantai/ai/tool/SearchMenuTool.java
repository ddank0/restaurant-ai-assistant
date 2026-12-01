package com.restaurantai.ai.tool;

import com.restaurantai.ai.client.CatalogClient;
import com.restaurantai.ai.client.CatalogClient.CatalogCategory;
import com.restaurantai.ai.client.CatalogClient.CatalogOption;
import com.restaurantai.ai.client.CatalogClient.CatalogOptionItem;
import com.restaurantai.ai.client.CatalogClient.CatalogProduct;
import com.restaurantai.ai.client.CatalogClient.PublicCatalogPayload;
import com.restaurantai.ai.guardrail.ExplicitConfirmationPolicy;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class SearchMenuTool implements AiTool {

  private final CatalogClient catalogClient;

  public SearchMenuTool(CatalogClient catalogClient) {
    this.catalogClient = catalogClient;
  }

  @Override
  public String name() {
    return "search_menu";
  }

  @Override
  public String description() {
    return "Busca categorias e produtos do cardapio oficial do restaurante, com precos reais e disponibilidade.";
  }

  @Override
  public int sortOrder() {
    return 1;
  }

  @Override
  public Map<String, Object> parametersSchema() {
    Map<String, Object> props = new LinkedHashMap<>();
    props.put(
        "query",
        Map.of(
            "type",
            "string",
            "description",
            "Termo opcional de busca por nome, descricao ou categoria."));
    props.put(
        "availableOnly",
        Map.of(
            "type",
            "boolean",
            "description",
            "Se verdadeiro, retorna apenas produtos disponiveis."));

    Map<String, Object> schema = new LinkedHashMap<>();
    schema.put("type", "object");
    schema.put("properties", props);
    schema.put("required", List.of());
    return schema;
  }

  @Override
  public ToolExecutionOutcome execute(
      Map<String, Object> arguments, ToolExecutionContext context) {
    // Sempre usa restaurantId validado no backend, ignorando qualquer valor vindo do modelo.
    PublicCatalogPayload catalog = catalogClient.getPublicCatalog(context.restaurantId());

    String rawQuery = arguments != null && arguments.get("query") != null
        ? String.valueOf(arguments.get("query"))
        : "";
    String normalizedQuery = normalizeSearchTerm(rawQuery);
    boolean availableOnly =
        arguments != null
            && Boolean.TRUE.equals(
                arguments.get("availableOnly") instanceof Boolean b
                    ? b
                    : Boolean.parseBoolean(String.valueOf(arguments.get("availableOnly"))));

    List<Map<String, Object>> matchedProducts = new ArrayList<>();
    if (catalog.categories() != null) {
      for (CatalogCategory category : catalog.categories()) {
        if (category.products() == null) {
          continue;
        }
        for (CatalogProduct product : category.products()) {
          if (availableOnly && !product.available()) {
            continue;
          }
          if (matchesQuery(product, category.name(), normalizedQuery)) {
            matchedProducts.add(toProductMap(product, category.name()));
          }
        }
      }
    }

    Map<String, Object> result = new LinkedHashMap<>();
    result.put("restaurantId", context.restaurantId().toString());
    result.put("query", rawQuery);
    result.put("totalFound", matchedProducts.size());
    result.put("products", matchedProducts);
    return ToolExecutionOutcome.success(result);
  }

  static boolean matchesQuery(
      CatalogProduct product, String categoryName, String normalizedQuery) {
    if (normalizedQuery == null || normalizedQuery.isBlank()) {
      return true;
    }
    String haystack =
        ExplicitConfirmationPolicy.normalize(
            (product.name() != null ? product.name() : "")
                + " "
                + (product.description() != null ? product.description() : "")
                + " "
                + (categoryName != null ? categoryName : ""));
    if (haystack.contains(normalizedQuery)) {
      return true;
    }
    if (normalizedQuery.endsWith("s") && normalizedQuery.length() > 3) {
      String singular = normalizedQuery.substring(0, normalizedQuery.length() - 1);
      return haystack.contains(singular);
    }
    return false;
  }

  static String normalizeSearchTerm(String query) {
    String norm = ExplicitConfirmationPolicy.normalize(query);
    if (norm.endsWith("es") && norm.length() > 5) {
      return norm.substring(0, norm.length() - 2);
    }
    if (norm.endsWith("s") && norm.length() > 3) {
      return norm.substring(0, norm.length() - 1);
    }
    return norm;
  }

  static Map<String, Object> toProductMap(CatalogProduct p, String fallbackCategoryName) {
    Map<String, Object> map = new LinkedHashMap<>();
    map.put("id", p.id().toString());
    map.put("name", p.name());
    map.put("description", p.description() != null ? p.description() : "");
    map.put(
        "categoryName",
        p.categoryName() != null ? p.categoryName() : (fallbackCategoryName != null ? fallbackCategoryName : ""));
    map.put("price", scaleMoney(p.price()));
    map.put("available", p.available());

    List<Map<String, Object>> optionList = new ArrayList<>();
    if (p.options() != null) {
      for (CatalogOption opt : p.options()) {
        Map<String, Object> optMap = new LinkedHashMap<>();
        optMap.put("id", opt.id().toString());
        optMap.put("name", opt.name());
        optMap.put("required", opt.required());
        optMap.put("minSelections", opt.minSelections());
        optMap.put("maxSelections", opt.maxSelections());

        List<Map<String, Object>> items = new ArrayList<>();
        if (opt.items() != null) {
          for (CatalogOptionItem item : opt.items()) {
            Map<String, Object> itemMap = new LinkedHashMap<>();
            itemMap.put("id", item.id().toString());
            itemMap.put("name", item.name());
            itemMap.put("priceDelta", scaleMoney(item.priceDelta()));
            itemMap.put("available", item.available());
            items.add(itemMap);
          }
        }
        optMap.put("items", items);
        optionList.add(optMap);
      }
    }
    map.put("options", optionList);
    return map;
  }

  private static BigDecimal scaleMoney(BigDecimal val) {
    return (val != null ? val : BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
  }
}
