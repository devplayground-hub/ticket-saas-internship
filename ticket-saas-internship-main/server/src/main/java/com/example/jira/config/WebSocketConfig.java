package com.example.jira.config;

import java.util.Arrays;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final WebSocketAuthInterceptor authInterceptor;
    private final String[] allowedOrigins;

    // CORS_ORIGINS is the same setting that AppCorsFilter uses
    public WebSocketConfig(WebSocketAuthInterceptor authInterceptor,
                           @Value("${CORS_ORIGINS:http://localhost:3000}") String origins) {
        this.authInterceptor = authInterceptor;
        this.allowedOrigins = Arrays.stream(origins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(s -> s.endsWith("/") ? s.substring(0, s.length() - 1) : s)
                .toArray(String[]::new);
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        // The browser connects to ws://localhost:8080/ws
        registry.addEndpoint("/ws").setAllowedOrigins(allowedOrigins);
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        // Messages are published to /topic/... and every subscriber receives them
        registry.enableSimpleBroker("/topic");
    }

       // Messages the browser sends to /app/... go to our controller (the typing message)
        registry.setApplicationDestinationPrefixes("/app");

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        // Every frame coming from a browser passes through the auth check first
        registration.interceptors(authInterceptor);
    }
}