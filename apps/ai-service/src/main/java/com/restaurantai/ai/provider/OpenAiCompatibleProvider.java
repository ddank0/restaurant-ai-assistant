package com.restaurantai.ai.provider;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.restaurantai.ai.config.AiProviderProperties;
import com.restaurantai.ai.provider.AiProviderModels.AiChatMessage;
import com.restaurantai.ai.provider.AiProviderModels.AiMessageRole;
import com.restaurantai.ai.provider.AiProviderModels.AiProviderRequest;
import com.restaurantai.ai.provider.AiProviderModels.AiProviderResponse;
import com.restaurantai.ai.provider.AiProviderModels.AiToolCall;
import com.restaurantai.ai.provider.AiProviderModels.AiToolDefinition;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

@Component
public class OpenAiCompatibleProvider implements AIProvider {

  private static final Logger log = LoggerFactory.getLogger(OpenAiCompatibleProvider.class);
  private static final int MAX_ATTEMPTS = 2;
  private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

  private final RestClient restClient;
  private final AiProviderProperties properties;
  private final ObjectMapper objectMapper;
  private final long retryBackoffMs;

  @Autowired
  public OpenAiCompatibleProvider(AiProviderProperties properties, ObjectMapper objectMapper) {
    this(buildRestClient(properties), properties, objectMapper, 200L);
  }

  public OpenAiCompatibleProvider(
      RestClient restClient,
      AiProviderProperties properties,
      ObjectMapper objectMapper,
      long retryBackoffMs) {
    this.restClient = restClient;
    this.properties = properties;
    this.objectMapper = objectMapper;
    this.retryBackoffMs = Math.max(0L, retryBackoffMs);
  }

  private static RestClient buildRestClient(AiProviderProperties properties) {
    SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
    Duration timeout = Duration.ofMillis(properties.requestTimeoutMs());
    factory.setConnectTimeout(timeout);
    factory.setReadTimeout(timeout);
    return RestClient.builder().requestFactory(factory).build();
  }

  @Override
  public String providerName() {
    return "openai";
  }

