package com.example.jira.controller;

import java.security.Principal;
import java.util.regex.Pattern;

import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Controller;

@Controller
public class TypingController {

    private static final Pattern ISSUE_ID = Pattern.compile("^[0-9a-fA-F]{24}$");

    private final SimpMessagingTemplate template;

    public TypingController(SimpMessagingTemplate template) {
        this.template = template;
    }

    // The browser sends to /app/issues/{issueId}/typing.
    // The server says who is typing from the login token, never from the message.
    @MessageMapping("/issues/{issueId}/typing")
    public void typing(@DestinationVariable String issueId, Principal principal) {
        if (principal == null || !ISSUE_ID.matcher(issueId).matches()) {
            return;
        }
        template.convertAndSend("/topic/issues/" + issueId + "/typing",
                "{\"userId\":\"" + principal.getName() + "\"}");
    }
}