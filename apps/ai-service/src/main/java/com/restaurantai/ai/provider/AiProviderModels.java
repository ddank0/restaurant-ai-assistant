package com.restaurantai.ai.provider;

import java.util.List;
import java.util.Map;

public final class AiProviderModels {

  private AiProviderModels() {}

  public enum AiMessageRole {
    SYSTEM,
    USER,
    ASSISTANT,
    TOOL
  }

  public record AiToolDefinition(
      String name, String description, Map<String, Object> parametersSchema) {}

  public record AiToolCall(String id, String name, Map<String, Object> arguments) {}

  public record AiChatMessage(
      AiMessageRole role,
      String content,
      String toolCallId,
      String toolName,
      List<AiToolCall> toolCalls) {

    public static AiChatMessage user(String content) {
      return new AiChatMessage(AiMessageRole.USER, content, null, null, List.of());
    }

    public static AiChatMessage assistant(String content) {
      return new AiChatMessage(AiMessageRole.ASSISTANT, content, null, null, List.of());
    }

    public static AiChatMessage assistantToolCalls(String content, List<AiToolCall> toolCalls) {
      return new AiChatMessage(
          AiMessageRole.ASSISTANT,
          content,
          null,
          null,
          toolCalls != null ? toolCalls : List.of());
    }

    public static AiChatMessage toolResult(String toolCallId, String toolName, String jsonContent) {
      return new AiChatMessage(AiMessageRole.TOOL, jsonContent, toolCallId, toolName, List.of());
    }
  }

  public record AiProviderRequest(
      String systemPrompt,
      List<AiChatMessage> messages,
      List<AiToolDefinition> tools,
      int maxTokens,
      String model) {}

  public record AiProviderResponse(
      String content,
      List<AiToolCall> toolCalls,
      int inputTokens,
      int outputTokens,
      String finishReason) {

    public boolean hasToolCalls() {
      return toolCalls != null && !toolCalls.isEmpty();
    }
  }
}
