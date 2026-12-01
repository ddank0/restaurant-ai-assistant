package com.restaurantai.ai.provider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withTooManyRequests;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.restaurantai.ai.config.AiProviderProperties;
import com.restaurantai.ai.provider.AiProviderModels.AiChatMessage;
import com.restaurantai.ai.provider.AiProviderModels.AiProviderRequest;
import com.restaurantai.ai.provider.AiProviderModels.AiProviderResponse;
import com.restaurantai.ai.provider.AiProviderModels.AiToolDefinition;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

class OpenAiCompatibleProviderTest {

  private MockRestServiceServer server;
  private OpenAiCompatibleProvider provider;

  @BeforeEach
  void setUp() {
    RestClient.Builder builder = RestClient.builder();
    server = MockRestServiceServer.bindTo(builder).build();

    AiProviderProperties props =
        new AiProviderProperties(
            "openai", "https://api.example.com", "sk-test-secret-key", "gpt-4o-mini", 5000, 512);

    provider = new OpenAiCompatibleProvider(builder.build(), props, new ObjectMapper(), 0L);
  }

  @Test
  void shouldParseToolCallsFromOpenAiResponse() {
    String jsonResponse =
        """
        {
          "id": "chatcmpl-123",
          "choices": [
            {
              "index": 0,
              "finish_reason": "tool_calls",
              "message": {
                "role": "assistant",
                "content": null,
                "tool_calls": [
                  {
                    "id": "call_abc123",
                    "type": "function",
                    "function": {
                      "name": "search_menu",
                      "arguments": "{\\"query\\":\\"pizza\\"}"
                    }
                  }
                ]
              }
            }
          ],
          "usage": {
            "prompt_tokens": 115,
            "completion_tokens": 24
          }
        }
        """;

    server
        .expect(requestTo("https://api.example.com/v1/chat/completions"))
        .andExpect(method(HttpMethod.POST))
        .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer sk-test-secret-key"))
        .andRespond(withSuccess(jsonResponse, MediaType.APPLICATION_JSON));

    AiProviderRequest request =
        new AiProviderRequest(
            "System prompt",
            List.of(AiChatMessage.user("Quais pizzas voces tem?")),
            List.of(new AiToolDefinition("search_menu", "Busca cardapio", Map.of("type", "object"))),
            512,
            "gpt-4o-mini");

    AiProviderResponse response = provider.generate(request);

    server.verify();
    assertThat(response.hasToolCalls()).isTrue();
    assertThat(response.toolCalls()).hasSize(1);
    assertThat(response.toolCalls().get(0).id()).isEqualTo("call_abc123");
    assertThat(response.toolCalls().get(0).name()).isEqualTo("search_menu");
    assertThat(response.toolCalls().get(0).arguments()).containsEntry("query", "pizza");
    assertThat(response.inputTokens()).isEqualTo(115);
    assertThat(response.outputTokens()).isEqualTo(24);
  }

  @Test
  void shouldThrowNonRetryableExceptionOnRateLimit429() {
    server
        .expect(requestTo("https://api.example.com/v1/chat/completions"))
        .andExpect(method(HttpMethod.POST))
        .andRespond(withTooManyRequests());

    AiProviderRequest request =
        new AiProviderRequest(
            "System prompt", List.of(AiChatMessage.user("Oi")), List.of(), 512, "gpt-4o-mini");

    assertThatThrownBy(() -> provider.generate(request))
        .isInstanceOf(AiProviderException.class)
        .satisfies(
            ex -> {
              AiProviderException ape = (AiProviderException) ex;
              assertThat(ape.getCode()).isEqualTo("AI_RATE_LIMITED");
              assertThat(ape.isRetryable()).isFalse();
            });

    server.verify();
  }

  @Test
  void shouldRetryAndThrowTimeoutExceptionWithoutLeakingApiKey() {
    server
        .expect(requestTo("https://api.example.com/v1/chat/completions"))
        .andExpect(method(HttpMethod.POST))
        .andRespond(
            req -> {
              throw new ResourceAccessException("Read timed out sk-test-secret-key", new IOException());
            });
    server
        .expect(requestTo("https://api.example.com/v1/chat/completions"))
        .andExpect(method(HttpMethod.POST))
        .andRespond(
            req -> {
              throw new ResourceAccessException("Read timed out sk-test-secret-key", new IOException());
            });

    AiProviderRequest request =
        new AiProviderRequest(
            "System prompt", List.of(AiChatMessage.user("Oi")), List.of(), 512, "gpt-4o-mini");

    assertThatThrownBy(() -> provider.generate(request))
        .isInstanceOf(AiProviderException.class)
        .satisfies(
            ex -> {
              AiProviderException ape = (AiProviderException) ex;
              assertThat(ape.getCode()).isEqualTo("AI_TIMEOUT_OR_NETWORK");
              assertThat(ape.isRetryable()).isTrue();
              assertThat(ape.getMessage()).doesNotContain("sk-test-secret-key");
            });

    server.verify();
  }
}
