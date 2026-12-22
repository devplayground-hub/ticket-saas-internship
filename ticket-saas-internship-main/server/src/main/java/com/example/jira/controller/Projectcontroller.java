package com.example.jira.controller;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.RequestAttribute;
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

import com.example.jira.dto.ProjectResponse;
import com.example.jira.model.Project;
import com.example.jira.model.User;
import com.example.jira.repository.Projectrepository;
import com.example.jira.repository.UserRepository; 

@RestController
@RequestMapping("/api/projects")
public class Projectcontroller {

    private final Projectrepository projectrepository;
    private final UserRepository userRepository;

    public Projectcontroller(Projectrepository projectrepository, UserRepository userRepository) {
        this.projectrepository = projectrepository;
        this.userRepository = userRepository;
    }

    @PostMapping
    public Project createProject(@RequestBody Project project) {
        // Never store a null member list
        if (project.getMemberIds() == null) {
            project.setMemberIds(new ArrayList<>());
        }
        // The owner is always a member of the project
        if (project.getOwnerId() != null && !project.getMemberIds().contains(project.getOwnerId())) {
            project.getMemberIds().add(project.getOwnerId());
        }
        return projectrepository.save(project);
    }

     @GetMapping
     public List<Project> getAllProjects(@RequestAttribute("userId") String userId) {
        return projectrepository.findAll().stream()
            .filter(p -> userId.equals(p.getOwnerId())
                    || (p.getMemberIds() != null && p.getMemberIds().contains(userId)))
            .toList();
        }

    @GetMapping("/{id}")
    public ProjectResponse getProjectById(@PathVariable String id) {
        Project project = projectrepository.findById(new ObjectId(id))
                .orElseThrow(() -> new RuntimeException("Project not found"));

        // Fetch owner (ownerId can be missing)
        User owner = null;
        if (project.getOwnerId() != null) {
            owner = userRepository.findById(new ObjectId(project.getOwnerId()))
                    .orElse(null);
        }

        // Fetch members (memberIds can be missing)
        List<String> memberIds = project.getMemberIds() != null
                ? project.getMemberIds()
                : new ArrayList<>();

        List<ObjectId> memberObjectIds = memberIds.stream()
                .map(ObjectId::new)
                .toList();

        List<User> members = userRepository.findByIdIn(memberObjectIds);

        return new ProjectResponse(
                project.getId(),
                project.getName(),
                project.getDescription(),
                owner,
                members);
    }

    @PutMapping("/{id}")
    public Project updaProject(@PathVariable String id, @RequestBody Project updated) {
        Project project = projectrepository.findById(new ObjectId(id))
                .orElseThrow(() -> new RuntimeException("project not found"));

        project.setName(updated.getName());
        project.setDescription(updated.getDescription());
        if (updated.getMemberIds() != null) {
            project.setMemberIds(updated.getMemberIds());
        }
                
        if (project.getName() == null || project.getName().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Project name is required");
        }
        if (project.getKey() == null || !project.getKey().matches("[A-Za-z]{1,5}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Project key must be 1 to 5 letters");
        }
        return projectrepository.save(project);
    }

    @PostMapping("/{id}/members")
public Project addMemberByEmail(@PathVariable String id,
                                @RequestBody Map<String, String> body,
                                @RequestAttribute("userId") String userId) {
    Project project = projectrepository.findById(new ObjectId(id))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found"));

    // Sirf project ka owner member jod sakta hai
    if (project.getOwnerId() != null && !project.getOwnerId().equals(userId)) {
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the project owner can add members");
    }

    String email = body.get("email") == null ? "" : body.get("email").trim();
    if (email.isBlank()) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Email is required");
    }

    User user = userRepository.findByEmail(email)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No user with this email"));

    List<String> members = project.getMemberIds() == null
            ? new ArrayList<>()
            : new ArrayList<>(project.getMemberIds());
    if (!members.contains(user.getId())) {
        members.add(user.getId());
    }
    project.setMemberIds(members);
    return projectrepository.save(project);
}

    @DeleteMapping("/{id}")
    public void deleteproject(@PathVariable String id) {
        projectrepository.deleteById(new ObjectId(id));
    }

}