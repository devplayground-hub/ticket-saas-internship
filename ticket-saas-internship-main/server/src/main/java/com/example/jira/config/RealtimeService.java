package com.example.jira.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

@Service
public class RealtimeService {

    private static final Logger log = LoggerFactory.getLogger(RealtimeService.class);

    private final SimpMessagingTemplate template;

    public RealtimeService(SimpMessagingTemplate template) {
        this.template = template;
    }

    // type is CREATED, UPDATED or DELETED. Only ids are sent, never ticket data:
    // the browser loads the fresh data itself through the normal (secured) REST API.
    public void issueChanged(String type, String projectId, String issueId, String actorId) {
        if (projectId == null || projectId.isBlank()) {
            return;
        }
        String json = "{\"type\":\"" + type + "\""
                + ",\"projectId\":\"" + projectId + "\""
                + ",\"issueId\":\"" + (issueId == null ? "" : issueId) + "\""
                + ",\"actorId\":\"" + (actorId == null ? "" : actorId) + "\"}";
        try {
            template.convertAndSend("/topic/projects/" + projectId, json);
        } catch (RuntimeException e) {
            // A realtime problem must never break the normal save
            log.warn("Could not send the realtime event", e);
        }
    }
}