package com.restaurantai.gateway.health;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.restaurantai.contracts.HealthCheckResponse;
import com.restaurantai.gateway.config.GatewayProperties;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

class HealthControllerTest {

  @Test
  void shouldReturnOkForLivenessCheck() {
    StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
    GatewayProperties props =
        new GatewayProperties(
            "http://localhost:5173",
            "http://localhost:3001",
            "http://localhost:3002",
            "http://localhost:3003",
            "http://localhost:3004",
            "http://localhost:3005",
            "http://localhost:3006");

    HealthController controller = new HealthController(redisTemplate, props);
    HealthCheckResponse response = controller.getHealth();

    assertThat(response.status()).isEqualTo("ok");
    assertThat(response.service()).isEqualTo("api-gateway");
  }
}
