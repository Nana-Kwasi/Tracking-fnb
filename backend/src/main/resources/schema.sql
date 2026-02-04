-- FNB Project Tracking System Database Schema

-- Users table
CREATE TABLE IF NOT EXISTS users (
    id BIGSERIAL PRIMARY KEY,
    password VARCHAR(255) NOT NULL,
    f_number VARCHAR(100) UNIQUE NOT NULL,
    role VARCHAR(20) NOT NULL CHECK (role IN ('ADMIN', 'NORMAL_USER')),
    is_active BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Projects table (New Project Requests)
CREATE TABLE IF NOT EXISTS projects (
    id BIGSERIAL PRIMARY KEY,
    project_id VARCHAR(20) UNIQUE NOT NULL,
    project_name VARCHAR(255) NOT NULL,
    department VARCHAR(100),
    branch VARCHAR(255),
    description TEXT,
    problem_statement TEXT,
    benefit TEXT,
    line_manager_name VARCHAR(255),
    priority_level VARCHAR(20) CHECK (priority_level IN ('LOW', 'MEDIUM', 'HIGH')),
    status VARCHAR(50) DEFAULT 'PENDING',
    logged_by BIGINT NOT NULL REFERENCES users(id),
    is_deleted BOOLEAN DEFAULT FALSE,
    deleted_at TIMESTAMP,
    deleted_by BIGINT REFERENCES users(id),
    deletion_reason TEXT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Change Requests table
CREATE TABLE IF NOT EXISTS change_requests (
    id BIGSERIAL PRIMARY KEY,
    change_request_id VARCHAR(20) UNIQUE NOT NULL,
    project_id BIGINT NOT NULL REFERENCES projects(id),
    requested_feature TEXT NOT NULL,
    reason_for_change TEXT,
    impact_level VARCHAR(20),
    status VARCHAR(50) DEFAULT 'PENDING',
    logged_by BIGINT NOT NULL REFERENCES users(id),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Status History table
CREATE TABLE IF NOT EXISTS status_history (
    id BIGSERIAL PRIMARY KEY,
    project_id BIGINT REFERENCES projects(id),
    change_request_id BIGINT REFERENCES change_requests(id),
    old_status VARCHAR(50),
    new_status VARCHAR(50) NOT NULL,
    rejection_reason TEXT,
    updated_by BIGINT NOT NULL REFERENCES users(id),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Attachments table
CREATE TABLE IF NOT EXISTS attachments (
    id BIGSERIAL PRIMARY KEY,
    project_id BIGINT REFERENCES projects(id),
    change_request_id BIGINT REFERENCES change_requests(id),
    file_name VARCHAR(255) NOT NULL,
    file_path VARCHAR(500) NOT NULL,
    file_size BIGINT,
    uploaded_by BIGINT NOT NULL REFERENCES users(id),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Logs table
CREATE TABLE IF NOT EXISTS logs (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT REFERENCES users(id),
    action_type VARCHAR(50) NOT NULL,
    entity_type VARCHAR(50),
    entity_id BIGINT,
    description TEXT,
    ip_address VARCHAR(45),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Notifications table
CREATE TABLE IF NOT EXISTS notifications (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id),
    project_id BIGINT REFERENCES projects(id),
    change_request_id BIGINT REFERENCES change_requests(id),
    notification_type VARCHAR(50) NOT NULL,
    message TEXT NOT NULL,
    is_read BOOLEAN DEFAULT FALSE,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Indexes for performance
CREATE INDEX IF NOT EXISTS idx_projects_logged_by ON projects(logged_by);
CREATE INDEX IF NOT EXISTS idx_projects_status ON projects(status);
CREATE INDEX IF NOT EXISTS idx_change_requests_project_id ON change_requests(project_id);
CREATE INDEX IF NOT EXISTS idx_change_requests_logged_by ON change_requests(logged_by);
CREATE INDEX IF NOT EXISTS idx_status_history_project_id ON status_history(project_id);
CREATE INDEX IF NOT EXISTS idx_status_history_change_request_id ON status_history(change_request_id);
CREATE INDEX IF NOT EXISTS idx_logs_user_id ON logs(user_id);
CREATE INDEX IF NOT EXISTS idx_notifications_user_id ON notifications(user_id);
CREATE INDEX IF NOT EXISTS idx_notifications_is_read ON notifications(is_read);

-- Migration: Add change_request_id column to change_requests table if it doesn't exist
ALTER TABLE change_requests ADD COLUMN IF NOT EXISTS change_request_id VARCHAR(20);
-- Add unique constraint if column was just added
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint 
        WHERE conname = 'change_requests_change_request_id_key'
    ) THEN
        ALTER TABLE change_requests ADD CONSTRAINT change_requests_change_request_id_key UNIQUE (change_request_id);
    END IF;
END $$;
-- Update existing records to have a change_request_id (if any exist without one)
UPDATE change_requests 
SET change_request_id = 'CH' || LPAD(id::text, 6, '0')
WHERE change_request_id IS NULL;
-- Make it NOT NULL after updating existing records
ALTER TABLE change_requests ALTER COLUMN change_request_id SET NOT NULL;

-- Migration: Add logged_by_name column to projects table
DO $$ BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='projects' AND column_name='logged_by_name') THEN
        ALTER TABLE projects ADD COLUMN logged_by_name VARCHAR(255);
        -- Update existing records with user's F-number as fallback (will be updated when projects are accessed)
        UPDATE projects p SET logged_by_name = u.f_number 
        FROM users u WHERE p.logged_by = u.id AND p.logged_by_name IS NULL;
    END IF;
END $$;

-- Migration: Add logged_by_name column to change_requests table
DO $$ BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='change_requests' AND column_name='logged_by_name') THEN
        ALTER TABLE change_requests ADD COLUMN logged_by_name VARCHAR(255);
        -- Update existing records with user's F-number as fallback (will be updated when change requests are accessed)
        UPDATE change_requests cr SET logged_by_name = u.f_number 
        FROM users u WHERE cr.logged_by = u.id AND cr.logged_by_name IS NULL;
    END IF;
END $$;

-- Migration: Add problem_statement, benefit, and line_manager_name columns to projects table
DO $$ BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='projects' AND column_name='problem_statement') THEN
        ALTER TABLE projects ADD COLUMN problem_statement TEXT;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='projects' AND column_name='benefit') THEN
        ALTER TABLE projects ADD COLUMN benefit TEXT;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='projects' AND column_name='line_manager_name') THEN
        ALTER TABLE projects ADD COLUMN line_manager_name VARCHAR(255);
    END IF;
