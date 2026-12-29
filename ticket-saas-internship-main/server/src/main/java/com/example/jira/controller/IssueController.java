package com.example.jira.controller;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.bson.types.ObjectId;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.example.jira.model.Issue;
import com.example.jira.model.Notification;
import com.example.jira.repository.AttachmentRepository;
import com.example.jira.repository.IssueRepository;
import com.example.jira.repository.NotificationRepository;
import com.example.jira.service.AttachmentService;
import com.example.jira.service.NotificationService;
import com.example.jira.service.RealtimeService;

@RestController
@RequestMapping("/api/issues")
public class IssueController {

    private static final Set<String> VALID_STATUSES = Set.of("TODO", "IN_PROGRESS", "DONE");

    @Autowired
    private AttachmentRepository attachmentRepository;

    private final IssueRepository issueRepository;
    private final NotificationRepository notificationRepository;
    private final RealtimeService realtimeService;
    private final NotificationService notificationService;
    private final AttachmentService attachmentService;

    public IssueController(IssueRepository issueRepository,
                           NotificationRepository notificationRepository,
                           RealtimeService realtimeService,
                           NotificationService notificationService,
                           AttachmentService attachmentService) {
        this.issueRepository = issueRepository;
        this.notificationRepository = notificationRepository;
        this.realtimeService = realtimeService;
        this.notificationService = notificationService;
        this.attachmentService = attachmentService;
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

    // Returns the blocking issues that are not Done yet
    private List<Issue> openBlockers(Issue issue) {
        List<String> ids = issue.getBlockedByIds() == null ? List.of() : issue.getBlockedByIds();
        List<ObjectId> objectIds = ids.stream().map(this::parseId).toList();

        List<Issue> blockers = new ArrayList<>();
        issueRepository.findAllById(objectIds).forEach(blockers::add);

        return blockers.stream()
                .filter(b -> !"DONE".equals(b.getStatus()))
                .toList();
    }

    // True if "targetId" is already blocking "start", directly or through other issues
    private boolean dependsOn(Issue start, String targetId) {
        Set<String> visited = new HashSet<>();
        Deque<Issue> stack = new ArrayDeque<>();
        stack.push(start);

        while (!stack.isEmpty()) {
            Issue current = stack.pop();
            if (current.getBlockedByIds() == null) {
                continue;
            }
            for (String id : current.getBlockedByIds()) {
                if (id.equals(targetId)) {
                    return true;
                }
                if (visited.add(id)) {
                    issueRepository.findById(parseId(id)).ifPresent(stack::push);
                }
            }
        }
        return false;
    }

    // Tell the assignee of every waiting issue that one of its blockers is Done
    private void notifyUnblocked(Issue done) {
        for (Issue waiting : issueRepository.findBlockedBy(done.getId())) {
            if (waiting.getAssigneeId() == null || waiting.getAssigneeId().isBlank()) {
                continue;
            }

            int stillOpen = openBlockers(waiting).size();
            String message = "\"" + done.getTitle() + "\" is Done. ";
            message += stillOpen == 0
                    ? "\"" + waiting.getTitle() + "\" is ready to start"
                    : "\"" + waiting.getTitle() + "\" still waits for " + stillOpen + " more issue(s)";

            Notification n = new Notification();
            n.setUserId(waiting.getAssigneeId());
            n.setIssueId(waiting.getId());
            n.setProjectId(waiting.getProjectId());
            n.setMessage(message);
            notificationRepository.save(n);
        }
    }

    // Move all subtasks of a parent into the parent's sprint
    private void moveSubtasks(Issue parent) {
        for (Issue sub : issueRepository.findByParentId(parent.getId())) {
            sub.setSprintId(parent.getSprintId());
            sub.setUpdatedAt(Instant.now());
            issueRepository.save(sub);
        }
    }

    // CREATE (a normal issue or a subtask)
    @PostMapping
    public Issue createIssue(@RequestBody Issue issue, @RequestAttribute("userId") String userId) {
        if (issue.getTitle() == null || issue.getTitle().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Title is required");
        }

        if (issue.getParentId() != null && issue.getParentId().isBlank()) {
            issue.setParentId(null);
        }

        if (issue.getParentId() != null) {
            // Subtask: it always belongs to the project and sprint of its parent
            Issue parent = findIssue(issue.getParentId());
            if (parent.getParentId() != null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "A subtask cannot have its own subtasks");
            }

            if ("DONE".equals(parent.getStatus())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Reopen the parent issue before adding a new subtask");
            }

            issue.setProjectId(parent.getProjectId());
            issue.setSprintId(parent.getSprintId());
        } else if (issue.getProjectId() == null || issue.getProjectId().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Project is required");
        }

        if (issue.getStatus() == null || issue.getStatus().isBlank()) {
            issue.setStatus("TODO");
        }
        checkStatus(issue.getStatus());

        if (issue.getComments() == null) {
            issue.setComments(new ArrayList<>());
        }

        // The reporter is the logged-in user (taken from the token)
        issue.setReporterId(userId);

        Issue saved = issueRepository.save(issue);

        // Notify the assignee (nothing is sent if the creator assigned it to themselves)
        notificationService.notifyUser(
                saved.getAssigneeId(), userId, "ASSIGNED",
                "You were assigned \"" + saved.getTitle() + "\"",
                saved.getId(), saved.getProjectId());

        realtimeService.issueChanged("CREATED", saved.getProjectId(), saved.getId(), userId);
        return saved;
    }

