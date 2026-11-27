package com.restaurantai.conversation.channel;

import com.restaurantai.contracts.ChannelType;
import com.restaurantai.conversation.domain.ConversationEntity;
import com.restaurantai.conversation.dto.ConversationDtos.MessageResponse;

public interface ChannelAdapter {

  ChannelType channel();

  default void ensureAvailable() {}

  void deliverMessage(ConversationEntity conversation, MessageResponse message);

  void notifyStatusChanged(ConversationEntity conversation);
}
