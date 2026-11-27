package com.restaurantai.identity.messaging;

import com.restaurantai.events.RabbitMqExchanges;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMqTopologyConfig {

  @Bean
  public TopicExchange domainEventsExchange() {
    return new TopicExchange(RabbitMqExchanges.DOMAIN_EVENTS, true, false);
  }

  @Bean
  public TopicExchange deadLetterExchange() {
    return new TopicExchange(RabbitMqExchanges.DEAD_LETTER, true, false);
  }

  @Bean
  public MessageConverter jacksonMessageConverter() {
    return new Jackson2JsonMessageConverter();
  }
}
