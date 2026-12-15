package com.example.jira.model;

import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "attachments")
public record Attachment(
        @Id String id,
        String issueId,
        String fileId,        // GridFS me file ki id
        String fileName,
        String contentType,
        long size,
        String uploadedBy,
        Instant createdAt) {
}