    // GET BY PROJECT
    @GetMapping("/project/{projectId}")
    public List<Issue> getIssuesByProject(@PathVariable String projectId) {
        return issueRepository.findByProjectId(projectId);
    }

    // GET SUBTASKS OF A PARENT
    @GetMapping("/{id}/subtasks")
    public List<Issue> getSubtasks(@PathVariable String id) {
        findIssue(id);
        return issueRepository.findByParentId(id);
    }

    // GET BY ID
    @GetMapping("/{id}")
    public Issue getIssueById(@PathVariable String id) {
        return findIssue(id);
    }

    // UPDATE
    @PutMapping("/{id}")
    public Issue updateIssue(@PathVariable String id,
                             @RequestBody Issue updated,
                             @RequestAttribute("userId") String userId) {
        Issue issue = findIssue(id);

        if (updated.getTitle() == null || updated.getTitle().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Title is required");
        }
        checkStatus(updated.getStatus());

        // A parent cannot be Done while some of its subtasks are not Done
        if ("DONE".equals(updated.getStatus()) && issue.getParentId() == null) {
            List<Issue> subtasks = issueRepository.findByParentId(issue.getId());
            long openCount = subtasks.stream()
                    .filter(s -> !"DONE".equals(s.getStatus()))
                    .count();
            if (openCount > 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Complete all " + openCount + " open subtask(s) before marking this issue as Done");
            }
        }

        // An issue cannot be started or finished while a blocking issue is not Done
        boolean statusChanged = !Objects.equals(updated.getStatus(), issue.getStatus());
        if (statusChanged && !"TODO".equals(updated.getStatus())) {
            List<Issue> open = openBlockers(issue);
            if (!open.isEmpty()) {
                String names = open.stream()
                        .map(Issue::getTitle)
                        .collect(Collectors.joining(", "));
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Blocked by: " + names + ". Complete them first");
            }
        }

        // Remember the old values so we can tell what changed (for notifications)
        String oldAssigneeId = issue.getAssigneeId();
        int oldCommentCount = issue.getComments() == null ? 0 : issue.getComments().size();

        issue.setTitle(updated.getTitle());
        issue.setDescription(updated.getDescription());
        issue.setStatus(updated.getStatus());
        issue.setPriority(updated.getPriority());
        issue.setAssigneeId(updated.getAssigneeId());
        issue.setOrder(updated.getOrder());

        String oldSprintId = issue.getSprintId();
        if (issue.getParentId() != null) {
            // A subtask always follows the sprint of its parent
            issue.setSprintId(findIssue(issue.getParentId()).getSprintId());
        } else {
            issue.setSprintId(updated.getSprintId());
        }

        if (updated.getComments() != null) {
            issue.setComments(updated.getComments());
        }
        issue.setUpdatedAt(Instant.now());

        Issue saved = issueRepository.save(issue);

        // If this issue just became Done, tell the people waiting for it
        if (statusChanged && "DONE".equals(saved.getStatus())) {
            notifyUnblocked(saved);
        }

        // If a parent moved to another sprint, its subtasks move with it
        if (saved.getParentId() == null && !Objects.equals(oldSprintId, saved.getSprintId())) {
            moveSubtasks(saved);
        }

        // ---- Notifications: reporter and assignee ----
        Set<String> people = new HashSet<>();
        people.add(saved.getReporterId());
        people.add(saved.getAssigneeId());

        // 1) New assignee
        if (saved.getAssigneeId() != null
                && !Objects.equals(oldAssigneeId, saved.getAssigneeId())) {
            notificationService.notifyUser(
                    saved.getAssigneeId(), userId, "ASSIGNED",
                    "You were assigned \"" + saved.getTitle() + "\"",
                    saved.getId(), saved.getProjectId());
        }

        // 2) Status changed
        if (statusChanged) {
            notificationService.notifyUsers(
                    people, userId, "STATUS_CHANGED",
                    "\"" + saved.getTitle() + "\" moved to " + saved.getStatus(),
                    saved.getId(), saved.getProjectId());
        }

        // 3) New comment
        int newCommentCount = saved.getComments() == null ? 0 : saved.getComments().size();
        if (newCommentCount > oldCommentCount) {
            notificationService.notifyUsers(
                    people, userId, "COMMENT",
                    "New comment on \"" + saved.getTitle() + "\"",
                    saved.getId(), saved.getProjectId());
        }

        realtimeService.issueChanged("UPDATED", saved.getProjectId(), saved.getId(), userId);
        return saved;
    }

