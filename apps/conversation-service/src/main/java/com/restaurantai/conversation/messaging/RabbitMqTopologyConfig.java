package com.restaurantai.conversation.messaging;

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

  public static final String MESSAGE_PROCESSED_QUEUE = "conversation.message-processed.q";
  public static final String MESSAGE_PROCESSED_DLQ = "conversation.message-processed.dlq";
  public static final String ORDER_EVENTS_QUEUE = "conversation.order-events.q";
  public static final String ORDER_EVENTS_DLQ = "conversation.order-events.dlq";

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
  public Queue messageProcessedQueue() {
    return QueueBuilder.durable(MESSAGE_PROCESSED_QUEUE)
        .withArgument("x-dead-letter-exchange", RabbitMqExchanges.DEAD_LETTER)
        .withArgument("x-dead-letter-routing-key", MESSAGE_PROCESSED_DLQ)
        .build();
  }

  @Bean
  public Queue messageProcessedDlq() {
    return QueueBuilder.durable(MESSAGE_PROCESSED_DLQ).build();
  }

  @Bean
  public Binding messageProcessedBinding(
      Queue messageProcessedQueue, TopicExchange domainEventsExchange) {
    return BindingBuilder.bind(messageProcessedQueue)
        .to(domainEventsExchange)
        .with(EventTypes.MESSAGE_PROCESSED_V1);
  }

  @Bean
  public Binding messageProcessedDlqBinding(
      Queue messageProcessedDlq, TopicExchange deadLetterExchange) {
    return BindingBuilder.bind(messageProcessedDlq)
        .to(deadLetterExchange)
        .with(MESSAGE_PROCESSED_DLQ);
  }

  @Bean
  public Queue orderEventsQueue() {
    return QueueBuilder.durable(ORDER_EVENTS_QUEUE)
        .withArgument("x-dead-letter-exchange", RabbitMqExchanges.DEAD_LETTER)
        .withArgument("x-dead-letter-routing-key", ORDER_EVENTS_DLQ)
        .build();
  }

  @Bean
  public Queue orderEventsDlq() {
    return QueueBuilder.durable(ORDER_EVENTS_DLQ).build();
  }

  @Bean
  public Binding orderCreatedBinding(Queue orderEventsQueue, TopicExchange domainEventsExchange) {
    return BindingBuilder.bind(orderEventsQueue)
        .to(domainEventsExchange)
        .with(EventTypes.ORDER_CREATED_V1);
  }

  @Bean
  public Binding orderStatusChangedBinding(
      Queue orderEventsQueue, TopicExchange domainEventsExchange) {
    return BindingBuilder.bind(orderEventsQueue)
        .to(domainEventsExchange)
        .with(EventTypes.ORDER_STATUS_CHANGED_V1);
  }

  @Bean
  public Binding orderEventsDlqBinding(Queue orderEventsDlq, TopicExchange deadLetterExchange) {
    return BindingBuilder.bind(orderEventsDlq).to(deadLetterExchange).with(ORDER_EVENTS_DLQ);
  }
}
