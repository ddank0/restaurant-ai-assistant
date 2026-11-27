package com.restaurantai.conversation.health;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.restaurantai.contracts.HealthCheckResponse;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;

class HealthControllerTest {

  @Test
  void shouldReturnOkForLivenessCheck() {
    HealthController controller =
        new HealthController(
            mock(JdbcTemplate.class),
            mock(ConnectionFactory.class),
            mock(StringRedisTemplate.class));

    HealthCheckResponse response = controller.getHealth();

    assertThat(response.status()).isEqualTo("ok");
    assertThat(response.service()).isEqualTo("conversation-service");
  }
}
