package com.restaurantai.catalog.web;

import com.restaurantai.catalog.dto.CatalogDtos.PublicCatalogResponse;
import com.restaurantai.catalog.service.PublicCatalogService;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/restaurants")
public class PublicCatalogController {

  private final PublicCatalogService publicCatalogService;

  public PublicCatalogController(PublicCatalogService publicCatalogService) {
    this.publicCatalogService = publicCatalogService;
  }

  @GetMapping("/{restaurantId}/catalog")
  public PublicCatalogResponse getPublicCatalog(@PathVariable UUID restaurantId) {
    return publicCatalogService.getPublicCatalog(restaurantId);
  }
}