    // DELETE (deleting a parent also deletes its subtasks and all their attachments)
    @DeleteMapping("/{id}")
    public void deleteIssue(@PathVariable String id,
                            @RequestAttribute("userId") String userId) {
        Issue issue = findIssue(id);
        String projectId = issue.getProjectId();

        List<Issue> subtasks = issueRepository.findByParentId(issue.getId());
        for (Issue s : subtasks) {
            attachmentService.deleteAllForIssue(s.getId());
        }
        attachmentService.deleteAllForIssue(issue.getId());

        issueRepository.deleteAll(subtasks);
        issueRepository.deleteById(issue.getObjectId());
        realtimeService.issueChanged("DELETED", projectId, id, userId);
    }

    // ADD A DEPENDENCY: issue {id} is blocked by issue {blockerId}
    @PostMapping("/{id}/blockers/{blockerId}")
    public Issue addBlocker(@PathVariable String id,
                            @PathVariable String blockerId,
                            @RequestAttribute("userId") String userId) {
        Issue issue = findIssue(id);
        Issue blocker = findIssue(blockerId);

        if (issue.getId().equals(blocker.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An issue cannot block itself");
        }
        if (!Objects.equals(issue.getProjectId(), blocker.getProjectId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Both issues must be in the same project");
        }

        // A parent and its own subtask cannot block each other (they would wait for each other forever)
        if (Objects.equals(issue.getParentId(), blocker.getId())
                || Objects.equals(blocker.getParentId(), issue.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A parent issue and its subtask cannot block each other");
        }

        List<String> ids = issue.getBlockedByIds() == null
                ? new ArrayList<>()
                : new ArrayList<>(issue.getBlockedByIds());

        if (ids.contains(blocker.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This dependency already exists");
        }

        // Block circular dependencies (A blocks B, B blocks C, C blocks A)
        if (dependsOn(blocker, issue.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Circular dependency: \"" + blocker.getTitle()
                            + "\" is already blocked by \"" + issue.getTitle() + "\"");
        }

        // A started issue cannot get a new blocker that is still open
        if (!"TODO".equals(issue.getStatus()) && !"DONE".equals(blocker.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "This issue has already started, so it cannot get an open blocker");
        }

        ids.add(blocker.getId());
        issue.setBlockedByIds(ids);
        issue.setUpdatedAt(Instant.now());

        Issue saved = issueRepository.save(issue);
        realtimeService.issueChanged("UPDATED", saved.getProjectId(), saved.getId(), userId);
        return saved;
    }

    // REMOVE A DEPENDENCY
    @DeleteMapping("/{id}/blockers/{blockerId}")
    public Issue removeBlocker(@PathVariable String id,
                               @PathVariable String blockerId,
                               @RequestAttribute("userId") String userId) {
        Issue issue = findIssue(id);

        List<String> ids = issue.getBlockedByIds() == null
                ? new ArrayList<>()
                : new ArrayList<>(issue.getBlockedByIds());
        ids.remove(blockerId);

        issue.setBlockedByIds(ids);
        issue.setUpdatedAt(Instant.now());

        Issue saved = issueRepository.save(issue);
        realtimeService.issueChanged("UPDATED", saved.getProjectId(), saved.getId(), userId);
        return saved;
    }
}