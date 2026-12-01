package com.restaurantai.conversation;

import com.restaurantai.conversation.security.ConversationClientsProperties;
import com.restaurantai.conversation.security.ConversationCorsProperties;
import com.restaurantai.conversation.security.ConversationJwtProperties;
import com.restaurantai.conversation.security.InternalServiceProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties({
  ConversationJwtProperties.class,
  ConversationClientsProperties.class,
  ConversationCorsProperties.class,
  InternalServiceProperties.class
})
public class ConversationServiceApplication {

  public static void main(String[] args) {
    SpringApplication.run(ConversationServiceApplication.class, args);
  }
}
