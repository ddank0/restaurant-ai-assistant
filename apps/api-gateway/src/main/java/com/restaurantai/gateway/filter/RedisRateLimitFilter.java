package com.restaurantai.gateway.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.restaurantai.contracts.ApiErrorResponse;
import com.restaurantai.contracts.HttpHeadersConstants;
import com.restaurantai.gateway.config.RateLimitProperties;
import com.restaurantai.observability.CorrelationIdFilter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Filtro distribuido de rate limiting por IP e janela de 1 minuto apoiado por Redis.
 *
 * <p>Aplica fail-open seguro caso o Redis esteja temporariamente indisponivel para nao interromper
 * o atendimento do painel administrativo e do chat web.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class RedisRateLimitFilter extends OncePerRequestFilter {

  public static final String HEADER_RATE_LIMIT = "X-RateLimit-Limit";
  public static final String HEADER_RATE_LIMIT_REMAINING = "X-RateLimit-Remaining";

  private static final Logger log = LoggerFactory.getLogger(RedisRateLimitFilter.class);
  private static final Duration KEY_TTL = Duration.ofSeconds(70);

  private final StringRedisTemplate redisTemplate;
  private final RateLimitProperties properties;
  private final ObjectMapper objectMapper;

  public RedisRateLimitFilter(
      StringRedisTemplate redisTemplate,
      RateLimitProperties properties,
      ObjectMapper objectMapper) {
    this.redisTemplate = redisTemplate;
    this.properties = properties;
    this.objectMapper = objectMapper;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    if (!properties.enabled()) {
      return true;
    }
    if (HttpMethod.OPTIONS.matches(request.getMethod())) {
      return true;
    }
    String path = request.getRequestURI();
    if (path == null) {
      return true;
    }
    if ("/health".equals(path)
        || "/health/ready".equals(path)
        || path.startsWith("/actuator")
        || path.startsWith("/api/v1/docs")
        || path.startsWith("/api/v1/docs-json")) {
      return true;
    }
    return !path.startsWith("/api/v1/");
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    String path = request.getRequestURI();
    boolean isAuthBucket = path.startsWith("/api/v1/auth");
    String bucket = isAuthBucket ? "auth" : "api";
    int limit =
        isAuthBucket ? properties.authRequestsPerMinute() : properties.requestsPerMinute();

    String clientIp = resolveClientIp(request);
    long windowMinute = Instant.now().getEpochSecond() / 60;
    String key = "ratelimit:" + bucket + ":" + clientIp + ":" + windowMinute;

    Long currentCount = null;
    try {
      currentCount = redisTemplate.opsForValue().increment(key);
      if (currentCount != null && currentCount == 1L) {
        redisTemplate.expire(key, KEY_TTL);
      }
    } catch (RuntimeException ex) {
      log.warn(
          "Redis unavailable during rate limit check for key '{}'; allowing request (fail-open): {}",
          key,
          ex.getMessage());
      filterChain.doFilter(request, response);
      return;
    }

    if (currentCount == null) {
      filterChain.doFilter(request, response);
      return;
    }

    long remaining = Math.max(0L, limit - currentCount);
    response.setHeader(HEADER_RATE_LIMIT, String.valueOf(limit));
    response.setHeader(HEADER_RATE_LIMIT_REMAINING, String.valueOf(remaining));

    if (currentCount > limit) {
      String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
      if (correlationId == null || correlationId.isBlank()) {
        correlationId = response.getHeader(HttpHeadersConstants.CORRELATION_ID);
      }
      ApiErrorResponse errorResponse =
          new ApiErrorResponse(
              HttpStatus.TOO_MANY_REQUESTS.value(),
              "RATE_LIMIT_EXCEEDED",
              "Too many requests. Please try again later.",
              List.of(),
              correlationId);

      response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
      response.setContentType(MediaType.APPLICATION_JSON_VALUE);
      response.setCharacterEncoding(StandardCharsets.UTF_8.name());
      objectMapper.writeValue(response.getWriter(), errorResponse);
      return;
    }

    filterChain.doFilter(request, response);
  }

  private String resolveClientIp(HttpServletRequest request) {
    String forwardedFor = request.getHeader("X-Forwarded-For");
    if (forwardedFor != null && !forwardedFor.isBlank()) {
      String firstIp = forwardedFor.split(",")[0].trim();
      if (!firstIp.isBlank()) {
        return firstIp;
      }
    }
    String remoteAddr = request.getRemoteAddr();
    return (remoteAddr != null && !remoteAddr.isBlank()) ? remoteAddr.trim() : "unknown";
  }
}
