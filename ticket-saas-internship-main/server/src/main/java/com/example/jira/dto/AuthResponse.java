package com.example.jira.dto;

public record AuthResponse(
        String id,
        String name,
        String email,
        String role,
        String group,
        String avatar,
        String token) {
}