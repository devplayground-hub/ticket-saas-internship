package com.example.jira.controller;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.bson.types.ObjectId;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.example.jira.model.AuditLog;
import com.example.jira.model.Issue;
import com.example.jira.model.Project;
import com.example.jira.model.Sprint;
import com.example.jira.model.WorkLog;
import com.example.jira.repository.AuditLogRepository;
import com.example.jira.repository.IssueRepository;
import com.example.jira.repository.Projectrepository;
import com.example.jira.repository.SprintRepository;
import com.example.jira.repository.WorkLogRepository;
import com.example.jira.service.RealtimeService;

@RestController
@RequestMapping("/api")
public class WorkLogController {

    // "Today" is decided in Indian time, so logging today never looks like a future date
    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Kolkata");

    public record WorkLogRequest(String logDate, Double hours, String description) {
    }

    private final WorkLogRepository workLogRepository;
    private final IssueRepository issueRepository;
    private final Projectrepository projectrepository;
    private final SprintRepository sprintRepository;
    private final AuditLogRepository auditLogRepository;
    private final RealtimeService realtimeService;

    public WorkLogController(WorkLogRepository workLogRepository,
                             IssueRepository issueRepository,
                             Projectrepository projectrepository,
                             SprintRepository sprintRepository,
                             AuditLogRepository auditLogRepository,
                             RealtimeService realtimeService) {
        this.workLogRepository = workLogRepository;
        this.issueRepository = issueRepository;
        this.projectrepository = projectrepository;
        this.sprintRepository = sprintRepository;
        this.auditLogRepository = auditLogRepository;
        this.realtimeService = realtimeService;
    }

    private ObjectId parseId(String id, String label) {
        try {
            return new ObjectId(id);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid " + label + " id");
        }
    }

    private Issue findIssue(String id) {
        return issueRepository.findById(parseId(id, "issue"))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Issue not found"));
    }

    private Project findProject(String projectId) {
        return projectrepository.findById(parseId(projectId, "project"))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found"));
    }

    private WorkLog findWorkLog(String id) {
        return workLogRepository.findById(parseId(id, "time entry"))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Time entry not found"));
    }

    private boolean isProjectMember(Project project, String userId) {
        return userId.equals(project.getOwnerId())
                || (project.getMemberIds() != null && project.getMemberIds().contains(userId));
    }

    // Project owner, project members and the assignee of the issue
    private boolean canAccessIssue(Project project, Issue issue, String userId) {
        return isProjectMember(project, userId) || userId.equals(issue.getAssigneeId());
    }

