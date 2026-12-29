package com.example.jira.repository;

import java.util.List;

import org.bson.types.ObjectId;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import com.example.jira.model.Attachment;

public interface AttachmentRepository extends MongoRepository<Attachment, ObjectId> {

    // The list leaves out the file bytes ('data': 0), so it stays fast
    @Query(value = "{ 'issueId': ?0 }", fields = "{ 'data': 0 }", sort = "{ 'createdAt': -1 }")
    List<Attachment> findInfoByIssueId(String issueId);

    long countByIssueId(String issueId);

    void deleteByIssueId(String issueId);
}