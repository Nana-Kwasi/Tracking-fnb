-- Migration script to remove password column from users table
-- This script should be run once to update existing databases

-- Drop the password column if it exists
ALTER TABLE users DROP COLUMN IF EXISTS password;

