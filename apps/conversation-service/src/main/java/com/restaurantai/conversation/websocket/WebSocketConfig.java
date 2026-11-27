package com.restaurantai.conversation.websocket;

import com.restaurantai.conversation.security.ConversationCorsProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

  private final ConversationCorsProperties corsProperties;
  private final ConversationStompChannelInterceptor stompInterceptor;

  public WebSocketConfig(
      ConversationCorsProperties corsProperties,
      ConversationStompChannelInterceptor stompInterceptor) {
    this.corsProperties = corsProperties;
    this.stompInterceptor = stompInterceptor;
  }

  @Override
  public void registerStompEndpoints(StompEndpointRegistry registry) {
    registry.addEndpoint("/ws").setAllowedOrigins(corsProperties.allowedOriginsArray());
  }

  @Override
  public void configureMessageBroker(MessageBrokerRegistry registry) {
    registry.enableSimpleBroker("/topic");
    registry.setApplicationDestinationPrefixes("/app");
  }

  @Override
  public void configureClientInboundChannel(ChannelRegistration registration) {
    registration.interceptors(stompInterceptor);
  }
}
