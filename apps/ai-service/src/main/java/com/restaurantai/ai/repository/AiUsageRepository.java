package com.restaurantai.ai.repository;

import com.restaurantai.ai.domain.AiUsageEntity;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AiUsageRepository extends JpaRepository<AiUsageEntity, UUID> {
  List<AiUsageEntity> findByRestaurantIdOrderByCreatedAtDesc(UUID restaurantId);

  @Query(
      "SELECT COALESCE(SUM(u.inputTokens + u.outputTokens), 0) "
          + "FROM AiUsageEntity u "
          + "WHERE u.restaurantId = :restaurantId AND u.createdAt >= :since")
  long sumTokensSince(@Param("restaurantId") UUID restaurantId, @Param("since") Instant since);
}
