package com.restaurantai.identity.web;

import com.restaurantai.identity.dto.IdentityDtos.AddMemberRequest;
import com.restaurantai.identity.dto.IdentityDtos.CreateRestaurantRequest;
import com.restaurantai.identity.dto.IdentityDtos.MemberResponse;
import com.restaurantai.identity.dto.IdentityDtos.RestaurantResponse;
import com.restaurantai.identity.dto.IdentityDtos.UpdateRestaurantRequest;
import com.restaurantai.identity.security.AuthenticatedUser;
import com.restaurantai.identity.service.RestaurantService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/restaurants")
public class RestaurantController {

  private final RestaurantService restaurantService;

  public RestaurantController(RestaurantService restaurantService) {
    this.restaurantService = restaurantService;
  }

  @GetMapping
  public List<RestaurantResponse> listRestaurants(
      @AuthenticationPrincipal AuthenticatedUser principal) {
    return restaurantService.listAccessibleRestaurants(principal.userId());
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public RestaurantResponse createRestaurant(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @Valid @RequestBody CreateRestaurantRequest request) {
    return restaurantService.createRestaurant(principal.userId(), request);
  }

  @GetMapping("/{id}")
  public RestaurantResponse getRestaurant(
      @AuthenticationPrincipal AuthenticatedUser principal, @PathVariable UUID id) {
    return restaurantService.getRestaurant(id, principal.userId());
  }

  @PatchMapping("/{id}")
  public RestaurantResponse updateRestaurant(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable UUID id,
      @Valid @RequestBody UpdateRestaurantRequest request) {
    return restaurantService.updateRestaurant(id, principal.userId(), request);
  }

  @GetMapping("/{id}/members")
  public List<MemberResponse> listMembers(
      @AuthenticationPrincipal AuthenticatedUser principal, @PathVariable UUID id) {
    return restaurantService.listMembers(id, principal.userId());
  }

  @PostMapping("/{id}/members")
  @ResponseStatus(HttpStatus.CREATED)
  public MemberResponse addMember(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable UUID id,
      @Valid @RequestBody AddMemberRequest request) {
    return restaurantService.addMember(id, principal.userId(), request);
  }
}
