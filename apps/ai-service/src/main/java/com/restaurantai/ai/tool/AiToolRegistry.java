package com.restaurantai.ai.tool;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.restaurantai.ai.domain.ToolExecutionEntity;
import com.restaurantai.ai.provider.AiProviderModels.AiToolCall;
import com.restaurantai.ai.provider.AiProviderModels.AiToolDefinition;
import com.restaurantai.ai.repository.ToolExecutionRepository;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class AiToolRegistry {

  private static final Logger log = LoggerFactory.getLogger(AiToolRegistry.class);

  private final Map<String, AiTool> toolsByName = new LinkedHashMap<>();
  private final List<AiToolDefinition> definitions;
  private final ToolExecutionRepository toolExecutionRepository;
  private final ObjectMapper objectMapper;

  public AiToolRegistry(
      List<AiTool> tools,
      ToolExecutionRepository toolExecutionRepository,
      ObjectMapper objectMapper) {
    this.toolExecutionRepository = toolExecutionRepository;
    this.objectMapper = objectMapper;

    List<AiTool> sorted =
        tools.stream().sorted(Comparator.comparingInt(AiTool::sortOrder)).toList();
    for (AiTool tool : sorted) {
      toolsByName.put(tool.name(), tool);
    }
    this.definitions =
        sorted.stream()
            .map(t -> new AiToolDefinition(t.name(), t.description(), t.parametersSchema()))
            .toList();
  }

  public List<AiToolDefinition> listDefinitions() {
    return definitions;
  }

  public ExecutedToolCall execute(AiToolCall toolCall, ToolExecutionContext context) {
    String toolName = toolCall.name() != null ? toolCall.name().trim() : "unknown";
    Map<String, Object> safeInput =
        toolCall.arguments() != null ? new LinkedHashMap<>(toolCall.arguments()) : Map.of();

    AiTool tool = toolsByName.get(toolName);
    ToolExecutionOutcome outcome;

    if (tool == null) {
      outcome =
          ToolExecutionOutcome.error(
              Map.of(
                  "error",
                  true,
                  "reason",
                  "UNKNOWN_TOOL",
                  "message",
                  "Ferramenta nao registrada: " + toolName));
    } else {
      try {
        outcome = tool.execute(safeInput, context);
      } catch (Exception ex) {
        log.warn(
            "Tool execution failed for tool={} restaurantId={} conversationId={}: {}",
            toolName,
            context.restaurantId(),
            context.conversationId(),
            ex.getMessage());
        outcome =
            ToolExecutionOutcome.error(
                Map.of(
                    "error",
                    true,
                    "reason",
                    "TOOL_EXECUTION_ERROR",
                    "message",
                    "Falha temporaria ao executar ferramenta " + toolName));
      }
    }

    ToolExecutionEntity savedEntity =
        toolExecutionRepository.save(
            new ToolExecutionEntity(
                UUID.randomUUID(),
                context.restaurantId(),
                context.conversationId(),
                toolName,
                outcome.status(),
                safeInput,
                outcome.result()));

    String serializedJson = serializeResult(outcome.result());
    return new ExecutedToolCall(savedEntity, serializedJson);
  }

  private String serializeResult(Map<String, Object> result) {
    try {
      return objectMapper.writeValueAsString(result != null ? result : Map.of());
    } catch (Exception ex) {
      return "{\"error\":true}";
    }
  }

  public record ExecutedToolCall(ToolExecutionEntity entity, String jsonResult) {}
}
