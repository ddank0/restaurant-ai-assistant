package com.restaurantai.gateway.filter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.restaurantai.gateway.config.RateLimitProperties;
import com.restaurantai.observability.CorrelationIdFilter;
import jakarta.servlet.FilterChain;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RedisRateLimitFilterTest {

  private StringRedisTemplate redisTemplate;
  private ValueOperations<String, String> valueOperations;
  private ObjectMapper objectMapper;
  private RedisRateLimitFilter filter;

  @BeforeEach
  @SuppressWarnings("unchecked")
  void setUp() {
    redisTemplate = mock(StringRedisTemplate.class);
    valueOperations = mock(ValueOperations.class);
    when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    objectMapper = new ObjectMapper();
    RateLimitProperties properties = new RateLimitProperties(true, 120, 30);
    filter = new RedisRateLimitFilter(redisTemplate, properties, objectMapper);
  }

  @AfterEach
  void tearDown() {
    MDC.clear();
  }

  @Test
  void shouldAllowRequestAndSetRateLimitHeaders() throws Exception {
    when(valueOperations.increment(anyString())).thenReturn(1L);

    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/orders");
    request.setRemoteAddr("10.0.0.15");
    MockHttpServletResponse response = new MockHttpServletResponse();
    FilterChain chain = mock(FilterChain.class);

    filter.doFilter(request, response, chain);

    verify(chain).doFilter(request, response);
    verify(redisTemplate).expire(anyString(), eq(Duration.ofSeconds(70)));
    assertThat(response.getStatus()).isEqualTo(200);
    assertThat(response.getHeader(RedisRateLimitFilter.HEADER_RATE_LIMIT)).isEqualTo("120");
    assertThat(response.getHeader(RedisRateLimitFilter.HEADER_RATE_LIMIT_REMAINING))
        .isEqualTo("119");
  }

  @Test
  void shouldReturn429WhenLimitIsExceeded() throws Exception {
    when(valueOperations.increment(anyString())).thenReturn(31L);
    MDC.put(CorrelationIdFilter.MDC_KEY, "corr-rate-limit-1");

    MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
    request.addHeader("X-Forwarded-For", "203.0.113.10, 10.0.0.1");
    MockHttpServletResponse response = new MockHttpServletResponse();
    FilterChain chain = mock(FilterChain.class);

    filter.doFilter(request, response, chain);

    verify(chain, never()).doFilter(request, response);
    assertThat(response.getStatus()).isEqualTo(429);
    assertThat(response.getHeader(RedisRateLimitFilter.HEADER_RATE_LIMIT)).isEqualTo("30");
    assertThat(response.getHeader(RedisRateLimitFilter.HEADER_RATE_LIMIT_REMAINING))
        .isEqualTo("0");

    JsonNode body = objectMapper.readTree(response.getContentAsString());
    assertThat(body.get("statusCode").asInt()).isEqualTo(429);
    assertThat(body.get("code").asText()).isEqualTo("RATE_LIMIT_EXCEEDED");
    assertThat(body.get("correlationId").asText()).isEqualTo("corr-rate-limit-1");
  }

  @Test
  void shouldBypassHealthEndpoints() throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/health");
    MockHttpServletResponse response = new MockHttpServletResponse();
    FilterChain chain = mock(FilterChain.class);

    filter.doFilter(request, response, chain);

    verify(chain).doFilter(request, response);
    verify(valueOperations, never()).increment(anyString());
    assertThat(response.getHeader(RedisRateLimitFilter.HEADER_RATE_LIMIT)).isNull();
  }

  @Test
  void shouldFailOpenWhenRedisThrowsException() throws Exception {
    when(valueOperations.increment(anyString()))
        .thenThrow(new RedisConnectionFailureException("Redis connection refused"));

    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/products");
    request.setRemoteAddr("127.0.0.1");
    MockHttpServletResponse response = new MockHttpServletResponse();
    FilterChain chain = mock(FilterChain.class);

    filter.doFilter(request, response, chain);

    verify(chain).doFilter(request, response);
    assertThat(response.getStatus()).isEqualTo(200);
  }
}
