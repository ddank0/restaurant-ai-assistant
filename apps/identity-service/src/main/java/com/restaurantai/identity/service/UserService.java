package com.restaurantai.identity.service;

import com.restaurantai.identity.domain.UserEntity;
import com.restaurantai.identity.dto.IdentityDtos.CurrentUserResponse;
import com.restaurantai.identity.dto.IdentityDtos.MembershipSummary;
import com.restaurantai.identity.exception.IdentityException;
import com.restaurantai.identity.repository.MembershipRepository;
import com.restaurantai.identity.repository.UserRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

  private final UserRepository userRepository;
  private final MembershipRepository membershipRepository;

  public UserService(UserRepository userRepository, MembershipRepository membershipRepository) {
    this.userRepository = userRepository;
    this.membershipRepository = membershipRepository;
  }

  @Transactional(readOnly = true)
  public CurrentUserResponse getCurrentUser(UUID userId) {
    UserEntity user =
        userRepository
            .findById(userId)
            .orElseThrow(
                () ->
                    new IdentityException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found"));

    List<MembershipSummary> memberships =
        membershipRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
            .map(
                m ->
                    new MembershipSummary(
                        m.getId(),
                        m.getRestaurant().getId(),
                        m.getRestaurant().getName(),
                        m.getRestaurant().getSlug(),
                        m.getRole().getName()))
            .toList();

    return new CurrentUserResponse(
        user.getId(),
        user.getName(),
        user.getEmail(),
        user.getStatus(),
        user.getCreatedAt(),
        memberships);
  }
}
