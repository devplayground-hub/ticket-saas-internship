package com.example.jira.repository;

import java.util.List;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.example.jira.model.Attachment;

public interface AttachmentRepository extends MongoRepository<Attachment, String> {

    List<Attachment> findByIssueIdOrderByCreatedAtDesc(String issueId);

    void deleteByIssueId(String issueId);
}