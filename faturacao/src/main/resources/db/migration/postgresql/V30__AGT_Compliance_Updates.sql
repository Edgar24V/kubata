-- Atualização de conformidade AGT: Backup, Usuarios e Faturas (PostgreSQL)
ALTER TABLE backup_record ADD COLUMN IF NOT EXISTS restore_count INTEGER DEFAULT 0;

ALTER TABLE users ADD COLUMN IF NOT EXISTS password_changed_at TIMESTAMP;
ALTER TABLE users ADD COLUMN IF NOT EXISTS password_expiry_days INTEGER DEFAULT 90;

ALTER TABLE faturas ADD COLUMN IF NOT EXISTS data_cancelamento TIMESTAMP;
ALTER TABLE faturas ADD COLUMN IF NOT EXISTS modo_formacao BOOLEAN DEFAULT FALSE;
ALTER TABLE faturas ADD COLUMN IF NOT EXISTS hash_anterior TEXT;
ALTER TABLE faturas ADD COLUMN IF NOT EXISTS agt_validation_code TEXT;
ALTER TABLE faturas ADD COLUMN IF NOT EXISTS agt_submission_status TEXT;
ALTER TABLE faturas ADD COLUMN IF NOT EXISTS agt_submission_date TIMESTAMP;

ALTER TABLE empresa ADD COLUMN IF NOT EXISTS software_validation_number TEXT;
