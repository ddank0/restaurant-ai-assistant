package com.restaurantai.ai.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.restaurantai.events.EventTypes;
import com.restaurantai.events.RabbitMqExchanges;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMqTopologyConfig {

  public static final String MESSAGE_RECEIVED_QUEUE = "ai.message-received.q";
  public static final String MESSAGE_RECEIVED_DLQ = "ai.message-received.dlq";
  public static final String CATALOG_EVENTS_QUEUE = "ai.catalog-events.q";
  public static final String CATALOG_EVENTS_DLQ = "ai.catalog-events.dlq";

  @Bean
  public TopicExchange domainEventsExchange() {
    return new TopicExchange(RabbitMqExchanges.DOMAIN_EVENTS, true, false);
  }

  @Bean
  public TopicExchange deadLetterExchange() {
    return new TopicExchange(RabbitMqExchanges.DEAD_LETTER, true, false);
  }

  @Bean
  public MessageConverter jacksonMessageConverter(ObjectMapper objectMapper) {
    return new Jackson2JsonMessageConverter(objectMapper);
  }

  @Bean
  public Queue messageReceivedQueue() {
    return QueueBuilder.durable(MESSAGE_RECEIVED_QUEUE)
        .withArgument("x-dead-letter-exchange", RabbitMqExchanges.DEAD_LETTER)
        .withArgument("x-dead-letter-routing-key", MESSAGE_RECEIVED_DLQ)
        .build();
  }

  @Bean
  public Queue messageReceivedDlq() {
    return QueueBuilder.durable(MESSAGE_RECEIVED_DLQ).build();
  }

  @Bean
  public Binding messageReceivedBinding(
      Queue messageReceivedQueue, TopicExchange domainEventsExchange) {
    return BindingBuilder.bind(messageReceivedQueue)
        .to(domainEventsExchange)
        .with(EventTypes.MESSAGE_RECEIVED_V1);
  }

  @Bean
  public Binding messageReceivedDlqBinding(
      Queue messageReceivedDlq, TopicExchange deadLetterExchange) {
    return BindingBuilder.bind(messageReceivedDlq)
        .to(deadLetterExchange)
        .with(MESSAGE_RECEIVED_DLQ);
  }

  @Bean
  public Queue catalogEventsQueue() {
    return QueueBuilder.durable(CATALOG_EVENTS_QUEUE)
        .withArgument("x-dead-letter-exchange", RabbitMqExchanges.DEAD_LETTER)
        .withArgument("x-dead-letter-routing-key", CATALOG_EVENTS_DLQ)
        .build();
  }

  @Bean
  public Queue catalogEventsDlq() {
    return QueueBuilder.durable(CATALOG_EVENTS_DLQ).build();
  }

  @Bean
  public Binding productAvailabilityChangedBinding(
      Queue catalogEventsQueue, TopicExchange domainEventsExchange) {
    return BindingBuilder.bind(catalogEventsQueue)
        .to(domainEventsExchange)
        .with(EventTypes.PRODUCT_AVAILABILITY_CHANGED_V1);
  }

  @Bean
  public Binding catalogEventsDlqBinding(
      Queue catalogEventsDlq, TopicExchange deadLetterExchange) {
    return BindingBuilder.bind(catalogEventsDlq)
        .to(deadLetterExchange)
        .with(CATALOG_EVENTS_DLQ);
  }
}
