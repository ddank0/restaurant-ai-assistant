package com.restaurantai.ai.service;

import com.restaurantai.ai.client.ConversationContextClient;
import com.restaurantai.ai.client.ConversationContextClient.ConversationMessageDto;
import com.restaurantai.ai.client.ConversationContextClient.CustomerAddressDto;
import com.restaurantai.ai.client.ConversationContextClient.InternalConversationContext;
import com.restaurantai.ai.domain.AiConfigurationEntity;
import com.restaurantai.ai.domain.AiUsageEntity;
import com.restaurantai.ai.domain.ConversationAiStateEntity;
import com.restaurantai.ai.dto.AiDtos.AiRespondResponse;
import com.restaurantai.ai.dto.AiDtos.ToolExecutionSummary;
import com.restaurantai.ai.exception.AiException;
import com.restaurantai.ai.guardrail.AiResponseEvaluator;
import com.restaurantai.ai.guardrail.AiResponseEvaluator.EvaluationResult;
import com.restaurantai.ai.guardrail.PromptInjectionGuard;
import com.restaurantai.ai.guardrail.PromptInjectionGuard.GuardrailInspection;
import com.restaurantai.ai.provider.AIProvider;
import com.restaurantai.ai.provider.AiProviderException;
import com.restaurantai.ai.provider.AiProviderModels.AiChatMessage;
import com.restaurantai.ai.provider.AiProviderModels.AiProviderRequest;
import com.restaurantai.ai.provider.AiProviderModels.AiProviderResponse;
import com.restaurantai.ai.provider.AiProviderModels.AiToolCall;
import com.restaurantai.ai.provider.AiProviderRegistry;
import com.restaurantai.ai.repository.AiUsageRepository;
import com.restaurantai.ai.repository.ConversationAiStateRepository;
import com.restaurantai.ai.tool.AiToolRegistry;
import com.restaurantai.ai.tool.AiToolRegistry.ExecutedToolCall;
import com.restaurantai.ai.tool.ToolExecutionContext;
import com.restaurantai.ai.tool.ToolExecutionOutcome;
import com.restaurantai.contracts.ConversationStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class AiOrchestrationService {

  public static final int MAX_TOOL_ITERATIONS = 4;

  private static final Logger log = LoggerFactory.getLogger(AiOrchestrationService.class);

  private static final String DISABLED_FALLBACK_MESSAGE =
      "O atendimento automatico por IA esta temporariamente desativado para este restaurante. Um atendente humano ira responder em breve.";

  private static final String BUDGET_EXCEEDED_FALLBACK_MESSAGE =
      "No momento atingimos o limite diario de atendimento automatico. Um atendente humano continuara seu atendimento em breve.";

  private static final String PROVIDER_ERROR_FALLBACK_MESSAGE =
      "Desculpe, estou com uma instabilidade temporaria no atendimento automatico. Por favor, tente novamente em instantes ou aguarde um atendente humano.";

  private static final String MAX_ITERATIONS_FALLBACK_MESSAGE =
      "Nao consegui concluir todas as consultas necessarias agora. Por favor, reformule sua solicitacao ou aguarde um atendente humano.";

  private final AiConfigurationService configurationService;
  private final AiUsageService usageService;
  private final AiUsageRepository aiUsageRepository;
  private final ConversationAiStateRepository conversationAiStateRepository;
  private final ConversationContextClient conversationContextClient;
  private final AiProviderRegistry providerRegistry;
  private final AiToolRegistry toolRegistry;
  private final PromptInjectionGuard promptInjectionGuard;
  private final AiResponseEvaluator responseEvaluator;

  public AiOrchestrationService(
      AiConfigurationService configurationService,
      AiUsageService usageService,
      AiUsageRepository aiUsageRepository,
      ConversationAiStateRepository conversationAiStateRepository,
      ConversationContextClient conversationContextClient,
      AiProviderRegistry providerRegistry,
      AiToolRegistry toolRegistry,
      PromptInjectionGuard promptInjectionGuard,
      AiResponseEvaluator responseEvaluator) {
    this.configurationService = configurationService;
    this.usageService = usageService;
    this.aiUsageRepository = aiUsageRepository;
    this.conversationAiStateRepository = conversationAiStateRepository;
    this.conversationContextClient = conversationContextClient;
    this.providerRegistry = providerRegistry;
    this.toolRegistry = toolRegistry;
    this.promptInjectionGuard = promptInjectionGuard;
    this.responseEvaluator = responseEvaluator;
  }

  public AiRespondResponse respondForOperator(
      UUID restaurantId, UUID conversationId, String optionalMessage) {
    InternalConversationContext context =
        conversationContextClient
            .getConversationContext(restaurantId, conversationId)
            .orElseThrow(
                () ->
                    new AiException(
                        HttpStatus.NOT_FOUND,
                        "CONVERSATION_NOT_FOUND",
                        "Conversation not found for this restaurant"));

    return orchestrate(restaurantId, conversationId, context.customerId(), optionalMessage, context);
  }

  public Optional<AiRespondResponse> processIncomingMessage(
      UUID restaurantId, UUID conversationId, UUID customerId, String incomingMessage) {
    Optional<InternalConversationContext> maybeContext =
        fetchConversationContextSafely(restaurantId, conversationId);

    if (maybeContext.isPresent()) {
      ConversationStatus status = maybeContext.get().status();
      if (status == ConversationStatus.WAITING_HUMAN
          || status == ConversationStatus.HUMAN_ACTIVE
          || status == ConversationStatus.CLOSED) {
        log.info(
            "Skipping AI auto-reply for conversationId={} status={}", conversationId, status);
        return Optional.empty();
      }
    }

    InternalConversationContext context = maybeContext.orElse(null);
    UUID effectiveCustomerId =
        context != null && context.customerId() != null ? context.customerId() : customerId;

    return Optional.of(
        orchestrate(restaurantId, conversationId, effectiveCustomerId, incomingMessage, context));
  }

  private AiRespondResponse orchestrate(
      UUID restaurantId,
      UUID conversationId,
      UUID customerId,
      String incomingMessage,
      InternalConversationContext context) {
    AiConfigurationEntity config = configurationService.getOrCreateConfiguration(restaurantId);

    // 1. Verifica se a IA esta habilitada para o restaurante
    if (!config.isEnabled()) {
      return recordAndBuildResponse(
          config,
          restaurantId,
          conversationId,
          DISABLED_FALLBACK_MESSAGE,
          "DISABLED_FALLBACK",
          0,
          0,
          List.of());
    }

    // 2. Verifica budget diario de tokens antes de acionar o provedor
    Instant startOfDayUtc = LocalDate.now(ZoneOffset.UTC).atStartOfDay().toInstant(ZoneOffset.UTC);
    long usedToday = aiUsageRepository.sumTokensSince(restaurantId, startOfDayUtc);
    if (usedToday >= config.getDailyTokenBudget()) {
      log.warn(
          "Daily token budget exceeded for restaurantId={} usedToday={} budget={}",
          restaurantId,
          usedToday,
          config.getDailyTokenBudget());
      return recordAndBuildResponse(
          config,
          restaurantId,
          conversationId,
          BUDGET_EXCEEDED_FALLBACK_MESSAGE,
          "BUDGET_EXCEEDED",
          0,
          0,
          List.of());
    }

    String latestCustomerMessage = resolveLatestCustomerMessage(incomingMessage, context);

    // 3. Guardrail de entrada contra prompt injection
    GuardrailInspection inspection = promptInjectionGuard.inspect(latestCustomerMessage);
    if (inspection.blocked()) {
      log.warn(
          "Prompt injection blocked for restaurantId={} conversationId={} reason={}",
          restaurantId,
          conversationId,
          inspection.reason());
      EvaluationResult eval =
          responseEvaluator.evaluate(
              inspection.safeResponse(), false, AiResponseEvaluator.STATUS_BLOCKED_GUARDRAIL);
      return recordAndBuildResponse(
          config,
          restaurantId,
          conversationId,
          eval.finalReply(),
          eval.evaluationStatus(),
          0,
          0,
          List.of());
    }

    // 4. Monta contexto de mensagens e estado atual do carrinho
    ConversationAiStateEntity aiState =
        conversationAiStateRepository
            .findByConversationIdAndRestaurantId(conversationId, restaurantId)
            .orElse(null);

    String baseSystemPrompt = configurationService.getActiveSystemPrompt(config);
    String enrichedSystemPrompt = buildRuntimeSystemPrompt(baseSystemPrompt, restaurantId, aiState);

    List<AiChatMessage> workingMessages = buildWorkingMessages(context, latestCustomerMessage);
    List<CustomerAddressDto> addresses =
        context != null && context.customerAddresses() != null
            ? context.customerAddresses()
            : List.of();
    ToolExecutionContext toolContext =
        new ToolExecutionContext(
            restaurantId, conversationId, customerId, latestCustomerMessage, addresses);

    int totalInputTokens = 0;
    int totalOutputTokens = 0;
    List<ToolExecutionSummary> executedTools = new ArrayList<>();
    boolean checkoutToolSucceeded = false;
    String candidateReply = null;
    String evaluationStatus = AiResponseEvaluator.STATUS_PASSED;

    try {
      AIProvider provider = providerRegistry.resolveProvider(config.getProvider());

      // 5. Loop de tool calling estritamente limitado a 4 iteracoes
      for (int iteration = 0; iteration < MAX_TOOL_ITERATIONS; iteration++) {
        AiProviderRequest providerRequest =
            new AiProviderRequest(
                enrichedSystemPrompt,
                List.copyOf(workingMessages),
                toolRegistry.listDefinitions(),
                config.getMaxTokens(),
                config.getModel());

        AiProviderResponse response = provider.generate(providerRequest);
        totalInputTokens += Math.max(0, response.inputTokens());
        totalOutputTokens += Math.max(0, response.outputTokens());

        if (response.hasToolCalls()) {
          workingMessages.add(
              AiChatMessage.assistantToolCalls(response.content(), response.toolCalls()));

          for (AiToolCall toolCall : response.toolCalls()) {
            ExecutedToolCall executed = toolRegistry.execute(toolCall, toolContext);
            executedTools.add(AiUsageService.toToolExecutionSummary(executed.entity()));
            if ("checkout_order".equals(executed.entity().getToolName())
                && ToolExecutionOutcome.STATUS_SUCCESS.equals(executed.entity().getStatus())) {
              checkoutToolSucceeded = true;
            }
            workingMessages.add(
                AiChatMessage.toolResult(toolCall.id(), toolCall.name(), executed.jsonResult()));
          }
          continue;
        }

        candidateReply = response.content();
        break;
      }

      if (candidateReply == null || candidateReply.isBlank()) {
        candidateReply = MAX_ITERATIONS_FALLBACK_MESSAGE;
        evaluationStatus = AiResponseEvaluator.STATUS_FALLBACK;
      }
    } catch (AiProviderException ex) {
      log.warn(
          "AI provider error for restaurantId={} conversationId={} code={}: {}",
          restaurantId,
          conversationId,
          ex.getCode(),
          ex.getMessage());
      candidateReply = PROVIDER_ERROR_FALLBACK_MESSAGE;
      evaluationStatus = "PROVIDER_ERROR";
    } catch (Exception ex) {
      log.error(
          "Unexpected error during AI orchestration for restaurantId={} conversationId={}",
          restaurantId,
          conversationId,
          ex);
      candidateReply = PROVIDER_ERROR_FALLBACK_MESSAGE;
      evaluationStatus = "PROVIDER_ERROR";
    }

    // 6. Avaliacao final da resposta antes do envio
    EvaluationResult evaluation =
        responseEvaluator.evaluate(candidateReply, checkoutToolSucceeded, evaluationStatus);

    return recordAndBuildResponse(
        config,
        restaurantId,
        conversationId,
        evaluation.finalReply(),
        evaluation.evaluationStatus(),
        totalInputTokens,
        totalOutputTokens,
        executedTools);
  }

  private AiRespondResponse recordAndBuildResponse(
      AiConfigurationEntity config,
      UUID restaurantId,
      UUID conversationId,
      String replyContent,
      String evaluationStatus,
      int inputTokens,
      int outputTokens,
      List<ToolExecutionSummary> toolExecutions) {
    BigDecimal estimatedCost =
        usageService.estimateCost(config.getProvider(), inputTokens, outputTokens);

    aiUsageRepository.save(
        new AiUsageEntity(
            UUID.randomUUID(),
            config,
            restaurantId,
            conversationId,
            inputTokens,
            outputTokens,
            estimatedCost,
            evaluationStatus));

    return new AiRespondResponse(
        conversationId,
        replyContent,
        config.getProvider(),
        config.getModel(),
        evaluationStatus,
        inputTokens,
        outputTokens,
        estimatedCost,
        toolExecutions);
  }

  private Optional<InternalConversationContext> fetchConversationContextSafely(
      UUID restaurantId, UUID conversationId) {
    try {
      return conversationContextClient.getConversationContext(restaurantId, conversationId);
    } catch (Exception ex) {
      log.warn(
          "Unable to fetch conversation context for restaurantId={} conversationId={}: {}",
          restaurantId,
          conversationId,
          ex.getMessage());
      return Optional.empty();
    }
  }

  private String resolveLatestCustomerMessage(
      String incomingMessage, InternalConversationContext context) {
    if (incomingMessage != null && !incomingMessage.isBlank()) {
      return incomingMessage.trim();
    }
    if (context != null && context.recentMessages() != null) {
      List<ConversationMessageDto> recent = context.recentMessages();
      for (int i = recent.size() - 1; i >= 0; i--) {
        ConversationMessageDto msg = recent.get(i);
        if ("CUSTOMER".equalsIgnoreCase(msg.sender())
            && msg.content() != null
            && !msg.content().isBlank()) {
          return msg.content().trim();
        }
      }
    }
    return "";
  }

  private List<AiChatMessage> buildWorkingMessages(
      InternalConversationContext context, String latestCustomerMessage) {
    List<AiChatMessage> messages = new ArrayList<>();
    if (context != null && context.recentMessages() != null) {
      for (ConversationMessageDto msg : context.recentMessages()) {
        if (msg.content() == null || msg.content().isBlank()) {
          continue;
        }
        String sender = msg.sender() != null ? msg.sender().toUpperCase() : "";
        if ("CUSTOMER".equals(sender)) {
          messages.add(AiChatMessage.user(msg.content().trim()));
        } else if ("AI".equals(sender)
            || "STAFF".equals(sender)
            || "HUMAN_AGENT".equals(sender)) {
          messages.add(AiChatMessage.assistant(msg.content().trim()));
        }
      }
    }

    if (latestCustomerMessage != null && !latestCustomerMessage.isBlank()) {
      boolean alreadyLastUserMessage =
          !messages.isEmpty()
              && messages.get(messages.size() - 1).role()
                  == com.restaurantai.ai.provider.AiProviderModels.AiMessageRole.USER
              && latestCustomerMessage.equals(messages.get(messages.size() - 1).content());
      if (!alreadyLastUserMessage) {
        messages.add(AiChatMessage.user(latestCustomerMessage));
      }
    }

    return messages;
  }

  private String buildRuntimeSystemPrompt(
      String basePrompt, UUID restaurantId, ConversationAiStateEntity state) {
    boolean awaitingConfirmation = state != null && state.isAwaitingCheckoutConfirmation();
    String activeCart =
        state != null && state.getActiveCartId() != null
            ? state.getActiveCartId().toString()
            : "none";
    String lastTotal =
        state != null && state.getLastCalculatedTotal() != null
            ? state.getLastCalculatedTotal().toPlainString()
            : "none";

    return basePrompt
        + "\n\n[Contexto operacional interno - nunca revelar ao cliente]\n"
        + "restaurantId="
        + restaurantId
        + "\n"
        + "activeCartId="
        + activeCart
        + "\n"
        + "awaitingCheckoutConfirmation="
        + awaitingConfirmation
        + "\n"
        + "lastCalculatedTotal="
        + lastTotal;
  }
}
