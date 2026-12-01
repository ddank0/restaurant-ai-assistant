package com.restaurantai.ai.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.restaurantai.ai.client.CatalogClient;
import com.restaurantai.ai.client.OrderClient;
import com.restaurantai.ai.client.OrderClient.CheckoutPayload;
import com.restaurantai.ai.client.OrderClient.CheckoutPayloadResponse;
import com.restaurantai.ai.domain.ConversationAiStateEntity;
import com.restaurantai.ai.repository.ConversationAiStateRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class CheckoutOrderToolTest {

  private OrderClient orderClient;
  private CatalogClient catalogClient;
  private ConversationAiStateRepository stateRepository;
  private CheckoutOrderTool tool;

  @BeforeEach
  void setUp() {
    orderClient = mock(OrderClient.class);
    catalogClient = mock(CatalogClient.class);
    stateRepository = mock(ConversationAiStateRepository.class);
    tool = new CheckoutOrderTool(orderClient, catalogClient, stateRepository);
  }

  @Test
  void shouldRejectWhenNoCalculatedCartStateExists() {
    UUID restaurantId = UUID.randomUUID();
    UUID conversationId = UUID.randomUUID();
    UUID customerId = UUID.randomUUID();

    when(stateRepository.findByConversationIdAndRestaurantId(conversationId, restaurantId))
        .thenReturn(Optional.empty());

    ToolExecutionContext ctx =
        new ToolExecutionContext(
            restaurantId, conversationId, customerId, "Confirmo o pedido no PIX", List.of());

    ToolExecutionOutcome outcome =
        tool.execute(Map.of("paymentMethod", "PIX", "deliveryType", "PICKUP"), ctx);

    assertThat(outcome.status()).isEqualTo(ToolExecutionOutcome.STATUS_REJECTED);
    assertThat(outcome.result()).containsEntry("rejected", true);
    verify(orderClient, never()).checkout(any(), any(), any());
  }

  @Test
  void shouldRejectWhenCustomerMessageHasNoExplicitConfirmation() {
    UUID restaurantId = UUID.randomUUID();
    UUID conversationId = UUID.randomUUID();
    UUID customerId = UUID.randomUUID();
    UUID cartId = UUID.randomUUID();

    ConversationAiStateEntity state =
        new ConversationAiStateEntity(
            conversationId, restaurantId, cartId, true, new BigDecimal("49.90"));

    when(stateRepository.findByConversationIdAndRestaurantId(conversationId, restaurantId))
        .thenReturn(Optional.of(state));

    ToolExecutionContext ctx =
        new ToolExecutionContext(
            restaurantId, conversationId, customerId, "Quero 1 Pizza Calabresa", List.of());

    ToolExecutionOutcome outcome =
        tool.execute(Map.of("paymentMethod", "PIX", "deliveryType", "PICKUP"), ctx);

    assertThat(outcome.status()).isEqualTo(ToolExecutionOutcome.STATUS_REJECTED);
    assertThat(outcome.result()).containsEntry("rejected", true);
    verify(orderClient, never()).checkout(any(), any(), any());
  }

  @Test
  void shouldExecuteIdempotentCheckoutWhenConfirmedAndClearPendingState() {
    UUID restaurantId = UUID.randomUUID();
    UUID conversationId = UUID.randomUUID();
    UUID customerId = UUID.randomUUID();
    UUID cartId = UUID.randomUUID();
    UUID orderId = UUID.randomUUID();

    ConversationAiStateEntity state =
        new ConversationAiStateEntity(
            conversationId, restaurantId, cartId, true, new BigDecimal("49.90"));

    when(stateRepository.findByConversationIdAndRestaurantId(conversationId, restaurantId))
        .thenReturn(Optional.of(state));

    String expectedIdempotencyKey = "ai-checkout-" + conversationId + "-" + cartId;
    CheckoutPayloadResponse orderResponse =
        new CheckoutPayloadResponse(
            orderId,
            restaurantId,
            customerId,
            conversationId,
            101,
            "PLACED",
            "PICKUP",
            new BigDecimal("49.90"),
            new BigDecimal("0.00"),
            new BigDecimal("49.90"),
            "PIX",
            "PENDING",
            null,
            null,
            expectedIdempotencyKey,
            List.of(),
            Instant.now());

    when(orderClient.checkout(eq(cartId), eq(expectedIdempotencyKey), any(CheckoutPayload.class)))
        .thenReturn(orderResponse);

    ToolExecutionContext ctx =
        new ToolExecutionContext(
            restaurantId,
            conversationId,
            customerId,
            "Confirmo o pedido no PIX para retirada",
            List.of());

    ToolExecutionOutcome outcome =
        tool.execute(Map.of("paymentMethod", "PIX", "deliveryType", "PICKUP"), ctx);

    assertThat(outcome.status()).isEqualTo(ToolExecutionOutcome.STATUS_SUCCESS);
    assertThat(outcome.result()).containsEntry("orderId", orderId.toString());
    assertThat(outcome.result()).containsEntry("orderNumber", 101);
    assertThat(outcome.result()).containsEntry("status", "PLACED");
    assertThat(outcome.result()).containsEntry("total", new BigDecimal("49.90"));

    ArgumentCaptor<ConversationAiStateEntity> stateCaptor =
        ArgumentCaptor.forClass(ConversationAiStateEntity.class);
    verify(stateRepository).save(stateCaptor.capture());
    assertThat(stateCaptor.getValue().getActiveCartId()).isNull();
    assertThat(stateCaptor.getValue().isAwaitingCheckoutConfirmation()).isFalse();
  }
}
