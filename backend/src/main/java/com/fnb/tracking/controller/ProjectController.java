package com.fnb.tracking.controller;

import com.fnb.tracking.dto.ProjectDTO;
import com.fnb.tracking.dto.StatusUpdateDTO;
import com.fnb.tracking.model.User;
import com.fnb.tracking.repository.UserRepository;
import com.fnb.tracking.security.JwtUtil;
import com.fnb.tracking.service.ProjectService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/projects")
@CrossOrigin(origins = "http://localhost:3000")
public class ProjectController {
    @Autowired
    private ProjectService projectService;
    
    @Autowired
    private JwtUtil jwtUtil;
    
    @Autowired
    private UserRepository userRepository;
    
    private Long getCurrentUserId(HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            throw new RuntimeException("Missing or invalid authorization header");
        }
        String token = authHeader.substring(7);
        String fNumber = jwtUtil.extractFNumber(token);
        User user = userRepository.findByFNumber(fNumber).orElseThrow();
        return user.getId();
    }
    
    @PostMapping
    public ResponseEntity<?> createProject(@RequestBody ProjectDTO dto, HttpServletRequest request) {
        try {
            Long userId = getCurrentUserId(request);
            String token = request.getHeader("Authorization").substring(7);
            String loggedByName = jwtUtil.extractDisplayName(token);
            ProjectDTO created = projectService.createProject(dto, userId, loggedByName);
            return ResponseEntity.ok(created);
        } catch (RuntimeException e) {
            // Handle duplicate project name error
            if (e.getMessage() != null && e.getMessage().contains("already exists")) {
                return ResponseEntity.status(400)
                    .body(Map.of("message", e.getMessage(), "error", "DUPLICATE_PROJECT_NAME"));
            }
            // Re-throw other exceptions
            throw e;
        }
    }
    
    @GetMapping
    public ResponseEntity<List<ProjectDTO>> getProjects(HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return ResponseEntity.status(401).build();
        }
        
        String token = authHeader.substring(7);
        String role = jwtUtil.extractRole(token);
        
        List<ProjectDTO> projects;
        if ("ADMIN".equals(role)) {
            projects = projectService.getAllProjects();
        } else {
            Long userId = getCurrentUserId(request);
            projects = projectService.getUserProjects(userId);
        }
        
        return ResponseEntity.ok(projects);
    }
    
    @GetMapping("/my-projects")
    public ResponseEntity<List<ProjectDTO>> getMyProjects(HttpServletRequest request) {
        // Always return user's own projects, regardless of role (for LogProject screen)
        Long userId = getCurrentUserId(request);
        List<ProjectDTO> projects = projectService.getUserProjects(userId);
        return ResponseEntity.ok(projects);
    }
    
    @GetMapping("/{id}")
    public ResponseEntity<ProjectDTO> getProject(@PathVariable Long id) {
        ProjectDTO project = projectService.getProjectById(id);
        return ResponseEntity.ok(project);
    }
    
    @GetMapping("/search/{projectId}")
    public ResponseEntity<ProjectDTO> getProjectByProjectId(@PathVariable String projectId) {
        ProjectDTO project = projectService.getProjectByProjectId(projectId);
        return ResponseEntity.ok(project);
    }
    
    @PutMapping("/{id}")
    public ResponseEntity<ProjectDTO> updateProject(@PathVariable Long id, @RequestBody ProjectDTO dto, HttpServletRequest request) {
        Long userId = getCurrentUserId(request);
        try {
            ProjectDTO updated = projectService.updateProject(id, dto, userId);
            return ResponseEntity.ok(updated);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().build();
        }
    }
    
    @PutMapping("/{id}/status")
    public ResponseEntity<ProjectDTO> updateStatus(@PathVariable Long id, @RequestBody StatusUpdateDTO statusUpdate, HttpServletRequest request) {
        Long adminId = getCurrentUserId(request);
        ProjectDTO updated = projectService.updateProjectStatus(id, statusUpdate, adminId);
        return ResponseEntity.ok(updated);
    }
    
    @DeleteMapping("/{id}")
    public ResponseEntity<ProjectDTO> deleteProject(@PathVariable Long id, @RequestBody DeleteProjectRequest deleteRequest, HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return ResponseEntity.status(401).build();
        }
        String token = authHeader.substring(7);
        String role = jwtUtil.extractRole(token);
        if (!"ADMIN".equals(role)) {
            return ResponseEntity.status(403).build();
        }
        Long adminId = getCurrentUserId(request);
        try {
            ProjectDTO deleted = projectService.deleteProject(id, deleteRequest.getDeletionReason(), adminId);
            return ResponseEntity.ok(deleted);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().build();
        }
    }
    
    @GetMapping("/deleted")
    public ResponseEntity<List<ProjectDTO>> getDeletedProjects(HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return ResponseEntity.status(401).build();
        }
        String token = authHeader.substring(7);
        String role = jwtUtil.extractRole(token);
        Long userId = getCurrentUserId(request);
        List<ProjectDTO> deletedProjects = projectService.getDeletedProjects(userId, role);
        return ResponseEntity.ok(deletedProjects);
    }
    
    @GetMapping("/my-deleted")
    public ResponseEntity<List<ProjectDTO>> getMyDeletedProjects(HttpServletRequest request) {
        // Always return user's own deleted projects, regardless of role (for LogProject screen)
        Long userId = getCurrentUserId(request);
        List<ProjectDTO> deletedProjects = projectService.getDeletedProjects(userId, "NORMAL_USER");
        return ResponseEntity.ok(deletedProjects);
    }
    
    public static class DeleteProjectRequest {
        private String deletionReason;
        
        public String getDeletionReason() {
            return deletionReason;
        }
        
        public void setDeletionReason(String deletionReason) {
            this.deletionReason = deletionReason;
        }
    }
}
