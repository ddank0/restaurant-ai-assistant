package com.restaurantai.order.client;

import com.restaurantai.contracts.HttpHeadersConstants;
import com.restaurantai.observability.CorrelationIdFilter;
import com.restaurantai.order.exception.OrderException;
import com.restaurantai.order.security.OrderClientsProperties;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

@Component
public class CatalogClient {

  private final RestClient restClient;
  private final OrderClientsProperties properties;

  public CatalogClient(OrderClientsProperties properties) {
    this.properties = properties;
    SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
    factory.setConnectTimeout(Duration.ofMillis(3000));
    factory.setReadTimeout(Duration.ofMillis(4000));
    this.restClient = RestClient.builder().requestFactory(factory).build();
  }

  public CatalogSnapshot getPublicCatalog(UUID restaurantId) {
    String url = properties.catalogServiceUrl() + "/api/v1/restaurants/" + restaurantId + "/catalog";
    String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);

    try {
      PublicCatalogPayload payload =
          restClient
              .get()
              .uri(url)
              .header(
                  HttpHeadersConstants.CORRELATION_ID, correlationId != null ? correlationId : "")
              .retrieve()
              .body(PublicCatalogPayload.class);

      if (payload == null) {
        throw new OrderException(
            HttpStatus.SERVICE_UNAVAILABLE,
            "CATALOG_SERVICE_UNAVAILABLE",
            "Empty catalog response from Catalog Service");
      }

      Map<UUID, CatalogProduct> productsById = new LinkedHashMap<>();
      if (payload.categories() != null) {
        for (CatalogCategory category : payload.categories()) {
          if (category.products() != null) {
            for (CatalogProduct product : category.products()) {
              productsById.put(product.id(), product);
            }
          }
        }
      }

      Map<UUID, CatalogDeliveryZone> zonesById = new LinkedHashMap<>();
      if (payload.deliveryZones() != null) {
        for (CatalogDeliveryZone zone : payload.deliveryZones()) {
          if (zone.active()) {
            zonesById.put(zone.id(), zone);
          }
        }
      }

      return new CatalogSnapshot(restaurantId, productsById, zonesById);
    } catch (HttpClientErrorException.NotFound ex) {
      throw new OrderException(
          HttpStatus.NOT_FOUND, "RESTAURANT_CATALOG_NOT_FOUND", "Restaurant catalog not found");
    } catch (OrderException ex) {
      throw ex;
    } catch (Exception ex) {
      throw new OrderException(
          HttpStatus.SERVICE_UNAVAILABLE,
          "CATALOG_SERVICE_UNAVAILABLE",
          "Unable to fetch catalog from Catalog Service");
    }
  }

  public record PublicCatalogPayload(
      UUID restaurantId,
      List<CatalogCategory> categories,
      List<CatalogDeliveryZone> deliveryZones) {}

  public record CatalogCategory(UUID id, String name, List<CatalogProduct> products) {}

  public record CatalogProduct(
      UUID id,
      UUID restaurantId,
      UUID categoryId,
      String name,
      BigDecimal price,
      boolean available,
      List<CatalogOption> options) {}

  public record CatalogOption(
      UUID id,
      String name,
      boolean required,
      int minSelections,
      int maxSelections,
      List<CatalogOptionItem> items) {}

  public record CatalogOptionItem(
      UUID id, String name, BigDecimal priceDelta, boolean available) {}

  public record CatalogDeliveryZone(
      UUID id, UUID restaurantId, String name, BigDecimal fee, boolean active) {}

  public record CatalogSnapshot(
      UUID restaurantId,
      Map<UUID, CatalogProduct> productsById,
      Map<UUID, CatalogDeliveryZone> activeDeliveryZonesById) {}
}