END $$;

-- Migration: Add line_manager_name column to change_requests table
DO $$ BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='change_requests' AND column_name='line_manager_name') THEN
        ALTER TABLE change_requests ADD COLUMN line_manager_name VARCHAR(255);
    END IF;
END $$;

-- Email Notifications table for sign-off process
CREATE TABLE IF NOT EXISTS email_notifications (
    id BIGSERIAL PRIMARY KEY,
    project_id BIGINT REFERENCES projects(id),
    change_request_id BIGINT REFERENCES change_requests(id),
    recipient_email VARCHAR(255) NOT NULL,
    email_address VARCHAR(255),
    email_status VARCHAR(50) DEFAULT 'PENDING' CHECK (email_status IN ('PENDING', 'SENT', 'RESPONDED', 'FAILED')),
    email_sent_at TIMESTAMP,
    email_responded_at TIMESTAMP,
    response_data TEXT,
    sequence_number INTEGER NOT NULL,
    initiated_by BIGINT NOT NULL REFERENCES users(id),
    -- New fields for email service integration
    approval_request_id VARCHAR(255), -- Unique ID for this approval request
    email_service_id VARCHAR(255), -- eid from email service response
    reply_from_email VARCHAR(255), -- Email that actually replied (may differ from recipient_email)
    decision VARCHAR(50), -- APPROVED, REJECTED, etc.
    decision_reason TEXT, -- Reason/remark for the decision
    acknowledged_at TIMESTAMP, -- When we acknowledged the message
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_project_or_change_request CHECK (
        (project_id IS NOT NULL AND change_request_id IS NULL) OR 
        (project_id IS NULL AND change_request_id IS NOT NULL)
    )
);

-- Migration: Make email_address nullable if it exists and is not null
DO $$ 
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.columns 
               WHERE table_name='email_notifications' AND column_name='email_address' 
               AND is_nullable='NO') THEN
        ALTER TABLE email_notifications ALTER COLUMN email_address DROP NOT NULL;
    END IF;
END $$;

-- Migration: Add new fields for email service integration
DO $$ 
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='email_notifications' AND column_name='approval_request_id') THEN
        ALTER TABLE email_notifications ADD COLUMN approval_request_id VARCHAR(255);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='email_notifications' AND column_name='email_service_id') THEN
        ALTER TABLE email_notifications ADD COLUMN email_service_id VARCHAR(255);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='email_notifications' AND column_name='reply_from_email') THEN
        ALTER TABLE email_notifications ADD COLUMN reply_from_email VARCHAR(255);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='email_notifications' AND column_name='decision') THEN
        ALTER TABLE email_notifications ADD COLUMN decision VARCHAR(50);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='email_notifications' AND column_name='decision_reason') THEN
        ALTER TABLE email_notifications ADD COLUMN decision_reason TEXT;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='email_notifications' AND column_name='acknowledged_at') THEN
        ALTER TABLE email_notifications ADD COLUMN acknowledged_at TIMESTAMP;
    END IF;
END $$;

-- Migration: Copy recipient_email to email_address if email_address is null
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.columns 
               WHERE table_name='email_notifications' AND column_name='email_address') THEN
        UPDATE email_notifications 
        SET email_address = recipient_email 
        WHERE email_address IS NULL;
    END IF;
END $$;

-- Indexes for email notifications
CREATE INDEX IF NOT EXISTS idx_email_notifications_project_id ON email_notifications(project_id);
CREATE INDEX IF NOT EXISTS idx_email_notifications_change_request_id ON email_notifications(change_request_id);
CREATE INDEX IF NOT EXISTS idx_email_notifications_status ON email_notifications(email_status);
CREATE INDEX IF NOT EXISTS idx_email_notifications_sequence ON email_notifications(project_id, change_request_id, sequence_number);
