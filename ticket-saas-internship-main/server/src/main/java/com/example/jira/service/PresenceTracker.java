package com.example.jira.service;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;
import org.springframework.web.socket.messaging.SessionSubscribeEvent;
import org.springframework.web.socket.messaging.SessionUnsubscribeEvent;

// Remembers who is looking at which ticket right now.
// The list lives in memory only, because it is live information, not stored data.
@Component
public class PresenceTracker {

    private static final Logger log = LoggerFactory.getLogger(PresenceTracker.class);
    private static final Pattern PRESENCE_TOPIC =
            Pattern.compile("^/topic/issues/([0-9a-fA-F]{24})/presence$");

    // issueId -> ("sessionId|subscriptionId" -> userId)
    private final Map<String, Map<String, String>> viewers = new ConcurrentHashMap<>();

    private final SimpMessagingTemplate template;

    public PresenceTracker(SimpMessagingTemplate template) {
        this.template = template;
    }

    private static String key(String sessionId, String subscriptionId) {
        return sessionId + "|" + subscriptionId;
    }

    // Someone opened a ticket (subscribed to its presence channel)
    @EventListener
    public void onSubscribe(SessionSubscribeEvent event) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(event.getMessage());
        String destination = accessor.getDestination();
        if (destination == null || accessor.getUser() == null) {
            return;
        }
        Matcher matcher = PRESENCE_TOPIC.matcher(destination);
        if (!matcher.matches()) {
            return;
        }

        String issueId = matcher.group(1);
        viewers.computeIfAbsent(issueId, id -> new ConcurrentHashMap<>())
                .put(key(accessor.getSessionId(), accessor.getSubscriptionId()),
                        accessor.getUser().getName());
        broadcastSoon(issueId);
    }

    // Someone closed the ticket window (unsubscribed)
    @EventListener
    public void onUnsubscribe(SessionUnsubscribeEvent event) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(event.getMessage());
        String viewerKey = key(accessor.getSessionId(), accessor.getSubscriptionId());
        removeWhere(entryKey -> entryKey.equals(viewerKey));
    }

    // Someone closed the tab or lost the connection
    @EventListener
    public void onDisconnect(SessionDisconnectEvent event) {
        String prefix = event.getSessionId() + "|";
        removeWhere(entryKey -> entryKey.startsWith(prefix));
    }

    private void removeWhere(Predicate<String> match) {
        for (Map.Entry<String, Map<String, String>> issue : viewers.entrySet()) {
            boolean changed = issue.getValue().keySet().removeIf(match);
            if (issue.getValue().isEmpty()) {
                viewers.remove(issue.getKey(), issue.getValue());
            }
            if (changed) {
                broadcastSoon(issue.getKey());
            }
        }
    }

    // A short wait gives the new subscriber time to be registered, so it also gets the list
    private void broadcastSoon(String issueId) {
        CompletableFuture.runAsync(() -> broadcast(issueId),
                CompletableFuture.delayedExecutor(300, TimeUnit.MILLISECONDS));
    }

    private void broadcast(String issueId) {
        Map<String, String> map = viewers.get(issueId);
        List<String> users = map == null
                ? List.of()
                : map.values().stream().distinct().sorted().toList();

        // User ids are hex text, so they are safe to put in JSON as they are
        String json = users.stream()
                .map(id -> "\"" + id + "\"")
                .collect(Collectors.joining(",", "{\"viewers\":[", "]}"));

        try {
            template.convertAndSend("/topic/issues/" + issueId + "/presence", json);
        } catch (RuntimeException e) {
            log.warn("Could not send the presence list", e);
        }
    }
}