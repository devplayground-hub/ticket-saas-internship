package com.example.jira.controller;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.bson.types.ObjectId;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import com.example.jira.model.Issue;
import com.example.jira.repository.IssueRepository;

@RestController
@RequestMapping("/api/issues")
public class IssueController {

    private static final Set<String> VALID_STATUSES = Set.of("TODO", "IN_PROGRESS", "DONE");

    private final IssueRepository issueRepository;

    public IssueController(IssueRepository issueRepository) {
        this.issueRepository = issueRepository;
    }

    private ObjectId parseId(String id) {
        try {
            return new ObjectId(id);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid issue id");
        }
    }

    private Issue findIssue(String id) {
        return issueRepository.findById(parseId(id))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Issue not found"));
    }

    private void checkStatus(String status) {
        if (status == null || !VALID_STATUSES.contains(status)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Status must be TODO, IN_PROGRESS or DONE");
        }
    }

    // CREATE
    @PostMapping
    public Issue createIssue(@RequestBody Issue issue) {
        if (issue.getTitle() == null || issue.getTitle().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Title is required");
        }
        if (issue.getProjectId() == null || issue.getProjectId().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Project is required");
        }
        if (issue.getStatus() == null || issue.getStatus().isBlank()) {
            issue.setStatus("TODO");
        }
        checkStatus(issue.getStatus());
        if (issue.getComments() == null) {
            issue.setComments(new ArrayList<>());
        }
        return issueRepository.save(issue);
    }

    // GET BY PROJECT
    @GetMapping("/project/{projectId}")
    public List<Issue> getIssuesByProject(@PathVariable String projectId) {
        return issueRepository.findByProjectId(projectId);
    }

    // GET BY ID
    @GetMapping("/{id}")
    public Issue getIssueById(@PathVariable String id) {
        return findIssue(id);
    }

    // UPDATE
    @PutMapping("/{id}")
    public Issue updateIssue(@PathVariable String id, @RequestBody Issue updated) {
        Issue issue = findIssue(id);

        if (updated.getTitle() == null || updated.getTitle().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Title is required");
        }
        checkStatus(updated.getStatus());

        issue.setTitle(updated.getTitle());
        issue.setDescription(updated.getDescription());
        issue.setStatus(updated.getStatus());
        issue.setPriority(updated.getPriority());
        issue.setAssigneeId(updated.getAssigneeId());
        issue.setOrder(updated.getOrder());
        issue.setSprintId(updated.getSprintId());
        if (updated.getComments() != null) {
            issue.setComments(updated.getComments());
        }
        issue.setUpdatedAt(Instant.now());
        return issueRepository.save(issue);
    }

    // DELETE
    @DeleteMapping("/{id}")
    public void deleteIssue(@PathVariable String id) {
        Issue issue = findIssue(id);
        issueRepository.deleteById(issue.getObjectId());
    }
}