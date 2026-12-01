package com.restaurantai.notification.security;

import com.restaurantai.contracts.HttpHeadersConstants;
import com.restaurantai.contracts.RoleName;
import com.restaurantai.notification.config.NotificationClientsProperties;
import com.restaurantai.notification.exception.NotificationException;
import com.restaurantai.observability.CorrelationIdFilter;
import java.time.Duration;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

@Component
public class IdentityTenantClient {

  private final RestClient restClient;
  private final NotificationClientsProperties properties;

  public IdentityTenantClient(NotificationClientsProperties properties) {
    this.properties = properties;
    SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
    factory.setConnectTimeout(Duration.ofMillis(2500));
    factory.setReadTimeout(Duration.ofMillis(2500));
    this.restClient = RestClient.builder().requestFactory(factory).build();
  }

  public RoleName resolveUserRole(UUID restaurantId, String bearerToken) {
    String url = properties.identityServiceUrl() + "/api/v1/restaurants/" + restaurantId;
    String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);

    try {
      IdentityRestaurantRoleResponse response =
          restClient
              .get()
              .uri(url)
              .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken)
              .header(
                  HttpHeadersConstants.CORRELATION_ID, correlationId != null ? correlationId : "")
              .retrieve()
              .body(IdentityRestaurantRoleResponse.class);

      if (response == null || response.role() == null) {
        throw new NotificationException(
            HttpStatus.FORBIDDEN,
            "TENANT_ACCESS_DENIED",
            "User does not have access to this restaurant");
      }

      return response.role();
    } catch (HttpClientErrorException.Forbidden | HttpClientErrorException.NotFound ex) {
      throw new NotificationException(
          HttpStatus.FORBIDDEN,
          "TENANT_ACCESS_DENIED",
          "User does not have access to this restaurant");
    } catch (HttpClientErrorException.Unauthorized ex) {
      throw new NotificationException(
          HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Invalid or expired authentication token");
    } catch (NotificationException ex) {
      throw ex;
    } catch (Exception ex) {
      throw new NotificationException(
          HttpStatus.SERVICE_UNAVAILABLE,
          "IDENTITY_SERVICE_UNAVAILABLE",
          "Unable to verify tenant membership with Identity Service");
    }
  }

  public record IdentityRestaurantRoleResponse(UUID id, RoleName role) {}
}
