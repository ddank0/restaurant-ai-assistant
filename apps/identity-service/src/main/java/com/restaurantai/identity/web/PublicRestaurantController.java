package com.restaurantai.identity.web;

import com.restaurantai.identity.dto.IdentityDtos.PublicRestaurantResponse;
import com.restaurantai.identity.service.RestaurantService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/public/restaurants")
public class PublicRestaurantController {

  private final RestaurantService restaurantService;

  public PublicRestaurantController(RestaurantService restaurantService) {
    this.restaurantService = restaurantService;
  }

  @GetMapping("/{slug}")
  public PublicRestaurantResponse getBySlug(@PathVariable String slug) {
    return restaurantService.getPublicRestaurantBySlug(slug);
  }
}
