-- Migration V59: Alinhar fornecedores com a entidade partilhada ao.allon.kubata.core.domain.Fornecedor
-- Colunas em falta face ao schema inicial: cidade, pessoa_contacto, observacoes.

ALTER TABLE fornecedores ADD COLUMN IF NOT EXISTS cidade VARCHAR(255);
ALTER TABLE fornecedores ADD COLUMN IF NOT EXISTS pessoa_contacto VARCHAR(255);
ALTER TABLE fornecedores ADD COLUMN IF NOT EXISTS observacoes TEXT;
