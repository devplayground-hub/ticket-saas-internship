package com.example.jira.repository;

import com.example.jira.model.Issue;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.List;

public interface IssueRepository extends MongoRepository<Issue, ObjectId> {

    List<Issue> findByProjectId(String projectId);
    List<Issue> findByParentId(String parentId);

    // Issues that list the given issue in their blockedByIds
    @Query("{ 'blockedByIds': ?0 }")
    List<Issue> findBlockedBy(String blockerId);
    List<Issue> findBySprintId(String sprintId);
}


