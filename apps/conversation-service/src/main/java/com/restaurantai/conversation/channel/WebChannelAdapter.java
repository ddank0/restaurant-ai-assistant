package com.restaurantai.conversation.channel;

import com.restaurantai.contracts.ChannelType;
import com.restaurantai.conversation.domain.ConversationEntity;
import com.restaurantai.conversation.dto.ConversationDtos.ConversationRealtimeEvent;
import com.restaurantai.conversation.dto.ConversationDtos.MessageResponse;
import com.restaurantai.conversation.dto.ConversationDtos.RealtimeEventType;
import java.time.Instant;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

@Component
public class WebChannelAdapter implements ChannelAdapter {

  public static final String TOPIC_PREFIX = "/topic/conversations/";

  private final SimpMessagingTemplate messagingTemplate;

  public WebChannelAdapter(SimpMessagingTemplate messagingTemplate) {
    this.messagingTemplate = messagingTemplate;
  }

  @Override
  public ChannelType channel() {
    return ChannelType.WEB;
  }

  @Override
  public void deliverMessage(ConversationEntity conversation, MessageResponse message) {
    ConversationRealtimeEvent event =
        new ConversationRealtimeEvent(
            RealtimeEventType.MESSAGE_CREATED,
            conversation.getId(),
            conversation.getStatus(),
            conversation.getAssignedUserId(),
            message,
            Instant.now());
    messagingTemplate.convertAndSend(TOPIC_PREFIX + conversation.getId(), event);
  }

  @Override
  public void notifyStatusChanged(ConversationEntity conversation) {
    ConversationRealtimeEvent event =
        new ConversationRealtimeEvent(
            RealtimeEventType.STATUS_CHANGED,
            conversation.getId(),
            conversation.getStatus(),
            conversation.getAssignedUserId(),
            null,
            Instant.now());
    messagingTemplate.convertAndSend(TOPIC_PREFIX + conversation.getId(), event);
  }
}
