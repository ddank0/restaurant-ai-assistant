package com.restaurantai.ai.repository;

import com.restaurantai.ai.domain.PromptVersionEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PromptVersionRepository extends JpaRepository<PromptVersionEntity, UUID> {
  List<PromptVersionEntity> findByConfigurationIdOrderByVersionDesc(UUID configurationId);

  Optional<PromptVersionEntity> findFirstByConfigurationIdAndActiveTrueOrderByVersionDesc(
      UUID configurationId);
}
