-- V41: Add failed_attempts and lockout_end to users (PostgreSQL)
ALTER TABLE users ADD COLUMN IF NOT EXISTS failed_attempts INTEGER DEFAULT 0;
ALTER TABLE users ADD COLUMN IF NOT EXISTS lockout_end TIMESTAMP;
