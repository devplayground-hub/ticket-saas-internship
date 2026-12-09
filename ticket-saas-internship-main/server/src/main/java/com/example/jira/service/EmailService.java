package com.example.jira.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    private final JavaMailSender mailSender;
    private final String username;
    private final boolean logLinks;

    public EmailService(JavaMailSender mailSender,
                        @Value("${spring.mail.username:}") String username,
                        @Value("${app.mail.log-links:false}") boolean logLinks) {
        this.mailSender = mailSender;
        this.username = username;
        this.logLinks = logLinks;
    }

    public void send(String to, String subject, String text) {
        if (username == null || username.isBlank()) {
            if (logLinks) {
                // Local testing only: the email is printed here instead of being sent
                log.warn("MAIL IS NOT CONFIGURED. Email to {} | {} | {}", to, subject, text);
                return;
            }
            throw new IllegalStateException("Email is not configured");
        }

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(username);
        message.setTo(to);
        message.setSubject(subject);
        message.setText(text);
        mailSender.send(message);
    }
}