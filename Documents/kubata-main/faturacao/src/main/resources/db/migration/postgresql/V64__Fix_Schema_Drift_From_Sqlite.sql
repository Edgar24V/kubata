-- V64: Alinhar o schema PostgreSQL com migrações SQLite que nunca tiveram equivalente PG.
-- Sem estas colunas, as entidades JPA (Imposto, Armazem, Fornecedor, MovimentoStock) não
-- conseguem ser persistidas/carregadas em PostgreSQL/H2 (modo PostgreSQL).
--   * impostos         -> V3 SQLite: tipo_imposto -> tipo, motivo_isencao -> motivo_isencao_id
--   * armazens         -> V5 SQLite: provincia, municipio, endereco, responsavel, telefone
--   * fornecedores     -> V6 SQLite: termos_pagamento, avaliacao
--   * movimentos_stock -> V7 SQLite: fornecedor_id

-- impostos
ALTER TABLE impostos RENAME COLUMN tipo_imposto TO tipo;
ALTER TABLE impostos ADD COLUMN IF NOT EXISTS motivo_isencao_id BIGINT REFERENCES motivos_isencao(id);
ALTER TABLE impostos DROP COLUMN IF EXISTS motivo_isencao;

-- armazens
ALTER TABLE armazens ADD COLUMN IF NOT EXISTS provincia VARCHAR(255);
ALTER TABLE armazens ADD COLUMN IF NOT EXISTS municipio VARCHAR(255);
ALTER TABLE armazens ADD COLUMN IF NOT EXISTS endereco TEXT;
ALTER TABLE armazens ADD COLUMN IF NOT EXISTS responsavel VARCHAR(255);
ALTER TABLE armazens ADD COLUMN IF NOT EXISTS telefone VARCHAR(255);
UPDATE armazens SET endereco = localizacao WHERE endereco IS NULL AND localizacao IS NOT NULL;

-- fornecedores
ALTER TABLE fornecedores ADD COLUMN IF NOT EXISTS termos_pagamento VARCHAR(255);
ALTER TABLE fornecedores ADD COLUMN IF NOT EXISTS avaliacao INTEGER;

-- movimentos_stock
ALTER TABLE movimentos_stock ADD COLUMN IF NOT EXISTS fornecedor_id BIGINT REFERENCES fornecedores(id);
