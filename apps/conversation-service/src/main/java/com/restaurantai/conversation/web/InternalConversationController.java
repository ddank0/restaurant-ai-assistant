package com.restaurantai.conversation.web;

import com.restaurantai.contracts.HttpHeadersConstants;
import com.restaurantai.conversation.dto.ConversationDtos.InternalConversationContextResponse;
import com.restaurantai.conversation.security.InternalServiceKeyGuard;
import com.restaurantai.conversation.service.ConversationService;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/v1/restaurants/{restaurantId}/conversations")
public class InternalConversationController {

  private final InternalServiceKeyGuard internalServiceKeyGuard;
  private final ConversationService conversationService;

  public InternalConversationController(
      InternalServiceKeyGuard internalServiceKeyGuard, ConversationService conversationService) {
    this.internalServiceKeyGuard = internalServiceKeyGuard;
    this.conversationService = conversationService;
  }

  @GetMapping("/{conversationId}/context")
  public InternalConversationContextResponse getConversationContext(
      @PathVariable UUID restaurantId,
      @PathVariable UUID conversationId,
      @RequestHeader(name = HttpHeadersConstants.INTERNAL_SERVICE_KEY, required = false)
          String internalServiceKey) {
    internalServiceKeyGuard.requireValidKey(internalServiceKey);
    return conversationService.getInternalConversationContext(restaurantId, conversationId);
  }
}
