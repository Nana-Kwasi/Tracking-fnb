# Backend Structure Documentation

## Overview
This is a Spring Boot application for tracking projects and change requests at FNB (First National Bank). The application uses JPA/Hibernate for database operations, LDAP for authentication, and integrates with external email services.

## Directory Structure

### 📁 `com.fnb.tracking` (Root Package)
- **ProjectTrackingApplication.java**: Main Spring Boot application entry point. Enables scheduling for background tasks.

---

### 📁 `config/` - Configuration Classes
Configuration and setup classes for the application.

- **AppConfig.java**: Application-wide configuration beans (ObjectMapper, RestTemplate, etc.)
- **LdapProxyConfig.java**: Configuration for LDAP proxy service connection settings
- **RequestLoggingFilter.java**: HTTP request/response logging filter for debugging and monitoring

---

### 📁 `controller/` - REST API Controllers
REST endpoints that handle HTTP requests and delegate to services.

- **ApprovalController.java**: Handles manual approval/rejection of projects and change requests
  - GET `/api/approvals/pending` - Get pending approvals for logged-in user
  - POST `/api/approvals/{id}/approve` - Approve a project/change request
  - POST `/api/approvals/{id}/reject` - Reject a project/change request

- **AuthController.java**: Authentication and authorization endpoints
  - POST `/api/auth/login` - User login with LDAP authentication
  - POST `/api/auth/login-2fa` - Two-factor authentication
  - GET `/api/auth/validate` - Validate JWT token
  - GET `/api/auth/user` - Get current user details

- **ChangeRequestController.java**: Change request management endpoints
  - POST `/api/change-requests` - Create new change request
  - GET `/api/change-requests` - Get all change requests
  - GET `/api/change-requests/{id}` - Get change request by ID
  - PUT `/api/change-requests/{id}/status` - Update change request status
  - POST `/api/change-requests/{id}/sign-off` - Send sign-off emails
  - GET `/api/change-requests/{id}/sign-off/status` - Get sign-off status
  - DELETE `/api/change-requests/{id}` - Delete change request

- **DashboardController.java**: Dashboard statistics and data
  - GET `/api/dashboard/stats` - Get dashboard statistics (project counts, status breakdown, etc.)

- **FileController.java**: File upload and download management
  - POST `/api/files/upload` - Upload file attachment
  - GET `/api/files/download/{id}` - Download file by ID
  - GET `/api/files/view/{id}` - View file in browser

- **LogController.java**: System activity logs
  - GET `/api/logs` - Get system activity logs (admin only)

- **NotificationController.java**: In-app notifications
  - GET `/api/notifications` - Get user notifications
  - PUT `/api/notifications/{id}/read` - Mark notification as read
  - DELETE `/api/notifications/{id}` - Delete notification

- **ProjectController.java**: Project management endpoints
  - POST `/api/projects` - Create new project
  - GET `/api/projects` - Get all projects
  - GET `/api/projects/{id}` - Get project by ID
  - PUT `/api/projects/{id}/status` - Update project status
  - POST `/api/projects/{id}/sign-off` - Send sign-off emails
  - GET `/api/projects/{id}/sign-off/status` - Get sign-off status
  - DELETE `/api/projects/{id}` - Delete project (soft delete)
  - GET `/api/projects/deleted` - Get deleted projects

- **ReportController.java**: Reporting and analytics
  - GET `/api/reports` - Generate project reports

- **UserController.java**: User management
  - GET `/api/users` - Get all users
  - GET `/api/users/{id}` - Get user details with activity
  - PUT `/api/users/{id}/role` - Update user role (admin only)

---

### 📁 `dto/` - Data Transfer Objects
DTOs for API request/response serialization.

#### `dto/api/` - External API DTOs
- **LdapClientResponse.java**: Response wrapper from LDAP proxy service
- **LdapClientSearchAndAuthenticateRequest.java**: Request for LDAP authentication
- **LdapSearchRequest.java**: LDAP search request structure
- **LdapSearchResponse.java**: LDAP search response with user metadata

#### `dto/ldap/` - LDAP-specific DTOs
- **LdapAuthDataObject.java**: LDAP authentication data structure
- **LdapUserDetails.java**: LDAP user details (displayName, email, commonName, etc.)

#### Root DTOs
- **AttachmentDTO.java**: File attachment data
- **ChangeRequestDTO.java**: Change request data transfer object
- **DashboardStatsDTO.java**: Dashboard statistics aggregation
- **EmailNotificationDTO.java**: Email notification status and details
- **Login2FARequest.java**: Two-factor authentication request
- **LoginRequest.java**: User login credentials
- **LoginResponse.java**: Authentication response with JWT token
- **NotificationDTO.java**: In-app notification data
- **ProjectDTO.java**: Project data transfer object
- **SignOffRequestDTO.java**: Sign-off email request
- **StatusUpdateDTO.java**: Project/change request status update
- **UserDetailsDTO.java**: Detailed user information with activity
- **UserDTO.java**: Basic user information

---

### 📁 `integration/` - External Service Integrations
Clients for communicating with external services.

- **EmailServiceClient.java**: Client for external email service API
  - Sends approval emails, notifications, thank you emails
  - Handles email acknowledgment and response parsing

