package com.restaurantai.ai.client;

import com.restaurantai.ai.config.AiClientsProperties;
import com.restaurantai.ai.config.AiInternalProperties;
import com.restaurantai.ai.exception.AiException;
import com.restaurantai.contracts.ConversationStatus;
import com.restaurantai.contracts.HttpHeadersConstants;
import com.restaurantai.observability.CorrelationIdFilter;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

@Component
public class ConversationContextClient {

  private final RestClient restClient;
  private final AiClientsProperties clientsProperties;
  private final AiInternalProperties internalProperties;

  public ConversationContextClient(
      AiClientsProperties clientsProperties, AiInternalProperties internalProperties) {
    this.clientsProperties = clientsProperties;
    this.internalProperties = internalProperties;
    SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
    factory.setConnectTimeout(Duration.ofMillis(3000));
    factory.setReadTimeout(Duration.ofMillis(4000));
    this.restClient = RestClient.builder().requestFactory(factory).build();
  }

  public Optional<InternalConversationContext> getConversationContext(
      UUID restaurantId, UUID conversationId) {
    String url =
        clientsProperties.conversationServiceUrl()
            + "/internal/v1/restaurants/"
            + restaurantId
            + "/conversations/"
            + conversationId
            + "/context";
    String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);

    try {
      InternalConversationContext context =
          restClient
              .get()
              .uri(url)
              .header(HttpHeadersConstants.INTERNAL_SERVICE_KEY, internalProperties.serviceKey())
              .header(
                  HttpHeadersConstants.CORRELATION_ID, correlationId != null ? correlationId : "")
              .retrieve()
              .body(InternalConversationContext.class);
      return Optional.ofNullable(context);
    } catch (HttpClientErrorException.NotFound ex) {
      return Optional.empty();
    } catch (HttpClientErrorException.Unauthorized ex) {
      throw new AiException(
          HttpStatus.INTERNAL_SERVER_ERROR,
          "CONVERSATION_AUTH_ERROR",
          "Internal service key rejected by Conversation Service");
    } catch (Exception ex) {
      throw new AiException(
          HttpStatus.SERVICE_UNAVAILABLE,
          "CONVERSATION_SERVICE_UNAVAILABLE",
          "Unable to fetch conversation context from Conversation Service");
    }
  }

  public record CustomerAddressDto(
      UUID id,
      UUID customerId,
      String street,
      String number,
      String complement,
      String district,
      String city,
      String state,
      String postalCode) {}

  public record ConversationMessageDto(
      UUID id,
      UUID conversationId,
      String sender,
      String content,
      Map<String, Object> metadata,
      Instant createdAt) {}

  public record InternalConversationContext(
      UUID conversationId,
      UUID restaurantId,
      UUID customerId,
      ConversationStatus status,
      List<CustomerAddressDto> customerAddresses,
      List<ConversationMessageDto> recentMessages) {}
}
