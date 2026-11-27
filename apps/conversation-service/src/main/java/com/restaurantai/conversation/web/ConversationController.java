package com.restaurantai.conversation.web;

import com.restaurantai.contracts.ConversationStatus;
import com.restaurantai.contracts.HttpHeadersConstants;
import com.restaurantai.conversation.dto.ConversationDtos.AssignConversationRequest;
import com.restaurantai.conversation.dto.ConversationDtos.ConversationSummaryResponse;
import com.restaurantai.conversation.dto.ConversationDtos.CreateConversationRequest;
import com.restaurantai.conversation.dto.ConversationDtos.CreateConversationResponse;
import com.restaurantai.conversation.dto.ConversationDtos.CreateCustomerAddressRequest;
import com.restaurantai.conversation.dto.ConversationDtos.CustomerAddressResponse;
import com.restaurantai.conversation.dto.ConversationDtos.HandoffRequest;
import com.restaurantai.conversation.dto.ConversationDtos.MessageResponse;
import com.restaurantai.conversation.dto.ConversationDtos.SendMessageAckResponse;
import com.restaurantai.conversation.dto.ConversationDtos.SendMessageRequest;
import com.restaurantai.conversation.dto.ConversationDtos.UpdateConversationStatusRequest;
import com.restaurantai.conversation.security.AuthenticatedCaller;
import com.restaurantai.conversation.service.ConversationService;
import com.restaurantai.conversation.service.ConversationService.SendMessageResult;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/conversations")
public class ConversationController {

  private final ConversationService conversationService;

  public ConversationController(ConversationService conversationService) {
    this.conversationService = conversationService;
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public CreateConversationResponse create(@Valid @RequestBody CreateConversationRequest request) {
    return conversationService.createConversation(request);
  }

  @GetMapping
  public List<ConversationSummaryResponse> list(
      @RequestHeader(name = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller,
      @RequestParam(required = false) ConversationStatus status) {
    return conversationService.listConversations(tenantId, caller, status);
  }

  @GetMapping("/{id}")
  public ConversationSummaryResponse getById(
      @PathVariable UUID id,
      @RequestHeader(name = HttpHeadersConstants.CONVERSATION_TOKEN, required = false)
          String conversationToken,
      @RequestHeader(name = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller) {
    return conversationService.getConversation(id, conversationToken, tenantId, caller);
  }

  @GetMapping("/{id}/messages")
  public List<MessageResponse> listMessages(
      @PathVariable UUID id,
      @RequestHeader(name = HttpHeadersConstants.CONVERSATION_TOKEN, required = false)
          String conversationToken,
      @RequestHeader(name = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller) {
    return conversationService.listMessages(id, conversationToken, tenantId, caller);
  }

  @PostMapping("/{id}/messages")
  public ResponseEntity<SendMessageAckResponse> sendMessage(
      @PathVariable UUID id,
      @RequestHeader(name = HttpHeadersConstants.CONVERSATION_TOKEN, required = false)
          String conversationToken,
      @RequestHeader(name = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller,
      @Valid @RequestBody SendMessageRequest request) {
    SendMessageResult result =
        conversationService.sendMessage(id, conversationToken, tenantId, caller, request);
    return ResponseEntity.status(result.httpStatus()).body(result.body());
  }

  @PostMapping("/{id}/handoff")
  public ConversationSummaryResponse handoff(
      @PathVariable UUID id,
      @RequestHeader(name = HttpHeadersConstants.CONVERSATION_TOKEN, required = false)
          String conversationToken,
      @RequestHeader(name = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller,
      @Valid @RequestBody(required = false) HandoffRequest request) {
    return conversationService.requestHandoff(id, conversationToken, tenantId, caller, request);
  }

  @PostMapping("/{id}/assign")
  public ConversationSummaryResponse assign(
      @PathVariable UUID id,
      @RequestHeader(name = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller,
      @Valid @RequestBody(required = false) AssignConversationRequest request) {
    return conversationService.assignConversation(id, tenantId, caller, request);
  }

  @PatchMapping("/{id}/status")
  public ConversationSummaryResponse updateStatus(
      @PathVariable UUID id,
      @RequestHeader(name = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller,
      @Valid @RequestBody UpdateConversationStatusRequest request) {
    return conversationService.updateStatus(id, tenantId, caller, request);
  }

  @PostMapping("/{id}/addresses")
  @ResponseStatus(HttpStatus.CREATED)
  public CustomerAddressResponse addAddress(
      @PathVariable UUID id,
      @RequestHeader(name = HttpHeadersConstants.CONVERSATION_TOKEN, required = false)
          String conversationToken,
      @RequestHeader(name = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller,
      @Valid @RequestBody CreateCustomerAddressRequest request) {
    return conversationService.addCustomerAddress(
        id, conversationToken, tenantId, caller, request);
  }

  @GetMapping("/{id}/addresses")
  public List<CustomerAddressResponse> listAddresses(
      @PathVariable UUID id,
      @RequestHeader(name = HttpHeadersConstants.CONVERSATION_TOKEN, required = false)
          String conversationToken,
      @RequestHeader(name = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller) {
    return conversationService.listCustomerAddresses(id, conversationToken, tenantId, caller);
  }
}
