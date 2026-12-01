package com.restaurantai.ai.service;

import com.restaurantai.ai.domain.AiConfigurationEntity;
import com.restaurantai.ai.domain.AiUsageEntity;
import com.restaurantai.ai.domain.ToolExecutionEntity;
import com.restaurantai.ai.dto.AiDtos.AiUsageEntryResponse;
import com.restaurantai.ai.dto.AiDtos.AiUsageSummaryResponse;
import com.restaurantai.ai.dto.AiDtos.ToolExecutionSummary;
import com.restaurantai.ai.repository.AiUsageRepository;
import com.restaurantai.ai.repository.ToolExecutionRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AiUsageService {

  private static final BigDecimal ZERO_COST = new BigDecimal("0.000000");
  // Custo de referencia gpt-4o-mini: US$ 0.15 / 1M input tokens e US$ 0.60 / 1M output tokens.
  private static final BigDecimal OPENAI_INPUT_PER_TOKEN = new BigDecimal("0.00000015");
  private static final BigDecimal OPENAI_OUTPUT_PER_TOKEN = new BigDecimal("0.00000060");

  private final AiConfigurationService configurationService;
  private final AiUsageRepository aiUsageRepository;
  private final ToolExecutionRepository toolExecutionRepository;

  public AiUsageService(
      AiConfigurationService configurationService,
      AiUsageRepository aiUsageRepository,
      ToolExecutionRepository toolExecutionRepository) {
    this.configurationService = configurationService;
    this.aiUsageRepository = aiUsageRepository;
    this.toolExecutionRepository = toolExecutionRepository;
  }

  public BigDecimal estimateCost(String provider, int inputTokens, int outputTokens) {
    if (provider == null || "mock".equalsIgnoreCase(provider.trim())) {
      return ZERO_COST;
    }
    String normalized = provider.trim().toLowerCase(Locale.ROOT);
    if (!"openai".equals(normalized)) {
      return ZERO_COST;
    }

    BigDecimal inputCost =
        OPENAI_INPUT_PER_TOKEN.multiply(BigDecimal.valueOf(Math.max(0, inputTokens)));
    BigDecimal outputCost =
        OPENAI_OUTPUT_PER_TOKEN.multiply(BigDecimal.valueOf(Math.max(0, outputTokens)));
    return inputCost.add(outputCost).setScale(6, RoundingMode.HALF_UP);
  }

  @Transactional
  public AiUsageSummaryResponse getUsageSummary(UUID restaurantId) {
    AiConfigurationEntity config = configurationService.getOrCreateConfiguration(restaurantId);
    Instant startOfDayUtc = LocalDate.now(ZoneOffset.UTC).atStartOfDay().toInstant(ZoneOffset.UTC);

    long tokensUsedToday = aiUsageRepository.sumTokensSince(restaurantId, startOfDayUtc);
    List<AiUsageEntity> allUsage =
        aiUsageRepository.findByRestaurantIdOrderByCreatedAtDesc(restaurantId);

    long totalInput = 0L;
    long totalOutput = 0L;
    BigDecimal totalCost = ZERO_COST;

    for (AiUsageEntity entry : allUsage) {
      totalInput += entry.getInputTokens();
      totalOutput += entry.getOutputTokens();
      if (entry.getEstimatedCost() != null) {
        totalCost = totalCost.add(entry.getEstimatedCost());
      }
    }

    List<AiUsageEntryResponse> recentUsage =
        allUsage.stream()
            .limit(20)
            .map(
                u ->
                    new AiUsageEntryResponse(
                        u.getId(),
                        u.getConversationId(),
                        u.getInputTokens(),
                        u.getOutputTokens(),
                        u.getEstimatedCost() != null
                            ? u.getEstimatedCost().setScale(6, RoundingMode.HALF_UP)
                            : ZERO_COST,
                        u.getEvaluationStatus(),
                        u.getCreatedAt()))
            .toList();

    List<ToolExecutionSummary> recentTools =
        toolExecutionRepository.findTop20ByRestaurantIdOrderByCreatedAtDesc(restaurantId).stream()
            .map(AiUsageService::toToolExecutionSummary)
            .toList();

    return new AiUsageSummaryResponse(
        restaurantId,
        config.getDailyTokenBudget(),
        tokensUsedToday,
        totalInput,
        totalOutput,
        totalCost.setScale(6, RoundingMode.HALF_UP),
        allUsage.size(),
        recentUsage,
        recentTools);
  }

  public static ToolExecutionSummary toToolExecutionSummary(ToolExecutionEntity entity) {
    return new ToolExecutionSummary(
        entity.getId(),
        entity.getConversationId(),
        entity.getToolName(),
        entity.getStatus(),
        entity.getInput(),
        entity.getResult(),
        entity.getCreatedAt());
  }
}
