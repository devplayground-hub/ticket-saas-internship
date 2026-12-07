package com.example.jira.dto;

import java.time.Instant;

public record AuthResponse(
        String id,
        String name,
        String email,
        String role,
        String group,
        String avatar,
        String phone,
        Instant createdAt,
        String token) {
}