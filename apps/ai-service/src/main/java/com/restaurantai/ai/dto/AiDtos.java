package com.restaurantai.ai.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class AiDtos {

  private AiDtos() {}

  public record AiRespondRequest(
      @NotNull(message = "conversationId is required") UUID conversationId,
      @Size(max = 4000, message = "message must be at most 4000 characters") String message) {}

  public record ToolExecutionSummary(
      UUID id,
      UUID conversationId,
      String toolName,
      String status,
      Map<String, Object> input,
      Map<String, Object> result,
      Instant createdAt) {}

  public record AiRespondResponse(
      UUID conversationId,
      String replyContent,
      String provider,
      String model,
      String evaluationStatus,
      int inputTokens,
      int outputTokens,
      BigDecimal estimatedCost,
      List<ToolExecutionSummary> toolExecutions) {}

  public record PromptVersionResponse(
      UUID id, int version, String systemPrompt, boolean active, Instant createdAt) {}

  public record AiConfigurationResponse(
      UUID id,
      UUID restaurantId,
      String provider,
      String model,
      boolean enabled,
      int maxTokens,
      int dailyTokenBudget,
      PromptVersionResponse activePrompt,
      List<PromptVersionResponse> promptVersions,
      Instant createdAt,
      Instant updatedAt) {}

  public record UpdateAiConfigurationRequest(
      @Size(min = 2, max = 50) String provider,
      @Size(min = 2, max = 100) String model,
      Boolean enabled,
      @Min(64) @Max(8192) Integer maxTokens,
      @Min(1000) @Max(10000000) Integer dailyTokenBudget,
      @Size(min = 10, max = 8000) String systemPrompt) {}

  public record AiUsageEntryResponse(
      UUID id,
      UUID conversationId,
      int inputTokens,
      int outputTokens,
      BigDecimal estimatedCost,
      String evaluationStatus,
      Instant createdAt) {}

  public record AiUsageSummaryResponse(
      UUID restaurantId,
      int dailyTokenBudget,
      long tokensUsedToday,
      long totalInputTokens,
      long totalOutputTokens,
      BigDecimal totalEstimatedCost,
      long totalInteractions,
      List<AiUsageEntryResponse> recentUsage,
      List<ToolExecutionSummary> recentToolExecutions) {}

  public record AiToolMetadataResponse(
      String name, String description, Map<String, Object> parametersSchema) {}
}
