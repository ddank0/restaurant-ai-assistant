package com.restaurantai.catalog;

import com.restaurantai.catalog.security.CatalogClientsProperties;
import com.restaurantai.catalog.security.CatalogJwtProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties({CatalogJwtProperties.class, CatalogClientsProperties.class})
public class CatalogServiceApplication {

  public static void main(String[] args) {
    SpringApplication.run(CatalogServiceApplication.class, args);
  }
}
