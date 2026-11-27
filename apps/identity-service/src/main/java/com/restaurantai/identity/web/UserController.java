package com.restaurantai.identity.web;

import com.restaurantai.identity.dto.IdentityDtos.CurrentUserResponse;
import com.restaurantai.identity.security.AuthenticatedUser;
import com.restaurantai.identity.service.UserService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users")
public class UserController {

  private final UserService userService;

  public UserController(UserService userService) {
    this.userService = userService;
  }

  @GetMapping("/me")
  public CurrentUserResponse getCurrentUser(@AuthenticationPrincipal AuthenticatedUser principal) {
    return userService.getCurrentUser(principal.userId());
  }
}