- **LdapProxyClientService.java**: Client for LDAP proxy service
  - Authenticates users against LDAP
  - Retrieves user details (name, email, etc.) from LDAP

---

### 📁 `model/` - JPA Entity Models
Database entity classes mapped to tables.

- **Attachment.java**: File attachments entity
  - Maps to `attachments` table
  - Stores file metadata (name, size, upload date, etc.)

- **ChangeRequest.java**: Change request entity
  - Maps to `change_requests` table
  - Represents feature change requests for existing projects

- **EmailNotification.java**: Email notification tracking entity
  - Maps to `email_notifications` table
  - Tracks email approval requests, responses, and status

- **Log.java**: System activity log entity
  - Maps to `logs` table
  - Records all system actions for audit trail

- **Notification.java**: In-app notification entity
  - Maps to `notifications` table
  - User-facing notifications for status updates, etc.

- **Project.java**: Project entity
  - Maps to `projects` table
  - Main entity for tracking project requests

- **StatusHistory.java**: Status change history entity
  - Maps to `status_history` table
  - Tracks all status changes with who updated and when

- **User.java**: User entity
  - Maps to `users` table
  - Stores user information (F-number, role, email, etc.)

---

### 📁 `repository/` - Data Access Layer
JPA repositories for database operations.

- **AttachmentRepository.java**: CRUD operations for attachments
- **ChangeRequestRepository.java**: CRUD and custom queries for change requests
- **EmailNotificationRepository.java**: Email notification queries and updates
- **LogRepository.java**: Activity log queries
- **NotificationRepository.java**: In-app notification queries
- **ProjectRepository.java**: CRUD and custom queries for projects
- **StatusHistoryRepository.java**: Status history queries
- **UserRepository.java**: User queries and lookups

---

### 📁 `security/` - Security Configuration
JWT authentication and Spring Security configuration.

- **JwtAuthenticationFilter.java**: JWT token validation filter
  - Intercepts requests and validates JWT tokens
  - Extracts user information from token

- **JwtUtil.java**: JWT token utility class
  - Generates and validates JWT tokens
  - Extracts claims from tokens

- **SecurityConfig.java**: Spring Security configuration
  - Configures authentication and authorization rules
  - Defines public vs protected endpoints

---

### 📁 `service/` - Business Logic Layer
Core business logic and service implementations.

- **AuthService.java**: Authentication and authorization logic
  - Handles LDAP authentication
  - Manages JWT token generation
  - Resolves user roles (ADMIN, NORMAL_USER, REVIEWER)

- **ChangeRequestService.java**: Change request business logic
  - Creates, updates, deletes change requests
  - Manages change request status transitions
  - Handles sign-off process for change requests

- **DashboardService.java**: Dashboard data aggregation
  - Calculates project statistics
  - Aggregates status counts
  - Prepares dashboard data for frontend

- **EmailNotificationService.java**: Email notification management
  - Sends approval emails
  - Processes email responses
  - Updates project/change request status from email approvals
  - Formats email content

- **EmailSchedulerService.java**: Scheduled email processing
  - Periodically fetches email responses from external service
  - Processes email acknowledgments
  - Updates approval statuses automatically

- **LogService.java**: Activity logging service
  - Logs all system actions
  - Provides audit trail functionality

- **NotificationService.java**: In-app notification management
  - Creates notifications for users
  - Manages notification read/unread status

- **ProjectService.java**: Project business logic
  - Creates, updates, deletes projects
  - Manages project status transitions
  - Handles sign-off process for projects
  - Generates unique project IDs

- **UserService.java**: User management logic
  - Retrieves user information
  - Manages user roles
  - Tracks user activity

---

## Key Features

### Authentication & Authorization
- LDAP-based authentication
- JWT token-based session management
- Role-based access control (ADMIN, NORMAL_USER, REVIEWER)
- Dynamic role assignment (REVIEWER role assigned based on pending approvals)

### Project Management
- Create, update, delete projects
- Status workflow management
- File attachments
- Email-based approval process
- Manual approval process

### Change Request Management
- Create change requests linked to projects
- Status tracking
- Approval workflow

### Email Integration
- Automated email sending for approvals
- Email response processing
- Scheduled email fetching
- Email acknowledgment tracking

### Notifications
- In-app notifications for status updates
- Email notifications for approvals
- User activity tracking

### Reporting & Analytics
- Dashboard statistics
- Project reports
- Activity logs
- Status history tracking

---

## Database Schema

### Main Tables
- `projects` - Project information
- `change_requests` - Change request information
- `users` - User accounts
- `email_notifications` - Email approval tracking
- `status_history` - Status change audit trail
- `attachments` - File attachments
- `notifications` - In-app notifications
- `logs` - System activity logs

---

## Technology Stack
- **Framework**: Spring Boot
- **Database**: PostgreSQL
- **ORM**: JPA/Hibernate
- **Authentication**: LDAP + JWT
- **Build Tool**: Maven
- **Java Version**: 17+

---

## Configuration Files

### `application.properties`
- Database connection settings
- LDAP proxy configuration
- Email service configuration
- JWT secret and expiration
- Application settings

### SQL Scripts (`resources/`)
- `schema.sql` - Database schema definitions
- `data.sql` - Initial data seeding
- `migration.sql` - Database migrations

