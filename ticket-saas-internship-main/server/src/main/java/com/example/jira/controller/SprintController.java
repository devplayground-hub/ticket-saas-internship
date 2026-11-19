package com.example.jira.controller;

import java.time.Instant;
import java.util.List;

import org.bson.types.ObjectId;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.example.jira.model.Issue;
import com.example.jira.model.Sprint;
import com.example.jira.repository.IssueRepository;
import com.example.jira.repository.SprintRepository;

@RestController
@RequestMapping("/api/sprints")
public class SprintController {

    private final SprintRepository sprintRepository;
    private final IssueRepository issueRepository;

    public SprintController(
            SprintRepository sprintRepository,
            IssueRepository issueRepository) {
        this.sprintRepository = sprintRepository;
        this.issueRepository = issueRepository;
    }

    // Convert a text id to an ObjectId, or return a clear 400 error
    private ObjectId parseId(String id, String label) {
        try {
            return new ObjectId(id);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid " + label + " id");
        }
    }

    private Sprint findSprint(String id) {
        return sprintRepository.findById(parseId(id, "sprint"))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Sprint not found"));
    }

    // =========================
    // CREATE SPRINT
    // =========================
    @PostMapping
    public Sprint createSprint(@RequestBody Sprint sprint) {
        if (sprint.getName() == null || sprint.getName().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Sprint name is required");
        }
        if (sprint.getProjectId() == null || sprint.getProjectId().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Project is required");
        }
        sprint.setStatus("PLANNED");
        return sprintRepository.save(sprint);
    }

    // =========================
    // GET SPRINTS BY PROJECT
    // =========================
    @GetMapping("/project/{projectId}")
    public List<Sprint> getSprintsByProject(@PathVariable String projectId) {
        return sprintRepository.findByProjectId(projectId);
    }

    // =========================
    // START SPRINT
    // =========================
    @PutMapping("/{id}/start")
    public Sprint startSprint(@PathVariable String id) {
        Sprint sprint = findSprint(id);

        if ("ACTIVE".equals(sprint.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Sprint is already active");
        }
        if ("COMPLETED".equals(sprint.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A completed sprint cannot be started again");
        }

        sprint.setStatus("ACTIVE");
        sprint.setStartDate(Instant.now());

        return sprintRepository.save(sprint);
    }

    // =========================
    // COMPLETE SPRINT
    // =========================
    @PutMapping("/{id}/complete")
    public Sprint completeSprint(@PathVariable String id) {
        Sprint sprint = findSprint(id);

        if (!"ACTIVE".equals(sprint.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only an active sprint can be completed");
        }

        sprint.setStatus("COMPLETED");
        sprint.setEndDate(Instant.now());

        return sprintRepository.save(sprint);
    }

    // =========================
    // UPDATE SPRINT DETAILS
    // =========================
    @PutMapping("/{id}")
    public Sprint updateSprint(
            @PathVariable String id,
            @RequestBody Sprint updated) {

        Sprint sprint = findSprint(id);

        if (updated.getName() == null || updated.getName().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Sprint name is required");
        }

        sprint.setName(updated.getName());
        sprint.setGoal(updated.getGoal());
        sprint.setStartDate(updated.getStartDate());
        sprint.setEndDate(updated.getEndDate());

        return sprintRepository.save(sprint);
    }

    // =========================
    // DELETE SPRINT
    // =========================
    @DeleteMapping("/{id}")
    public void deleteSprint(@PathVariable String id) {
        Sprint sprint = findSprint(id);
        sprintRepository.deleteById(sprint.getObjectId());
    }

    // =========================
    // ASSIGN ISSUE TO SPRINT
    // =========================
    @PutMapping("/{sprintId}/issues/{issueId}")
    public Issue addIssueToSprint(
            @PathVariable String sprintId,
            @PathVariable String issueId) {

        // The sprint must exist
        findSprint(sprintId);

        Issue issue = issueRepository.findById(parseId(issueId, "issue"))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Issue not found"));

        issue.setUpdatedAt(Instant.now());
        if (issue.getParentId() != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "A subtask follows the sprint of its parent");
        }
        issue.setSprintId(sprintId);

                 Issue saved = issueRepository.save(issue);

        // Move the subtasks together with their parent
        for (Issue sub : issueRepository.findByParentId(saved.getId())) {
            sub.setSprintId(sprintId);
            sub.setUpdatedAt(Instant.now());
            issueRepository.save(sub);
        }
        return saved;
    }
}