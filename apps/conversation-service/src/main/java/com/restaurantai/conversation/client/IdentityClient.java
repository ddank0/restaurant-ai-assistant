package com.restaurantai.conversation.client;

import com.restaurantai.contracts.HttpHeadersConstants;
import com.restaurantai.contracts.RoleName;
import com.restaurantai.conversation.exception.ConversationException;
import com.restaurantai.conversation.security.ConversationClientsProperties;
import com.restaurantai.observability.CorrelationIdFilter;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

@Component
public class IdentityClient {

  private static final ParameterizedTypeReference<List<IdentityMemberResponse>> MEMBERS_LIST_TYPE =
      new ParameterizedTypeReference<>() {};

  private final RestClient restClient;
  private final ConversationClientsProperties properties;

  public IdentityClient(ConversationClientsProperties properties) {
    this.properties = properties;
    SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
    factory.setConnectTimeout(Duration.ofMillis(2500));
    factory.setReadTimeout(Duration.ofMillis(2500));
    this.restClient = RestClient.builder().requestFactory(factory).build();
  }

  public PublicRestaurantInfo resolveActiveRestaurantBySlug(String slug) {
    if (slug == null || slug.isBlank()) {
      throw new ConversationException(
          HttpStatus.BAD_REQUEST, "INVALID_RESTAURANT_SLUG", "restaurantSlug is required");
    }
    String normalized = slug.trim().toLowerCase();
    String url = properties.identityServiceUrl() + "/api/v1/public/restaurants/" + normalized;
    String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);

    try {
      PublicRestaurantInfo response =
          restClient
              .get()
              .uri(url)
              .header(
                  HttpHeadersConstants.CORRELATION_ID, correlationId != null ? correlationId : "")
              .retrieve()
              .body(PublicRestaurantInfo.class);

      if (response == null || response.id() == null || !"ACTIVE".equals(response.status())) {
        throw new ConversationException(
            HttpStatus.NOT_FOUND, "RESTAURANT_NOT_FOUND", "Active restaurant not found for slug");
      }

      return response;
    } catch (HttpClientErrorException.NotFound ex) {
      throw new ConversationException(
          HttpStatus.NOT_FOUND, "RESTAURANT_NOT_FOUND", "Active restaurant not found for slug");
    } catch (ConversationException ex) {
      throw ex;
    } catch (Exception ex) {
      throw new ConversationException(
          HttpStatus.SERVICE_UNAVAILABLE,
          "IDENTITY_SERVICE_UNAVAILABLE",
          "Unable to resolve restaurant slug with Identity Service");
    }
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
        throw new ConversationException(
            HttpStatus.FORBIDDEN,
            "TENANT_ACCESS_DENIED",
            "User does not have access to this restaurant");
      }

      return response.role();
    } catch (HttpClientErrorException.Forbidden | HttpClientErrorException.NotFound ex) {
      throw new ConversationException(
          HttpStatus.FORBIDDEN,
          "TENANT_ACCESS_DENIED",
          "User does not have access to this restaurant");
    } catch (HttpClientErrorException.Unauthorized ex) {
      throw new ConversationException(
          HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Invalid or expired authentication token");
    } catch (ConversationException ex) {
      throw ex;
    } catch (Exception ex) {
      throw new ConversationException(
          HttpStatus.SERVICE_UNAVAILABLE,
          "IDENTITY_SERVICE_UNAVAILABLE",
          "Unable to verify tenant membership with Identity Service");
    }
  }

  public void verifyMemberBelongsToRestaurant(
      UUID restaurantId, UUID targetUserId, String bearerToken) {
    String url =
        properties.identityServiceUrl() + "/api/v1/restaurants/" + restaurantId + "/members";
    String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);

    try {
      List<IdentityMemberResponse> members =
          restClient
              .get()
              .uri(url)
              .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken)
              .header(
                  HttpHeadersConstants.CORRELATION_ID, correlationId != null ? correlationId : "")
              .retrieve()
              .body(MEMBERS_LIST_TYPE);

      boolean found =
          members != null
              && members.stream().anyMatch(member -> targetUserId.equals(member.userId()));
      if (!found) {
        throw new ConversationException(
            HttpStatus.BAD_REQUEST,
            "ASSIGNEE_NOT_RESTAURANT_MEMBER",
            "Target user is not a member of this restaurant");
      }
    } catch (ConversationException ex) {
      throw ex;
    } catch (HttpClientErrorException.Forbidden | HttpClientErrorException.NotFound ex) {
      throw new ConversationException(
          HttpStatus.FORBIDDEN,
          "TENANT_ACCESS_DENIED",
          "User does not have access to this restaurant");
    } catch (HttpClientErrorException.Unauthorized ex) {
      throw new ConversationException(
          HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Invalid or expired authentication token");
    } catch (Exception ex) {
      throw new ConversationException(
          HttpStatus.SERVICE_UNAVAILABLE,
          "IDENTITY_SERVICE_UNAVAILABLE",
          "Unable to verify restaurant members with Identity Service");
    }
  }

  public record PublicRestaurantInfo(UUID id, String name, String slug, String status) {}

  public record IdentityRestaurantRoleResponse(UUID id, RoleName role) {}

  public record IdentityMemberResponse(UUID userId, RoleName role) {}
}
