-- Adiciona campos específicos para Guias de Remessa/Transporte
ALTER TABLE faturas ADD COLUMN IF NOT EXISTS tipo_transporte VARCHAR(50);
ALTER TABLE faturas ADD COLUMN IF NOT EXISTS motorista VARCHAR(255);

-- Adiciona campos de peso aos itens
ALTER TABLE itens_fatura ADD COLUMN IF NOT EXISTS peso_unitario NUMERIC(19, 2) DEFAULT 0.00;
ALTER TABLE itens_fatura ADD COLUMN IF NOT EXISTS peso_total NUMERIC(19, 2) DEFAULT 0.00;

