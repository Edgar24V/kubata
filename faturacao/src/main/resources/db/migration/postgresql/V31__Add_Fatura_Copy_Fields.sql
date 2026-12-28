-- Adiciona campos de geração de cópias em Faturas (PostgreSQL)
ALTER TABLE faturas ADD COLUMN IF NOT EXISTS data_geracao_copia TIMESTAMP;
ALTER TABLE faturas ADD COLUMN IF NOT EXISTS usuario_geracao_copia_id BIGINT REFERENCES users(id);
ALTER TABLE faturas ADD COLUMN IF NOT EXISTS motivo_geracao_copia TEXT;
ALTER TABLE faturas ADD COLUMN IF NOT EXISTS fatura_original_id BIGINT REFERENCES faturas(id);
