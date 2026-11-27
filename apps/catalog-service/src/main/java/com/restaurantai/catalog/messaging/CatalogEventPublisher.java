package com.restaurantai.catalog.messaging;

import com.restaurantai.events.DomainEvent;
import com.restaurantai.events.EventTypes;
import com.restaurantai.events.ProductAvailabilityChangedV1Data;
import com.restaurantai.events.RabbitMqExchanges;
import com.restaurantai.observability.CorrelationIdFilter;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

@Component
public class CatalogEventPublisher {

  private static final Logger log = LoggerFactory.getLogger(CatalogEventPublisher.class);
  private static final String PRODUCER = "catalog-service";

  private final RabbitTemplate rabbitTemplate;

  public CatalogEventPublisher(RabbitTemplate rabbitTemplate) {
    this.rabbitTemplate = rabbitTemplate;
  }

  public void publishProductAvailabilityChanged(
      UUID restaurantId, UUID productId, boolean available) {
    String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
    if (correlationId == null || correlationId.isBlank()) {
      correlationId = UUID.randomUUID().toString();
    }

    DomainEvent<ProductAvailabilityChangedV1Data> event =
        new DomainEvent<>(
            UUID.randomUUID(),
            EventTypes.PRODUCT_AVAILABILITY_CHANGED_V1,
            Instant.now(),
            PRODUCER,
            correlationId,
            restaurantId,
            new ProductAvailabilityChangedV1Data(productId, available));

    rabbitTemplate.convertAndSend(
        RabbitMqExchanges.DOMAIN_EVENTS, EventTypes.PRODUCT_AVAILABILITY_CHANGED_V1, event);

    log.info(
        "Published event {} for restaurantId={} productId={} available={}",
        EventTypes.PRODUCT_AVAILABILITY_CHANGED_V1,
        restaurantId,
        productId,
        available);
  }
}
