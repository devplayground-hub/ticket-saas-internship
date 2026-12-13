package com.example.jira.service;

import java.util.Set;
import java.util.concurrent.CompletableFuture;

import org.bson.types.ObjectId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.example.jira.model.Notification;
import com.example.jira.repository.NotificationRepository;
import com.example.jira.repository.UserRepository;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final EmailService emailService;
    private final String frontendUrl;

    public NotificationService(NotificationRepository notificationRepository,
                               UserRepository userRepository,
                               EmailService emailService,
                               @Value("${app.frontend-url}") String frontendUrl) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.emailService = emailService;
        this.frontendUrl = frontendUrl;
    }

    // Ek insaan ko notify karo
    public void notifyUser(String recipientId, String actorId, String type,
                           String message, String issueId, String projectId) {
        if (recipientId == null || recipientId.isBlank()) return;
        if (recipientId.equals(actorId)) return; // khud ko notification nahi

        Notification n = new Notification();
        n.setUserId(recipientId);
        n.setType(type);
        n.setMessage(message);
        n.setIssueId(issueId);
        n.setProjectId(projectId);
        notificationRepository.save(n);

        sendEmailAsync(recipientId, message);
    }

    // Kai logo ko ek saath (duplicate nahi jayega kyunki Set hai)
    public void notifyUsers(Set<String> recipientIds, String actorId, String type,
                            String message, String issueId, String projectId) {
        for (String id : recipientIds) {
            notifyUser(id, actorId, type, message, issueId, projectId);
        }
    }

    private void sendEmailAsync(String recipientId, String message) {
        CompletableFuture.runAsync(() -> {
            try {
                userRepository.findById(new ObjectId(recipientId)).ifPresent(u -> {
                    if (u.getEmail() != null && !u.getEmail().isBlank()) {
                        emailService.send(
                                u.getEmail(),
                                "Jira Clone: " + message,
                                message + "\n\nOpen the board: " + frontendUrl);
                    }
                });
            } catch (Exception e) {
                // email fail hone se kaam nahi rukna chahiye
                log.warn("Notification email failed: {}", e.getMessage());
            }
        });
    }
}