package com.restaurantai.identity.repository;

import com.restaurantai.identity.domain.MembershipEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MembershipRepository extends JpaRepository<MembershipEntity, UUID> {

  @EntityGraph(attributePaths = {"restaurant", "role"})
  List<MembershipEntity> findByUserIdOrderByCreatedAtDesc(UUID userId);

  @EntityGraph(attributePaths = {"user", "role"})
  List<MembershipEntity> findByRestaurantIdOrderByCreatedAtAsc(UUID restaurantId);

  @EntityGraph(attributePaths = {"restaurant", "role"})
  Optional<MembershipEntity> findByRestaurantIdAndUserId(UUID restaurantId, UUID userId);

  boolean existsByRestaurantIdAndUserId(UUID restaurantId, UUID userId);
}
