package com.example.jira.controller;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.bson.types.ObjectId;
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
import com.example.jira.model.Project;
import com.example.jira.repository.AttachmentRepository;
import com.example.jira.repository.IssueRepository;
import com.example.jira.repository.Projectrepository;
import com.example.jira.service.AttachmentValidator;
import com.example.jira.service.RealtimeService;

@RestController
@RequestMapping("/api")
public class AttachmentController {

    private final AttachmentRepository attachmentRepository;
    private final IssueRepository issueRepository;
    private final Projectrepository projectrepository;
    private final AttachmentValidator validator;
    private final RealtimeService realtimeService;

    public AttachmentController(AttachmentRepository attachmentRepository,
                                IssueRepository issueRepository,
                                Projectrepository projectrepository,
                                AttachmentValidator validator,
                                RealtimeService realtimeService) {
        this.attachmentRepository = attachmentRepository;
        this.issueRepository = issueRepository;
        this.projectrepository = projectrepository;
        this.validator = validator;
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

    private Attachment findAttachment(String id) {
        return attachmentRepository.findById(parseId(id, "attachment"))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Attachment not found"));
    }

    // Project owner, project members and the assignee of the issue
    private Project requireAccess(Issue issue, String userId) {
        Project project = findProject(issue.getProjectId());
        boolean isMember = userId.equals(project.getOwnerId())
                || (project.getMemberIds() != null && project.getMemberIds().contains(userId));
        if (!isMember && !userId.equals(issue.getAssigneeId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only project members can use the attachments of this issue");
        }
        return project;
    }

    // UPLOAD A FILE TO AN ISSUE
    @PostMapping(value = "/issues/{issueId}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Attachment upload(@PathVariable String issueId,
                             @RequestParam("file") MultipartFile file,
                             @RequestAttribute("userId") String userId) {
        Issue issue = findIssue(issueId);
        requireAccess(issue, userId);

        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Please choose a file");
        }
        if (file.getSize() > AttachmentValidator.MAX_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "File must be 5 MB or smaller");
        }
        if (attachmentRepository.countByIssueId(issue.getId()) >= AttachmentValidator.MAX_PER_ISSUE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A ticket can have at most " + AttachmentValidator.MAX_PER_ISSUE + " attachments");
        }

        String name = validator.cleanName(file.getOriginalFilename());
        String ext = validator.extensionOf(name);

        byte[] data;
        try {
            data = file.getBytes();
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Could not read the file");
        }
        validator.checkContent(ext, data);

        Attachment attachment = new Attachment();
        attachment.setIssueId(issue.getId());
        attachment.setProjectId(issue.getProjectId());
        attachment.setUploadedBy(userId);
        attachment.setFileName(name);
        // The type comes from our own list, never from what the browser said
        attachment.setContentType(validator.contentTypeFor(ext));
        attachment.setSize(data.length);
        attachment.setData(data);

        Attachment saved = attachmentRepository.save(attachment);
        realtimeService.issueChanged("UPDATED", issue.getProjectId(), issue.getId(), userId);
        return saved;
    }

    // LIST THE FILES OF AN ISSUE (newest first, without the file bytes)
    @GetMapping("/issues/{issueId}/attachments")
    public List<Attachment> list(@PathVariable String issueId,
                                 @RequestAttribute("userId") String userId) {
        Issue issue = findIssue(issueId);
        requireAccess(issue, userId);
        return attachmentRepository.findInfoByIssueId(issue.getId());
    }

    // DOWNLOAD A FILE (always as a download, never opened inside the browser)
    @GetMapping("/attachments/{id}/download")
    public ResponseEntity<byte[]> download(@PathVariable String id,
                                           @RequestAttribute("userId") String userId) {
        Attachment attachment = findAttachment(id);
        requireAccess(findIssue(attachment.getIssueId()), userId);

        if (attachment.getData() == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "File not found");
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(attachment.getContentType()));
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(attachment.getFileName(), StandardCharsets.UTF_8)
                .build());
        headers.setContentLength(attachment.getData().length);
        // The browser must trust our content type and must not guess another one
        headers.set("X-Content-Type-Options", "nosniff");
        headers.setCacheControl("private, no-store");

        return ResponseEntity.ok().headers(headers).body(attachment.getData());
    }

    // DELETE A FILE (only the person who uploaded it, or the project manager)
    @DeleteMapping("/attachments/{id}")
    public Map<String, String> delete(@PathVariable String id,
                                      @RequestAttribute("userId") String userId) {
        Attachment attachment = findAttachment(id);
        Issue issue = findIssue(attachment.getIssueId());
        Project project = requireAccess(issue, userId);

        boolean isUploader = userId.equals(attachment.getUploadedBy());
        boolean isManager = userId.equals(project.getOwnerId());
        if (!isUploader && !isManager) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only the person who uploaded this file or the project manager can delete it");
        }

        attachmentRepository.deleteById(attachment.getObjectId());
        realtimeService.issueChanged("UPDATED", issue.getProjectId(), issue.getId(), userId);
        return Map.of("message", "Attachment deleted");
    }
}