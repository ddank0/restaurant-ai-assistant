package com.restaurantai.conversation.repository;

import com.restaurantai.conversation.domain.ConversationAssignmentEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConversationAssignmentRepository
    extends JpaRepository<ConversationAssignmentEntity, UUID> {
  List<ConversationAssignmentEntity> findByConversationIdAndEndedAtIsNull(UUID conversationId);
}
