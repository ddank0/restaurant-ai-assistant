package com.restaurantai.ai.tool;

import com.restaurantai.ai.client.ConversationContextClient.CustomerAddressDto;
import java.util.List;
import java.util.UUID;

public record ToolExecutionContext(
    UUID restaurantId,
    UUID conversationId,
    UUID customerId,
    String latestCustomerMessage,
    List<CustomerAddressDto> addresses) {

  public ToolExecutionContext {
    addresses = addresses != null ? List.copyOf(addresses) : List.of();
  }
}
