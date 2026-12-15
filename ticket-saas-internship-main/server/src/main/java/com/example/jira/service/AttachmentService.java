package com.example.jira.service;

import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.gridfs.GridFsTemplate;
import org.springframework.stereotype.Service;

import com.example.jira.model.Attachment;
import com.example.jira.repository.AttachmentRepository;

@Service
public class AttachmentService {

    private final AttachmentRepository attachmentRepository;
    private final GridFsTemplate gridFsTemplate;

    public AttachmentService(AttachmentRepository attachmentRepository,
                             GridFsTemplate gridFsTemplate) {
        this.attachmentRepository = attachmentRepository;
        this.gridFsTemplate = gridFsTemplate;
    }

    // Ek issue ki saari files (GridFS + records) hatao
    public void deleteAllForIssue(String issueId) {
        for (Attachment a : attachmentRepository.findByIssueIdOrderByCreatedAtDesc(issueId)) {
            gridFsTemplate.delete(new Query(Criteria.where("_id").is(new ObjectId(a.fileId()))));
        }
        attachmentRepository.deleteByIssueId(issueId);
    }
}