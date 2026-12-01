package com.restaurantai.ai.repository;

import com.restaurantai.ai.domain.ToolExecutionEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ToolExecutionRepository extends JpaRepository<ToolExecutionEntity, UUID> {
  List<ToolExecutionEntity> findByRestaurantIdOrderByCreatedAtDesc(UUID restaurantId);

  List<ToolExecutionEntity> findTop20ByRestaurantIdOrderByCreatedAtDesc(UUID restaurantId);
}
