package com.restaurantai.conversation.health;

import com.restaurantai.contracts.DependencyHealth;
import com.restaurantai.contracts.HealthCheckResponse;
import java.lang.management.ManagementFactory;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.amqp.rabbit.connection.Connection;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/health")
public class HealthController {

  private static final String SERVICE_NAME = "conversation-service";
  private static final String SERVICE_VERSION = "0.1.0";

  private final JdbcTemplate jdbcTemplate;
  private final ConnectionFactory rabbitConnectionFactory;
  private final StringRedisTemplate redisTemplate;

  public HealthController(
      JdbcTemplate jdbcTemplate,
      ConnectionFactory rabbitConnectionFactory,
      StringRedisTemplate redisTemplate) {
    this.jdbcTemplate = jdbcTemplate;
    this.rabbitConnectionFactory = rabbitConnectionFactory;
    this.redisTemplate = redisTemplate;
  }

  @GetMapping
  public HealthCheckResponse getHealth() {
    return new HealthCheckResponse(
        "ok", SERVICE_NAME, SERVICE_VERSION, Instant.now(), uptimeSeconds(), null);
  }

  @GetMapping("/ready")
  public ResponseEntity<HealthCheckResponse> getReadiness() {
    DependencyHealth database = checkDatabase();
    DependencyHealth rabbitmq = checkRabbitMq();
    DependencyHealth redis = checkRedis();

    boolean healthy =
        "up".equals(database.status())
            && "up".equals(rabbitmq.status())
            && "up".equals(redis.status());

    Map<String, DependencyHealth> deps = new LinkedHashMap<>();
    deps.put("database", database);
    deps.put("rabbitmq", rabbitmq);
    deps.put("redis", redis);

    HealthCheckResponse body =
        new HealthCheckResponse(
            healthy ? "ok" : "error",
            SERVICE_NAME,
            SERVICE_VERSION,
            Instant.now(),
            uptimeSeconds(),
            deps);

    return ResponseEntity.status(healthy ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE)
        .body(body);
  }

  private DependencyHealth checkDatabase() {
    long startedAt = System.currentTimeMillis();
    try {
      Integer result = jdbcTemplate.queryForObject("SELECT 1", Integer.class);
      long latency = System.currentTimeMillis() - startedAt;
      if (Integer.valueOf(1).equals(result)) {
        return DependencyHealth.up(latency);
      }
      return DependencyHealth.down(latency, "Unexpected DB result: " + result);
    } catch (Exception ex) {
      return DependencyHealth.down(System.currentTimeMillis() - startedAt, ex.getMessage());
    }
  }

  private DependencyHealth checkRabbitMq() {
    long startedAt = System.currentTimeMillis();
    try (Connection connection = rabbitConnectionFactory.createConnection()) {
      long latency = System.currentTimeMillis() - startedAt;
      if (connection.isOpen()) {
        return DependencyHealth.up(latency);
      }
      return DependencyHealth.down(latency, "RabbitMQ connection is not open");
    } catch (Exception ex) {
      return DependencyHealth.down(System.currentTimeMillis() - startedAt, ex.getMessage());
    }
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

  private long uptimeSeconds() {
    return ManagementFactory.getRuntimeMXBean().getUptime() / 1000L;
  }
}
