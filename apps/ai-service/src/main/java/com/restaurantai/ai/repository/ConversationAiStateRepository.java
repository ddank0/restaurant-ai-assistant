package com.restaurantai.ai.repository;

import com.restaurantai.ai.domain.ConversationAiStateEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConversationAiStateRepository
    extends JpaRepository<ConversationAiStateEntity, UUID> {
  Optional<ConversationAiStateEntity> findByConversationIdAndRestaurantId(
      UUID conversationId, UUID restaurantId);
}
