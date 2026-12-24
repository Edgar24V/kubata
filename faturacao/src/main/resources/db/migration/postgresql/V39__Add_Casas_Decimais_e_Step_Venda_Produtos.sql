ALTER TABLE produtos ADD COLUMN IF NOT EXISTS step_venda NUMERIC(19, 3);
ALTER TABLE produtos ADD COLUMN IF NOT EXISTS casas_decimais_quantidade INTEGER;
