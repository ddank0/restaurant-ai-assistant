package com.restaurantai.ai;

import com.restaurantai.ai.config.AiClientsProperties;
import com.restaurantai.ai.config.AiInternalProperties;
import com.restaurantai.ai.config.AiProviderProperties;
import com.restaurantai.ai.security.AiJwtProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties({
  AiProviderProperties.class,
  AiClientsProperties.class,
  AiInternalProperties.class,
  AiJwtProperties.class
})
public class AiServiceApplication {

  public static void main(String[] args) {
    SpringApplication.run(AiServiceApplication.class, args);
  }
}