  @Override
  public AiProviderResponse generate(AiProviderRequest request) {
    String apiKey = properties.apiKey();
    if (apiKey == null || apiKey.isBlank()) {
      throw new AiProviderException(
          "AI_API_KEY_MISSING", "AI provider API key is not configured", false);
    }

    String endpoint = properties.effectiveBaseUrl() + "/v1/chat/completions";
    Map<String, Object> payload = buildPayload(request);

    AiProviderException lastException = null;

    for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
      try {
        String rawResponse =
            restClient
                .post()
                .uri(endpoint)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey.trim())
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .body(String.class);

        return parseResponse(rawResponse);
      } catch (HttpClientErrorException.TooManyRequests ex) {
        log.warn("OpenAI-compatible provider returned 429 rate limit on attempt {}", attempt);
        throw new AiProviderException(
            "AI_RATE_LIMITED", "AI provider rate limit exceeded (HTTP 429)", false, ex);
      } catch (HttpClientErrorException ex) {
        if (ex.getStatusCode().value() == 429) {
          throw new AiProviderException(
              "AI_RATE_LIMITED", "AI provider rate limit exceeded (HTTP 429)", false, ex);
        }
        log.warn(
            "OpenAI-compatible provider client error status={}", ex.getStatusCode().value());
        throw new AiProviderException(
            "AI_CLIENT_ERROR",
            "AI provider rejected request with HTTP " + ex.getStatusCode().value(),
            false,
            ex);
      } catch (HttpServerErrorException | ResourceAccessException ex) {
        String code =
            ex instanceof ResourceAccessException ? "AI_TIMEOUT_OR_NETWORK" : "AI_SERVER_ERROR";
        lastException =
            new AiProviderException(
                code, sanitizeMessage(ex.getMessage(), apiKey), true, ex);
        log.warn(
            "OpenAI-compatible provider transient error ({}) on attempt {}/{}",
            code,
            attempt,
            MAX_ATTEMPTS);
        if (attempt < MAX_ATTEMPTS) {
          sleepBackoff(attempt);
        }
      } catch (AiProviderException ex) {
        throw ex;
      } catch (Exception ex) {
        throw new AiProviderException(
            "AI_UNEXPECTED_ERROR", sanitizeMessage(ex.getMessage(), apiKey), false, ex);
      }
    }

    throw lastException != null
        ? lastException
        : new AiProviderException("AI_PROVIDER_FAILED", "AI provider failed after retries", true);
  }

  private Map<String, Object> buildPayload(AiProviderRequest request) {
    Map<String, Object> body = new LinkedHashMap<>();
    String model =
        request.model() != null && !request.model().isBlank()
            ? request.model().trim()
            : properties.effectiveModel();
    body.put("model", model);
    body.put("max_tokens", request.maxTokens() > 0 ? request.maxTokens() : properties.maxTokens());
    body.put("temperature", 0.2);

    List<Map<String, Object>> messages = new ArrayList<>();
    if (request.systemPrompt() != null && !request.systemPrompt().isBlank()) {
      messages.add(Map.of("role", "system", "content", request.systemPrompt()));
    }

    if (request.messages() != null) {
      for (AiChatMessage msg : request.messages()) {
        messages.add(toOpenAiMessage(msg));
      }
    }
    body.put("messages", messages);

    if (request.tools() != null && !request.tools().isEmpty()) {
      List<Map<String, Object>> tools = new ArrayList<>();
      for (AiToolDefinition tool : request.tools()) {
        Map<String, Object> fn = new LinkedHashMap<>();
        fn.put("name", tool.name());
        fn.put("description", tool.description());
        fn.put("parameters", tool.parametersSchema());
        tools.add(Map.of("type", "function", "function", fn));
      }
      body.put("tools", tools);
      body.put("tool_choice", "auto");
    }

    return body;
  }

  private Map<String, Object> toOpenAiMessage(AiChatMessage msg) {
    Map<String, Object> item = new LinkedHashMap<>();
    if (msg.role() == AiMessageRole.USER) {
      item.put("role", "user");
      item.put("content", msg.content() != null ? msg.content() : "");
      return item;
    }
    if (msg.role() == AiMessageRole.TOOL) {
      item.put("role", "tool");
      item.put("tool_call_id", msg.toolCallId() != null ? msg.toolCallId() : "");
      item.put("content", msg.content() != null ? msg.content() : "{}");
      return item;
    }
    if (msg.role() == AiMessageRole.SYSTEM) {
      item.put("role", "system");
      item.put("content", msg.content() != null ? msg.content() : "");
      return item;
    }

    item.put("role", "assistant");
    item.put("content", msg.content());
    if (msg.toolCalls() != null && !msg.toolCalls().isEmpty()) {
      List<Map<String, Object>> calls = new ArrayList<>();
      for (AiToolCall call : msg.toolCalls()) {
        String serializedArgs;
        try {
          serializedArgs =
              objectMapper.writeValueAsString(
                  call.arguments() != null ? call.arguments() : Map.of());
        } catch (Exception ex) {
          serializedArgs = "{}";
        }
        calls.add(
            Map.of(
                "id",
                call.id() != null ? call.id() : "call_" + UUID.randomUUID(),
                "type",
                "function",
                "function",
                Map.of("name", call.name(), "arguments", serializedArgs)));
      }
      item.put("tool_calls", calls);
    }
    return item;
  }

  private AiProviderResponse parseResponse(String rawResponse) {
    if (rawResponse == null || rawResponse.isBlank()) {
      throw new AiProviderException(
          "AI_EMPTY_RESPONSE", "Empty HTTP body from AI provider", false);
    }

    try {
      JsonNode root = objectMapper.readTree(rawResponse);
      JsonNode choices = root.path("choices");
      if (!choices.isArray() || choices.isEmpty()) {
        throw new AiProviderException(
            "AI_INVALID_RESPONSE", "Missing choices array in AI provider response", false);
      }

      JsonNode firstChoice = choices.get(0);
      JsonNode messageNode = firstChoice.path("message");
      String content =
          messageNode.path("content").isNull() || messageNode.path("content").isMissingNode()
              ? null
              : messageNode.path("content").asText(null);
      String finishReason = firstChoice.path("finish_reason").asText("stop");

      List<AiToolCall> toolCalls = new ArrayList<>();
      JsonNode toolCallsNode = messageNode.path("tool_calls");
      if (toolCallsNode.isArray()) {
        for (JsonNode tcNode : toolCallsNode) {
          String id = tcNode.path("id").asText("call_" + UUID.randomUUID());
          JsonNode fnNode = tcNode.path("function");
          String name = fnNode.path("name").asText("");
          String rawArgs = fnNode.path("arguments").asText("{}");
          Map<String, Object> parsedArgs = parseToolArguments(rawArgs);
          if (!name.isBlank()) {
            toolCalls.add(new AiToolCall(id, name, parsedArgs));
          }
        }
      }

      JsonNode usageNode = root.path("usage");
      int inputTokens = Math.max(0, usageNode.path("prompt_tokens").asInt(0));
      int outputTokens = Math.max(0, usageNode.path("completion_tokens").asInt(0));

      return new AiProviderResponse(content, toolCalls, inputTokens, outputTokens, finishReason);
    } catch (AiProviderException ex) {
      throw ex;
    } catch (Exception ex) {
      throw new AiProviderException(
          "AI_PARSE_ERROR", "Failed to parse OpenAI-compatible response JSON", false, ex);
    }
  }

  private Map<String, Object> parseToolArguments(String rawArgs) {
    if (rawArgs == null || rawArgs.isBlank()) {
      return Map.of();
    }
    try {
      Map<String, Object> parsed = objectMapper.readValue(rawArgs, MAP_TYPE);
      return parsed != null ? parsed : Map.of();
    } catch (Exception ex) {
      return Map.of();
    }
  }

  private void sleepBackoff(int attempt) {
    if (retryBackoffMs <= 0) {
      return;
    }
    try {
      Thread.sleep(retryBackoffMs * attempt);
    } catch (InterruptedException ie) {
      Thread.currentThread().interrupt();
    }
  }

  private String sanitizeMessage(String message, String apiKey) {
    if (message == null) {
      return "Provider request error";
    }
    if (apiKey != null && !apiKey.isBlank()) {
      return message.replace(apiKey.trim(), "***");
    }
    return message;
  }
}
