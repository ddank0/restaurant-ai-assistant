package com.restaurantai.identity.repository;

import com.restaurantai.identity.domain.RestaurantEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RestaurantRepository extends JpaRepository<RestaurantEntity, UUID> {
  boolean existsBySlugIgnoreCase(String slug);

  Optional<RestaurantEntity> findBySlugIgnoreCase(String slug);
}
