package com.restaurantai.notification.messaging;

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

  public static final String NOTIFICATION_EVENTS_QUEUE = "notification.events.q";
  public static final String NOTIFICATION_EVENTS_DLQ = "notification.events.dlq";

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
  public Queue notificationEventsQueue() {
    return QueueBuilder.durable(NOTIFICATION_EVENTS_QUEUE)
        .withArgument("x-dead-letter-exchange", RabbitMqExchanges.DEAD_LETTER)
        .withArgument("x-dead-letter-routing-key", NOTIFICATION_EVENTS_DLQ)
        .build();
  }

  @Bean
  public Queue notificationEventsDlq() {
    return QueueBuilder.durable(NOTIFICATION_EVENTS_DLQ).build();
  }

  @Bean
  public Binding orderCreatedBinding(
      Queue notificationEventsQueue, TopicExchange domainEventsExchange) {
    return BindingBuilder.bind(notificationEventsQueue)
        .to(domainEventsExchange)
        .with(EventTypes.ORDER_CREATED_V1);
  }

  @Bean
  public Binding orderStatusChangedBinding(
      Queue notificationEventsQueue, TopicExchange domainEventsExchange) {
    return BindingBuilder.bind(notificationEventsQueue)
        .to(domainEventsExchange)
        .with(EventTypes.ORDER_STATUS_CHANGED_V1);
  }

  @Bean
  public Binding notificationEventsDlqBinding(
      Queue notificationEventsDlq, TopicExchange deadLetterExchange) {
    return BindingBuilder.bind(notificationEventsDlq)
        .to(deadLetterExchange)
        .with(NOTIFICATION_EVENTS_DLQ);
  }
}
