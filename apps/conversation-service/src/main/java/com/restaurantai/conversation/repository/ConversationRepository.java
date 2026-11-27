package com.restaurantai.conversation.repository;

import com.restaurantai.contracts.ConversationStatus;
import com.restaurantai.conversation.domain.ConversationEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConversationRepository extends JpaRepository<ConversationEntity, UUID> {
  List<ConversationEntity> findByRestaurantIdOrderByUpdatedAtDesc(UUID restaurantId);

  List<ConversationEntity> findByRestaurantIdAndStatusOrderByUpdatedAtDesc(
      UUID restaurantId, ConversationStatus status);

  Optional<ConversationEntity> findByIdAndRestaurantId(UUID id, UUID restaurantId);
}
