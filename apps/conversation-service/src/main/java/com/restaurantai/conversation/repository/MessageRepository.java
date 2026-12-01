package com.restaurantai.conversation.repository;

import com.restaurantai.conversation.domain.MessageEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MessageRepository extends JpaRepository<MessageEntity, UUID> {
  List<MessageEntity> findByConversationIdOrderByCreatedAtAsc(UUID conversationId);

  List<MessageEntity> findTop20ByConversationIdOrderByCreatedAtDesc(UUID conversationId);
}
