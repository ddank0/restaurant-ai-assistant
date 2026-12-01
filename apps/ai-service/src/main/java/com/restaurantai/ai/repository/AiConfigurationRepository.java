package com.restaurantai.ai.repository;

import com.restaurantai.ai.domain.AiConfigurationEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AiConfigurationRepository extends JpaRepository<AiConfigurationEntity, UUID> {
  Optional<AiConfigurationEntity> findByRestaurantId(UUID restaurantId);
}
