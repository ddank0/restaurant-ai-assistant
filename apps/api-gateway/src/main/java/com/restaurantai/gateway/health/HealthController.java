package com.restaurantai.gateway.health;

import com.restaurantai.contracts.DependencyHealth;
import com.restaurantai.contracts.HealthCheckResponse;
import com.restaurantai.gateway.config.GatewayProperties;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.lang.management.ManagementFactory;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;

@Tag(name = "Health", description = "Endpoints de liveness e readiness do API Gateway")
@RestController
public class HealthController {

  private static final String SERVICE_NAME = "api-gateway";
  private static final String SERVICE_VERSION = "0.1.0";

  private final StringRedisTemplate redisTemplate;
  private final GatewayProperties properties;
  private final RestClient restClient;

  public HealthController(StringRedisTemplate redisTemplate, GatewayProperties properties) {
    this.redisTemplate = redisTemplate;
    this.properties = properties;

    SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
    factory.setConnectTimeout(Duration.ofMillis(2500));
    factory.setReadTimeout(Duration.ofMillis(2500));
    this.restClient = RestClient.builder().requestFactory(factory).build();
  }

  @GetMapping({"/health", "/api/v1/health"})
  @Operation(summary = "Liveness check do API Gateway")
  public HealthCheckResponse getHealth() {
    return new HealthCheckResponse(
        "ok", SERVICE_NAME, SERVICE_VERSION, Instant.now(), uptimeSeconds(), null);
  }

  @GetMapping({"/health/ready", "/api/v1/health/ready"})
  @Operation(summary = "Readiness check do API Gateway (Redis)")
  public ResponseEntity<HealthCheckResponse> getReadiness() {
    DependencyHealth redis = checkRedis();
    boolean healthy = "up".equals(redis.status());

    HealthCheckResponse body =
        new HealthCheckResponse(
            healthy ? "ok" : "error",
            SERVICE_NAME,
            SERVICE_VERSION,
            Instant.now(),
            uptimeSeconds(),
            Map.of("redis", redis));

    return ResponseEntity.status(healthy ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE)
        .body(body);
  }

  @GetMapping("/api/v1/health/services")
  @Operation(summary = "Status agregado dos microsservicos internos")
  public HealthCheckResponse getDownstreamServices() {
    Map<String, String> targets = new LinkedHashMap<>();
    targets.put("identity-service", properties.identityServiceUrl() + "/health/ready");
    targets.put("catalog-service", properties.catalogServiceUrl() + "/health/ready");
    targets.put("order-service", properties.orderServiceUrl() + "/health/ready");
    targets.put("conversation-service", properties.conversationServiceUrl() + "/health/ready");
    targets.put("ai-service", properties.aiServiceUrl() + "/health/ready");
    targets.put("notification-service", properties.notificationServiceUrl() + "/health/ready");

    Map<String, DependencyHealth> dependencies = new LinkedHashMap<>();
    boolean allUp = true;

    for (Map.Entry<String, String> entry : targets.entrySet()) {
      DependencyHealth status = probeService(entry.getValue());
      dependencies.put(entry.getKey(), status);
      if (!"up".equals(status.status())) {
        allUp = false;
      }
    }

    return new HealthCheckResponse(
        allUp ? "ok" : "degraded",
        SERVICE_NAME,
        SERVICE_VERSION,
        Instant.now(),
        uptimeSeconds(),
        dependencies);
  }

  private DependencyHealth checkRedis() {
    long startedAt = System.currentTimeMillis();
    try {
      String pong = redisTemplate.execute((RedisConnection conn) -> conn.ping());
      long latency = System.currentTimeMillis() - startedAt;
      if ("PONG".equalsIgnoreCase(pong)) {
        return DependencyHealth.up(latency);
      }
      return DependencyHealth.down(latency, "Unexpected Redis response: " + pong);
    } catch (Exception ex) {
      return DependencyHealth.down(System.currentTimeMillis() - startedAt, ex.getMessage());
    }
  }

  private DependencyHealth probeService(String url) {
    long startedAt = System.currentTimeMillis();
    try {
      ResponseEntity<Void> response = restClient.get().uri(url).retrieve().toBodilessEntity();
      long latency = System.currentTimeMillis() - startedAt;
      if (response.getStatusCode().is2xxSuccessful()) {
        return DependencyHealth.up(latency);
      }
      return DependencyHealth.down(latency, "HTTP " + response.getStatusCode().value());
    } catch (Exception ex) {
      return DependencyHealth.down(System.currentTimeMillis() - startedAt, ex.getMessage());
    }
  }

  private long uptimeSeconds() {
    return ManagementFactory.getRuntimeMXBean().getUptime() / 1000L;
  }
}
