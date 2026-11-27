package com.restaurantai.conversation.domain;

import com.restaurantai.contracts.ConversationStatus;
import com.restaurantai.conversation.exception.ConversationException;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class ConversationStateMachine {

  private static final Map<ConversationStatus, Set<ConversationStatus>> ALLOWED_TRANSITIONS;

  static {
    Map<ConversationStatus, Set<ConversationStatus>> transitions =
        new EnumMap<>(ConversationStatus.class);
    transitions.put(
        ConversationStatus.OPEN,
        EnumSet.of(
            ConversationStatus.AI_ACTIVE,
            ConversationStatus.WAITING_HUMAN,
            ConversationStatus.HUMAN_ACTIVE,
            ConversationStatus.CLOSED));
    transitions.put(
        ConversationStatus.AI_ACTIVE,
        EnumSet.of(
            ConversationStatus.WAITING_HUMAN,
            ConversationStatus.HUMAN_ACTIVE,
            ConversationStatus.CLOSED));
    transitions.put(
        ConversationStatus.WAITING_HUMAN,
        EnumSet.of(
            ConversationStatus.HUMAN_ACTIVE,
            ConversationStatus.AI_ACTIVE,
            ConversationStatus.CLOSED));
    transitions.put(
        ConversationStatus.HUMAN_ACTIVE,
        EnumSet.of(
            ConversationStatus.AI_ACTIVE,
            ConversationStatus.WAITING_HUMAN,
            ConversationStatus.CLOSED));
    transitions.put(ConversationStatus.CLOSED, EnumSet.noneOf(ConversationStatus.class));
    ALLOWED_TRANSITIONS = Map.copyOf(transitions);
  }

  public boolean canTransition(ConversationStatus current, ConversationStatus target) {
    if (current == null || target == null) {
      return false;
    }
    return ALLOWED_TRANSITIONS.getOrDefault(current, Set.of()).contains(target);
  }

  public void validateTransition(ConversationStatus current, ConversationStatus target) {
    if (current == ConversationStatus.CLOSED) {
      throw new ConversationException(
          HttpStatus.CONFLICT, "CONVERSATION_CLOSED", "Conversation is already closed");
    }
    if (!canTransition(current, target)) {
      throw new ConversationException(
          HttpStatus.CONFLICT,
          "INVALID_STATUS_TRANSITION",
          String.format("Invalid conversation status transition from %s to %s", current, target));
    }
  }
}
