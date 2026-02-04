package com.fnb.tracking.service;

import com.fnb.tracking.dto.*;
import com.fnb.tracking.model.Log;
import com.fnb.tracking.model.User;
import com.fnb.tracking.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class UserService {
    @Autowired
    private UserRepository userRepository;
    
    @Autowired
    private LogRepository logRepository;
    
    @Autowired
    private ProjectService projectService;
    
    @Autowired
    private ChangeRequestService changeRequestService;
    
    public UserDTO createUser(UserDTO dto) {
        if (userRepository.existsByFNumber(dto.getFNumber())) {
            throw new RuntimeException("F-number already exists");
        }
        
        User user = new User();
        user.setFNumber(dto.getFNumber());
        // Password not needed - authentication handled by LDAP
        user.setRole(User.Role.valueOf(dto.getRole()));
        user.setIsActive(dto.getIsActive() != null ? dto.getIsActive() : true);
        user.setEmail(dto.getEmail()); // Save email
        
        user = userRepository.save(user);
        return convertToDTO(user);
    }
    
    public List<UserDTO> getAllUsers() {
        return userRepository.findAll().stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }
    
    public UserDTO updateUser(Long id, UserDTO dto) {
        User user = userRepository.findById(id).orElseThrow();
        user.setRole(User.Role.valueOf(dto.getRole()));
        user.setIsActive(dto.getIsActive());
        user.setEmail(dto.getEmail()); // Update email
        user = userRepository.save(user);
        return convertToDTO(user);
    }
    
    public void deleteUser(Long id) {
        User user = userRepository.findById(id).orElseThrow();
        userRepository.delete(user);
    }
    
    public UserDetailsDTO getUserDetails(Long userId) {
        User user = userRepository.findById(userId).orElseThrow(() -> new RuntimeException("User not found with ID: " + userId));
        UserDetailsDTO details = new UserDetailsDTO();
        
        // Basic user info
        details.setId(user.getId());
        String fNumber = user.getFNumber();
        
        // If F-number is null or empty, try to get it from user's projects or change requests
        if (fNumber == null || fNumber.trim().isEmpty()) {
            // Get user's projects first to check loggedBy
            List<ProjectDTO> tempProjects = projectService.getUserProjects(userId);
            for (ProjectDTO project : tempProjects) {
                if (project.getLoggedBy() != null && !project.getLoggedBy().trim().isEmpty()) {
                    fNumber = project.getLoggedBy();
                    break;
                }
            }
            
            // If still not found, check change requests
            if (fNumber == null || fNumber.trim().isEmpty()) {
                List<ChangeRequestDTO> tempCRs = changeRequestService.getUserChangeRequests(userId);
                for (ChangeRequestDTO cr : tempCRs) {
                    if (cr.getLoggedBy() != null && !cr.getLoggedBy().trim().isEmpty()) {
                        fNumber = cr.getLoggedBy();
                        break;
                    }
                }
            }
        }
        
        // Ensure we have a valid F-number
        if (fNumber == null || fNumber.trim().isEmpty()) {
            fNumber = "N/A";
        } else {
            fNumber = fNumber.trim();
        }
        details.setFNumber(fNumber);
        details.setRole(user.getRole().name());
        details.setIsActive(user.getIsActive());
        details.setCreatedAt(user.getCreatedAt());
        details.setUpdatedAt(user.getUpdatedAt());
        
        // Get user's projects
        List<ProjectDTO> userProjects = projectService.getUserProjects(userId);
        details.setTotalProjects((long) userProjects.size());
        
        // Get user's change requests
        List<ChangeRequestDTO> userChangeRequests = changeRequestService.getUserChangeRequests(userId);
        details.setTotalChangeRequests((long) userChangeRequests.size());
        
        // Try to get user name from projects or change requests (get the most recent one)
        String userName = null;
        if (!userProjects.isEmpty()) {
            userName = userProjects.stream()
                .filter(p -> p.getLoggedByName() != null && !p.getLoggedByName().trim().isEmpty())
                .sorted((a, b) -> {
                    if (a.getCreatedAt() == null && b.getCreatedAt() == null) return 0;
                    if (a.getCreatedAt() == null) return 1;
                    if (b.getCreatedAt() == null) return -1;
                    return b.getCreatedAt().compareTo(a.getCreatedAt()); // Most recent first
                })
                .map(ProjectDTO::getLoggedByName)
                .findFirst()
                .orElse(null);
        }
        if (userName == null && !userChangeRequests.isEmpty()) {
            userName = userChangeRequests.stream()
                .filter(cr -> cr.getLoggedByName() != null && !cr.getLoggedByName().trim().isEmpty())
                .sorted((a, b) -> {
                    if (a.getCreatedAt() == null && b.getCreatedAt() == null) return 0;
                    if (a.getCreatedAt() == null) return 1;
                    if (b.getCreatedAt() == null) return -1;
                    return b.getCreatedAt().compareTo(a.getCreatedAt()); // Most recent first
                })
                .map(ChangeRequestDTO::getLoggedByName)
                .findFirst()
                .orElse(null);
        }
        details.setName(userName);
        
        // Get last project (most recent)
        if (!userProjects.isEmpty()) {
            userProjects.sort((a, b) -> {
                if (a.getCreatedAt() == null && b.getCreatedAt() == null) return 0;
                if (a.getCreatedAt() == null) return 1;
                if (b.getCreatedAt() == null) return -1;
                return b.getCreatedAt().compareTo(a.getCreatedAt());
            });
            details.setLastProject(userProjects.get(0));
        }
        
        // Get last change request (most recent)
        if (!userChangeRequests.isEmpty()) {
            userChangeRequests.sort((a, b) -> {
                if (a.getCreatedAt() == null && b.getCreatedAt() == null) return 0;
                if (a.getCreatedAt() == null) return 1;
                if (b.getCreatedAt() == null) return -1;
                return b.getCreatedAt().compareTo(a.getCreatedAt());
            });
            details.setLastChangeRequest(userChangeRequests.get(0));
        }
        
        // Get recent projects (last 5)
        List<ProjectDTO> recentProjects = userProjects.stream()
            .sorted((a, b) -> {
                if (a.getCreatedAt() == null && b.getCreatedAt() == null) return 0;
                if (a.getCreatedAt() == null) return 1;
                if (b.getCreatedAt() == null) return -1;
                return b.getCreatedAt().compareTo(a.getCreatedAt());
            })
            .limit(5)
            .collect(Collectors.toList());
        details.setRecentProjects(recentProjects);
        
        // Get recent change requests (last 5)
        List<ChangeRequestDTO> recentChangeRequests = userChangeRequests.stream()
            .sorted((a, b) -> {
                if (a.getCreatedAt() == null && b.getCreatedAt() == null) return 0;
                if (a.getCreatedAt() == null) return 1;
                if (b.getCreatedAt() == null) return -1;
                return b.getCreatedAt().compareTo(a.getCreatedAt());
            })
            .limit(5)
            .collect(Collectors.toList());
        details.setRecentChangeRequests(recentChangeRequests);
        
        // Get user's logs/activities
        List<Log> allUserLogs = logRepository.findByUserId(userId);
        details.setTotalActivities((long) allUserLogs.size());
        
        // Get recent logs for display (last 10)
        Pageable pageable = PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "createdAt"));
        List<Log> userLogs = logRepository.findByUserId(userId, pageable);
        
        // Get last activity
        if (!userLogs.isEmpty()) {
            details.setLastActivity(userLogs.get(0).getCreatedAt());
        }
        
        // Find last login from ALL logs (not just paginated), look for various login action types
        if (!allUserLogs.isEmpty()) {
            LocalDateTime lastLogin = allUserLogs.stream()
                .filter(log -> {
                    String actionType = log.getActionType();
                    if (actionType == null) return false;
                    String lowerActionType = actionType.toLowerCase();
                    return lowerActionType.equals("login") || 
                           lowerActionType.equals("authenticate") ||
                           lowerActionType.equals("login_success") ||
                           lowerActionType.equals("user_login") ||
                           (lowerActionType.contains("login") && !lowerActionType.contains("logout"));
                })
                .map(Log::getCreatedAt)
                .max(LocalDateTime::compareTo)
                .orElse(null);
            details.setLastLogin(lastLogin);
        } else {
            // No logs found at all - set to null so frontend shows "Never"
            details.setLastLogin(null);
        }
        
        // Convert logs to ActivityDTO
        if (!userLogs.isEmpty()) {
            List<UserDetailsDTO.ActivityDTO> activities = userLogs.stream()
                .limit(10)
                .map(log -> {
                    UserDetailsDTO.ActivityDTO activity = new UserDetailsDTO.ActivityDTO();
                    activity.setActionType(log.getActionType());
                    activity.setEntityType(log.getEntityType());
                    activity.setDescription(log.getDescription());
                    activity.setCreatedAt(log.getCreatedAt());
                    activity.setIpAddress(log.getIpAddress());
                    return activity;
                })
                .collect(Collectors.toList());
            details.setRecentActivities(activities);
        }
        
        return details;
    }
    
    private UserDTO convertToDTO(User user) {
        UserDTO dto = new UserDTO();
        dto.setId(user.getId());
        dto.setFNumber(user.getFNumber());
        dto.setRole(user.getRole().name());
        dto.setIsActive(user.getIsActive());
        dto.setEmail(user.getEmail());
        return dto;
    }
}
