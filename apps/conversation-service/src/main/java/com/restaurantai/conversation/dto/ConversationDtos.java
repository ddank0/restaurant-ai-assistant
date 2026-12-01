package com.restaurantai.conversation.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.restaurantai.contracts.ChannelType;
import com.restaurantai.contracts.ConversationStatus;
import com.restaurantai.conversation.domain.MessageSender;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ConversationDtos {

  private ConversationDtos() {}

  public record CreateCustomerInput(
      @Size(max = 150) String name,
      @Size(max = 30) String phone,
      @Email @Size(max = 255) String email) {}

  public record CreateConversationRequest(
      @NotBlank @Size(max = 120) String restaurantSlug,
      ChannelType channel,
      @Valid CreateCustomerInput customer) {}

  public record CustomerSummaryResponse(
      UUID id,
      UUID restaurantId,
      String name,
      String phone,
      String email,
      Instant createdAt) {}

  public record CreateConversationResponse(
      UUID id,
      UUID restaurantId,
      String restaurantName,
      ChannelType channel,
      ConversationStatus status,
      String sessionToken,
      CustomerSummaryResponse customer,
      Instant createdAt) {}

  public record ConversationSummaryResponse(
      UUID id,
      UUID restaurantId,
      CustomerSummaryResponse customer,
      ChannelType channel,
      ConversationStatus status,
      UUID assignedUserId,
      Instant createdAt,
      Instant updatedAt,
      Instant closedAt) {}

  public record SendMessageRequest(
      @NotBlank @Size(max = 4000) String content, Map<String, Object> metadata) {}

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record MessageResponse(
      UUID id,
      UUID conversationId,
      MessageSender sender,
      String content,
      Map<String, Object> metadata,
      Instant createdAt) {}

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record SendMessageAckResponse(
      UUID messageId,
      UUID conversationId,
      String status,
      MessageSender sender,
      String content,
      Instant createdAt) {}

  public record HandoffRequest(@Size(max = 500) String reason) {}

  public record AssignConversationRequest(UUID userId) {}

  public record UpdateConversationStatusRequest(@NotNull ConversationStatus status) {}

  public record CreateCustomerAddressRequest(
      @NotBlank @Size(max = 200) String street,
      @NotBlank @Size(max = 30) String number,
      @Size(max = 120) String complement,
      @Size(max = 120) String district,
      @NotBlank @Size(max = 120) String city,
      @NotBlank @Size(max = 50) String state,
      @NotBlank @Size(max = 20) String postalCode) {}

  public record CustomerAddressResponse(
      UUID id,
      UUID customerId,
      String street,
      String number,
      String complement,
      String district,
      String city,
      String state,
      String postalCode) {}

  public record CustomerDetailResponse(
      UUID id,
      UUID restaurantId,
      String name,
      String phone,
      String email,
      List<CustomerAddressResponse> addresses,
      Instant createdAt,
      Instant updatedAt) {}

  public enum RealtimeEventType {
    MESSAGE_CREATED,
    STATUS_CHANGED
  }

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record ConversationRealtimeEvent(
      RealtimeEventType type,
      UUID conversationId,
      ConversationStatus status,
      UUID assignedUserId,
      MessageResponse message,
      Instant occurredAt) {}

  public record InternalConversationContextResponse(
      UUID conversationId,
      UUID restaurantId,
      UUID customerId,
      ConversationStatus status,
      List<CustomerAddressResponse> customerAddresses,
      List<MessageResponse> recentMessages) {}
}
