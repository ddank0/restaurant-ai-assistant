package com.restaurantai.notification;

import com.restaurantai.notification.config.NotificationClientsProperties;
import com.restaurantai.notification.security.NotificationJwtProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties({
  NotificationJwtProperties.class,
  NotificationClientsProperties.class
})
public class NotificationServiceApplication {

  public static void main(String[] args) {
    SpringApplication.run(NotificationServiceApplication.class, args);
  }
}
