package com.restaurantai.ai.client;

import com.restaurantai.ai.config.AiClientsProperties;
import com.restaurantai.ai.exception.AiException;
import com.restaurantai.contracts.HttpHeadersConstants;
import com.restaurantai.observability.CorrelationIdFilter;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalTime;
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
  private final AiClientsProperties properties;

  public CatalogClient(AiClientsProperties properties) {
    this.properties = properties;
    SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
    factory.setConnectTimeout(Duration.ofMillis(3000));
    factory.setReadTimeout(Duration.ofMillis(4000));
    this.restClient = RestClient.builder().requestFactory(factory).build();
  }

  public PublicCatalogPayload getPublicCatalog(UUID restaurantId) {
    String url =
        properties.catalogServiceUrl() + "/api/v1/restaurants/" + restaurantId + "/catalog";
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
        throw new AiException(
            HttpStatus.SERVICE_UNAVAILABLE,
            "CATALOG_SERVICE_UNAVAILABLE",
            "Empty catalog response from Catalog Service");
      }
      return payload;
    } catch (HttpClientErrorException.NotFound ex) {
      throw new AiException(
          HttpStatus.NOT_FOUND, "RESTAURANT_CATALOG_NOT_FOUND", "Restaurant catalog not found");
    } catch (AiException ex) {
      throw ex;
    } catch (Exception ex) {
      throw new AiException(
          HttpStatus.SERVICE_UNAVAILABLE,
          "CATALOG_SERVICE_UNAVAILABLE",
          "Unable to fetch catalog from Catalog Service");
    }
  }

  public record PublicCatalogPayload(
      UUID restaurantId,
      List<CatalogCategory> categories,
      List<CatalogHour> hours,
      List<CatalogDeliveryZone> deliveryZones) {}

  public record CatalogCategory(
      UUID id,
      String name,
      String description,
      int sortOrder,
      List<CatalogProduct> products) {}

  public record CatalogProduct(
      UUID id,
      UUID restaurantId,
      UUID categoryId,
      String categoryName,
      String name,
      String description,
      String imageUrl,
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

  public record CatalogHour(
      UUID id, short weekday, LocalTime opensAt, LocalTime closesAt, boolean closed) {}

  public record CatalogDeliveryZone(
      UUID id,
      UUID restaurantId,
      String name,
      BigDecimal fee,
      boolean active,
      Map<String, Object> coverage) {}
}
