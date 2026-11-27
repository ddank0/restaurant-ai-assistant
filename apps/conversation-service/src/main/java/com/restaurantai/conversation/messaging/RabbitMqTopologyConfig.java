package com.restaurantai.conversation.messaging;

import com.restaurantai.events.RabbitMqExchanges;
import org.springframework.amqp.core.TopicExchange;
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
}
