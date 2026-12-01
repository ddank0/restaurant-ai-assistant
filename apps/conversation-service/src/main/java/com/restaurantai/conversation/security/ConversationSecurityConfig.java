package com.restaurantai.conversation.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.restaurantai.contracts.ApiErrorResponse;
import com.restaurantai.observability.CorrelationIdFilter;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import org.slf4j.MDC;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
public class ConversationSecurityConfig {

  @Bean
  public SecurityFilterChain securityFilterChain(
      HttpSecurity http,
      ConversationJwtAuthenticationFilter jwtFilter,
      ObjectMapper objectMapper)
      throws Exception {
    return http.csrf(AbstractHttpConfigurer::disable)
        .httpBasic(AbstractHttpConfigurer::disable)
        .formLogin(AbstractHttpConfigurer::disable)
        .sessionManagement(
            session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .exceptionHandling(
            ex ->
                ex.authenticationEntryPoint(
                    (request, response, authException) -> {
                      response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                      response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                      String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
                      ApiErrorResponse error =
                          new ApiErrorResponse(
                              HttpStatus.UNAUTHORIZED.value(),
                              "UNAUTHORIZED",
                              "Authentication required",
                              List.of(),
                              correlationId != null ? correlationId : "");
                      objectMapper.writeValue(response.getWriter(), error);
                    }))
        .authorizeHttpRequests(
            auth ->
                auth.requestMatchers("/health", "/health/ready", "/actuator/health", "/ws/**")
                    .permitAll()
                    // Rotas internas validam X-Internal-Service-Key em tempo constante no guard interno
                    .requestMatchers("/internal/v1/**")
                    .permitAll()
                    // Rotas hibridas de conversas validam X-Conversation-Token ou JWT + X-Tenant-Id no ConversationAccessGuard
                    .requestMatchers("/api/v1/conversations/**")
                    .permitAll()
                    .anyRequest()
                    .authenticated())
        .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class)
        .build();
  }
}
