-- V61: Add imagem_url to produtos (PostgreSQL)
ALTER TABLE produtos ADD COLUMN IF NOT EXISTS imagem_url VARCHAR(512);
