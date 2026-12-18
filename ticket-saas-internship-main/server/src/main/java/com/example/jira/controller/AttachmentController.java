package com.example.jira.controller;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.bson.types.ObjectId;
import org.springframework.core.io.Resource;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.gridfs.GridFsResource;
import org.springframework.data.mongodb.gridfs.GridFsTemplate;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import com.example.jira.model.Attachment;
import com.example.jira.model.Issue;
import com.example.jira.repository.AttachmentRepository;
import com.example.jira.repository.IssueRepository;
import com.example.jira.service.NotificationService;
import com.example.jira.service.RealtimeService;
import com.mongodb.client.gridfs.model.GridFSFile;

@RestController
@RequestMapping("/api/issues/{issueId}/attachments")
public class AttachmentController {

    private static final long MAX_SIZE = 5 * 1024 * 1024; // 5 MB
    private static final Set<String> ALLOWED_TYPES = Set.of(
            "image/png", "image/jpeg", "image/gif", "application/pdf", "text/plain");

    private final AttachmentRepository attachmentRepository;
    private final IssueRepository issueRepository;
    private final GridFsTemplate gridFsTemplate;
    private final RealtimeService realtimeService;
    private final NotificationService notificationService;

    public AttachmentController(AttachmentRepository attachmentRepository,
                                IssueRepository issueRepository,
                                GridFsTemplate gridFsTemplate,
                                RealtimeService realtimeService,
                                NotificationService notificationService) {
        this.attachmentRepository = attachmentRepository;
        this.issueRepository = issueRepository;
        this.gridFsTemplate = gridFsTemplate;
        this.realtimeService = realtimeService;
        this.notificationService = notificationService;
    }

    private ObjectId parseId(String id) {
        try {
            return new ObjectId(id);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid id");
        }
    }

    private Issue findIssue(String issueId) {
        return issueRepository.findById(parseId(issueId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Issue not found"));
    }

    private Attachment findAttachment(String issueId, String attachmentId) {
        Attachment a = attachmentRepository.findById(attachmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Attachment not found"));
        if (!a.issueId().equals(issueId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Attachment not found");
        }
        return a;
    }

    // Remove any path and keep only a safe file name
    private String cleanName(String original) {
        String name = original == null ? "file" : original;
        name = name.replace("\\", "/");
        name = name.substring(name.lastIndexOf('/') + 1);
        name = name.replaceAll("[^A-Za-z0-9._ -]", "_");
        return name.isBlank() ? "file" : name;
    }

    // UPLOAD
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Attachment upload(@PathVariable String issueId,
                             @RequestParam("file") MultipartFile file,
                             @RequestAttribute("userId") String userId) throws IOException {
        Issue issue = findIssue(issueId);

        if (file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "File is empty");
        }
        if (file.getSize() > MAX_SIZE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "File is larger than 5 MB");
        }
        String type = file.getContentType();
        if (type == null || !ALLOWED_TYPES.contains(type)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Only PNG, JPG, GIF, PDF and TXT files are allowed");
        }

        String name = cleanName(file.getOriginalFilename());
        ObjectId fileId = gridFsTemplate.store(file.getInputStream(), name, type);

        Attachment saved = attachmentRepository.save(new Attachment(
                null, issueId, fileId.toHexString(), name, type,
                file.getSize(), userId, Instant.now()));

        realtimeService.issueChanged("UPDATED", issue.getProjectId(), issueId, userId);

        if (issue.getAssigneeId() != null) {
            notificationService.notifyUser(
                    issue.getAssigneeId(), userId, "ATTACHMENT",
                    "New file \"" + name + "\" added to \"" + issue.getTitle() + "\"",
                    issueId, issue.getProjectId());
        }

        return saved;
    }

    // LIST
    @GetMapping
    public List<Attachment> list(@PathVariable String issueId) {
        findIssue(issueId);
        return attachmentRepository.findByIssueIdOrderByCreatedAtDesc(issueId);
    }

    // DOWNLOAD
    @GetMapping("/{attachmentId}/download")
    public ResponseEntity<Resource> download(@PathVariable String issueId,
                                             @PathVariable String attachmentId) {
        Attachment a = findAttachment(issueId, attachmentId);

        GridFSFile gridFile = gridFsTemplate.findOne(
                new Query(Criteria.where("_id").is(new ObjectId(a.fileId()))));
        if (gridFile == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "File data not found");
        }
        GridFsResource resource = gridFsTemplate.getResource(gridFile);

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(a.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(a.fileName()).build().toString())
                .body(resource);
    }

    // DELETE: only the uploader or the issue reporter
    @DeleteMapping("/{attachmentId}")
    public void delete(@PathVariable String issueId,
                       @PathVariable String attachmentId,
                       @RequestAttribute("userId") String userId) {
        Issue issue = findIssue(issueId);
        Attachment a = findAttachment(issueId, attachmentId);

        boolean allowed = userId.equals(a.uploadedBy()) || userId.equals(issue.getReporterId());
        if (!allowed) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only the uploader or the issue reporter can delete this file");
        }

        gridFsTemplate.delete(new Query(Criteria.where("_id").is(new ObjectId(a.fileId()))));
        attachmentRepository.deleteById(a.id());

        realtimeService.issueChanged("UPDATED", issue.getProjectId(), issueId, userId);
    }
}