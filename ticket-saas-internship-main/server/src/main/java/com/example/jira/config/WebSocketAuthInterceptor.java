package com.example.jira.config;

import java.util.Map;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;

import com.example.jira.security.TokenChecker;

@Component
public class WebSocketAuthInterceptor implements ChannelInterceptor {

    private static final String PROJECT_TOPIC_PREFIX = "/topic/projects/";

    private final TokenChecker tokenChecker;

    public WebSocketAuthInterceptor(TokenChecker tokenChecker) {
        this.tokenChecker = tokenChecker;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor =
                MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }

        StompCommand command = accessor.getCommand();

        // 1) CONNECT: the token must be valid and the user must be active
        if (StompCommand.CONNECT.equals(command)) {
            String header = accessor.getFirstNativeHeader("Authorization");
            Map<String, String> claims = null;
            if (header != null && header.startsWith("Bearer ")) {
                claims = tokenChecker.check(header.substring(7));
            }
            if (claims == null) {
                throw new IllegalArgumentException("Please log in again");
            }
            String userId = claims.get("id");
            accessor.setUser(() -> userId);
            return message;
        }

        // 2) SUBSCRIBE: only logged-in users, only to project channels
        if (StompCommand.SUBSCRIBE.equals(command)) {
            String destination = accessor.getDestination();
            if (accessor.getUser() == null
                    || destination == null
                    || !destination.startsWith(PROJECT_TOPIC_PREFIX)) {
                throw new IllegalArgumentException("Subscription not allowed");
            }
            return message;
        }

        // 3) SEND: browsers must never publish; only the server publishes events
        if (StompCommand.SEND.equals(command)) {
            throw new IllegalArgumentException("Clients cannot send messages");
        }

        return message;
    }
}
