package com.restaurantai.ai.tool;

import com.restaurantai.ai.client.CatalogClient;
import com.restaurantai.ai.client.CatalogClient.CatalogCategory;
import com.restaurantai.ai.client.CatalogClient.CatalogDeliveryZone;
import com.restaurantai.ai.client.CatalogClient.CatalogHour;
import com.restaurantai.ai.client.CatalogClient.CatalogProduct;
import com.restaurantai.ai.client.CatalogClient.PublicCatalogPayload;
import com.restaurantai.ai.guardrail.ExplicitConfirmationPolicy;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class CheckAvailabilityTool implements AiTool {

  private final CatalogClient catalogClient;

  public CheckAvailabilityTool(CatalogClient catalogClient) {
    this.catalogClient = catalogClient;
  }

  @Override
  public String name() {
    return "check_availability";
  }

  @Override
  public String description() {
    return "Consulta horarios de funcionamento, zonas e taxas de entrega ativas e disponibilidade de produto no restaurante.";
  }

  @Override
  public int sortOrder() {
    return 3;
  }

  @Override
  public Map<String, Object> parametersSchema() {
    Map<String, Object> props = new LinkedHashMap<>();
    props.put(
        "productId",
        Map.of("type", "string", "description", "UUID opcional do produto para checar disponibilidade."));
    props.put(
        "productName",
        Map.of("type", "string", "description", "Nome opcional do produto para checar disponibilidade."));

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

    UUID productId = parseUuidOrNull(arguments != null ? arguments.get("productId") : null);
    String productNameNorm =
        ExplicitConfirmationPolicy.normalize(
            arguments != null && arguments.get("productName") != null
                ? String.valueOf(arguments.get("productName"))
                : "");

    Map<String, Object> result = new LinkedHashMap<>();
    result.put("restaurantId", context.restaurantId().toString());

    if (productId != null || !productNameNorm.isBlank()) {
      CatalogProduct matched = findProduct(catalog, productId, productNameNorm);
      Map<String, Object> prodStatus = new LinkedHashMap<>();
      if (matched == null) {
        prodStatus.put("found", false);
      } else {
        prodStatus.put("found", true);
        prodStatus.put("productId", matched.id().toString());
        prodStatus.put("name", matched.name());
        prodStatus.put("available", matched.available());
        prodStatus.put(
            "price",
            (matched.price() != null ? matched.price() : BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP));
      }
      result.put("productAvailability", prodStatus);
    }

    List<Map<String, Object>> hours = new ArrayList<>();
    if (catalog.hours() != null) {
      for (CatalogHour h : catalog.hours()) {
        Map<String, Object> hMap = new LinkedHashMap<>();
        hMap.put("weekday", h.weekday());
        hMap.put("opensAt", h.opensAt() != null ? h.opensAt().toString() : null);
        hMap.put("closesAt", h.closesAt() != null ? h.closesAt().toString() : null);
        hMap.put("closed", h.closed());
        hours.add(hMap);
      }
    }
    result.put("hours", hours);

    List<Map<String, Object>> activeZones = new ArrayList<>();
    if (catalog.deliveryZones() != null) {
      for (CatalogDeliveryZone z : catalog.deliveryZones()) {
        if (!z.active()) {
          continue;
        }
        Map<String, Object> zMap = new LinkedHashMap<>();
        zMap.put("id", z.id().toString());
        zMap.put("name", z.name());
        zMap.put(
            "fee",
            (z.fee() != null ? z.fee() : BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP));
        activeZones.add(zMap);
      }
    }
    result.put("deliveryZones", activeZones);

    return ToolExecutionOutcome.success(result);
  }

  private CatalogProduct findProduct(
      PublicCatalogPayload catalog, UUID productId, String productNameNorm) {
    if (catalog.categories() == null) {
      return null;
    }
    for (CatalogCategory cat : catalog.categories()) {
      if (cat.products() == null) {
        continue;
      }
      for (CatalogProduct p : cat.products()) {
        if (productId != null && productId.equals(p.id())) {
          return p;
        }
        String pNorm = ExplicitConfirmationPolicy.normalize(p.name());
        if (productId == null && !productNameNorm.isBlank() && pNorm.contains(productNameNorm)) {
          return p;
        }
      }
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
