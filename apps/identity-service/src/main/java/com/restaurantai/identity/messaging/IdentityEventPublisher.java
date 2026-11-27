package com.restaurantai.identity.messaging;

import com.restaurantai.events.DomainEvent;
import com.restaurantai.events.EventTypes;
import com.restaurantai.events.RabbitMqExchanges;
import com.restaurantai.events.RestaurantCreatedV1Data;
import com.restaurantai.identity.domain.RestaurantEntity;
import com.restaurantai.observability.CorrelationIdFilter;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

@Component
public class IdentityEventPublisher {

  private static final Logger log = LoggerFactory.getLogger(IdentityEventPublisher.class);
  private static final String PRODUCER = "identity-service";

  private final RabbitTemplate rabbitTemplate;

  public IdentityEventPublisher(RabbitTemplate rabbitTemplate) {
    this.rabbitTemplate = rabbitTemplate;
  }

  public void publishRestaurantCreated(RestaurantEntity restaurant) {
    String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
    if (correlationId == null || correlationId.isBlank()) {
      correlationId = UUID.randomUUID().toString();
    }

    DomainEvent<RestaurantCreatedV1Data> event =
        new DomainEvent<>(
            UUID.randomUUID(),
            EventTypes.RESTAURANT_CREATED_V1,
            Instant.now(),
            PRODUCER,
            correlationId,
            restaurant.getId(),
            new RestaurantCreatedV1Data(
                restaurant.getId(), restaurant.getName(), restaurant.getSlug()));

    rabbitTemplate.convertAndSend(
        RabbitMqExchanges.DOMAIN_EVENTS, EventTypes.RESTAURANT_CREATED_V1, event);

    log.info(
        "Published event {} for restaurantId={} slug={}",
        EventTypes.RESTAURANT_CREATED_V1,
        restaurant.getId(),
        restaurant.getSlug());
  }
}
