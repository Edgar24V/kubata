-- V43: Add avatar to users (PostgreSQL)
ALTER TABLE users ADD COLUMN IF NOT EXISTS avatar BYTEA;