-- Manual migration script to drop password column
-- Run this script manually if the automatic migration doesn't work
-- psql -h localhost -U postgres -d project_tracking -f drop-password-column.sql

-- Drop password column from users table
ALTER TABLE users DROP COLUMN IF EXISTS password;