    // Only the assignee of the issue or the project manager (owner) may change time entries
    private void checkCanModify(WorkLog log, String userId) {
        Issue issue = findIssue(log.getIssueId());
        Project project = findProject(issue.getProjectId());
        boolean isAssignee = userId.equals(issue.getAssigneeId());
        boolean isManager = userId.equals(project.getOwnerId());
        if (!isAssignee && !isManager) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only the assignee of this issue or the project manager can change time entries");
        }
    }

    private void requireConfirm(boolean confirm) {
        if (!confirm) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Please confirm this change (send confirm=true)");
        }
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    // One line that describes an entry, used in the audit log
    private String summary(WorkLog log) {
        return log.getLogDate() + " | " + log.getHours() + " h | " + log.getDescription();
    }

    private void audit(String action, WorkLog log, String userId, String before, String after) {
        AuditLog entry = new AuditLog();
        entry.setAction(action);
        entry.setEntityType("WORKLOG");
        entry.setEntityId(log.getId());
        entry.setIssueId(log.getIssueId());
        entry.setProjectId(log.getProjectId());
        entry.setUserId(userId);
        entry.setBefore(before);
        entry.setAfter(after);
        auditLogRepository.save(entry);
    }

    // Checks the entry and returns its date
    private LocalDate validate(WorkLogRequest req) {
        if (req.logDate() == null || req.logDate().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Date is required");
        }
        LocalDate date;
        try {
            date = LocalDate.parse(req.logDate().trim());
        } catch (DateTimeParseException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Date must look like 2026-12-06");
        }
        if (date.isAfter(LocalDate.now(APP_ZONE))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Future dates are not allowed");
        }

        if (req.hours() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Time spent is required");
        }
        if (req.hours() < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Time cannot be negative");
        }
        if (round2(req.hours()) <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Time must be greater than zero");
        }
        if (req.hours() > 24) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A single entry cannot be more than 24 hours");
        }

        if (req.description() == null || req.description().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Description of the work is required");
        }
        if (req.description().trim().length() > 500) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Description can be at most 500 characters");
        }
        return date;
    }

    // ADD A WORK LOG TO AN ISSUE
    @PostMapping("/issues/{issueId}/worklogs")
    public WorkLog addWorkLog(@PathVariable String issueId,
                              @RequestBody WorkLogRequest req,
                              @RequestAttribute("userId") String userId) {
        Issue issue = findIssue(issueId);
        Project project = findProject(issue.getProjectId());
        if (!canAccessIssue(project, issue, userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only project members can log time on this issue");
        }

        LocalDate date = validate(req);

        WorkLog log = new WorkLog();
        log.setIssueId(issue.getId());
        log.setProjectId(issue.getProjectId());
        log.setUserId(userId);
        log.setLogDate(date.toString());
        log.setHours(round2(req.hours()));
        log.setDescription(req.description().trim());

        WorkLog saved = workLogRepository.save(log);
        realtimeService.issueChanged("UPDATED", saved.getProjectId(), saved.getIssueId(), userId);
        return saved;
    }

    // LIST THE WORK LOGS OF AN ISSUE (with the total hours)
    @GetMapping("/issues/{issueId}/worklogs")
    public Map<String, Object> getIssueWorkLogs(@PathVariable String issueId,
                                                @RequestAttribute("userId") String userId) {
        Issue issue = findIssue(issueId);
        Project project = findProject(issue.getProjectId());
        if (!canAccessIssue(project, issue, userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only project members can see the time logs");
        }

        List<WorkLog> logs = workLogRepository
                .findByIssueIdOrderByLogDateDescCreatedAtDesc(issue.getId());
        double total = logs.stream().mapToDouble(WorkLog::getHours).sum();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("issueId", issue.getId());
        result.put("totalHours", round2(total));
        result.put("logs", logs);
        return result;
    }

    // EDIT A TIME ENTRY (needs confirm=true, recorded in the audit log)
    @PutMapping("/worklogs/{id}")
    public WorkLog updateWorkLog(@PathVariable String id,
                                 @RequestBody WorkLogRequest req,
                                 @RequestParam(defaultValue = "false") boolean confirm,
                                 @RequestAttribute("userId") String userId) {
        WorkLog log = findWorkLog(id);
        checkCanModify(log, userId);
        requireConfirm(confirm);

        LocalDate date = validate(req);

        String before = summary(log);
        log.setLogDate(date.toString());
        log.setHours(round2(req.hours()));
        log.setDescription(req.description().trim());
        log.setUpdatedAt(Instant.now());
        WorkLog saved = workLogRepository.save(log);

        audit("WORKLOG_UPDATED", saved, userId, before, summary(saved));
        realtimeService.issueChanged("UPDATED", saved.getProjectId(), saved.getIssueId(), userId);
        return saved;
    }

    // DELETE A TIME ENTRY (needs confirm=true, recorded in the audit log)
    @DeleteMapping("/worklogs/{id}")
    public Map<String, String> deleteWorkLog(@PathVariable String id,
                                             @RequestParam(defaultValue = "false") boolean confirm,
                                             @RequestAttribute("userId") String userId) {
        WorkLog log = findWorkLog(id);
        checkCanModify(log, userId);
        requireConfirm(confirm);

        String before = summary(log);
        workLogRepository.deleteById(log.getObjectId());

        audit("WORKLOG_DELETED", log, userId, before, "");
        realtimeService.issueChanged("UPDATED", log.getProjectId(), log.getIssueId(), userId);
        return Map.of("message", "Time entry deleted");
    }

    // AUDIT LOG OF THE TIME ENTRIES OF AN ISSUE (newest first)
    @GetMapping("/issues/{issueId}/worklogs/audit")
    public List<AuditLog> getWorkLogAudit(@PathVariable String issueId,
                                          @RequestAttribute("userId") String userId) {
        Issue issue = findIssue(issueId);
        Project project = findProject(issue.getProjectId());
        if (!canAccessIssue(project, issue, userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only project members can see the audit log");
        }
        return auditLogRepository.findByIssueIdOrderByCreatedAtDesc(issue.getId());
    }

    // TOTAL LOGGED HOURS OF A SPRINT (all issues in the sprint)
    @GetMapping("/sprints/{sprintId}/worklogs")
    public Map<String, Object> getSprintWorkLogs(@PathVariable String sprintId,
                                                 @RequestAttribute("userId") String userId) {
        Sprint sprint = sprintRepository.findById(parseId(sprintId, "sprint"))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Sprint not found"));
        Project project = findProject(sprint.getProjectId());
        if (!isProjectMember(project, userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only project members can see the sprint time logs");
        }

        Map<String, Issue> issuesById = issueRepository.findBySprintId(sprint.getId()).stream()
                .collect(Collectors.toMap(Issue::getId, Function.identity()));

        List<WorkLog> logs = issuesById.isEmpty()
                ? List.of()
                : workLogRepository.findByIssueIdIn(new ArrayList<>(issuesById.keySet()));

        Map<String, Double> hoursPerIssue = new LinkedHashMap<>();
        for (WorkLog log : logs) {
            hoursPerIssue.merge(log.getIssueId(), log.getHours(), Double::sum);
        }

        List<Map<String, Object>> rows = new ArrayList<>();
        double total = 0;
        for (Map.Entry<String, Double> entry : hoursPerIssue.entrySet()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("issueId", entry.getKey());
            row.put("title", issuesById.get(entry.getKey()).getTitle());
            row.put("hours", round2(entry.getValue()));
            rows.add(row);
            total += entry.getValue();
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("sprintId", sprint.getId());
        result.put("totalHours", round2(total));
        result.put("issues", rows);
        return result;
    }
}