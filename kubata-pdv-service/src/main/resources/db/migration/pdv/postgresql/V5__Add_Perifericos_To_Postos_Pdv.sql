-- PDV: Periféricos (TPA / terminal de pagamento e balança) no cadastro de Posto de Venda
ALTER TABLE postos_pdv ADD COLUMN IF NOT EXISTS tpa_modo VARCHAR(20);
ALTER TABLE postos_pdv ADD COLUMN IF NOT EXISTS tpa_porta VARCHAR(50);
ALTER TABLE postos_pdv ADD COLUMN IF NOT EXISTS tpa_baud INTEGER;
ALTER TABLE postos_pdv ADD COLUMN IF NOT EXISTS tpa_host VARCHAR(100);
ALTER TABLE postos_pdv ADD COLUMN IF NOT EXISTS tpa_porta_tcp INTEGER;
ALTER TABLE postos_pdv ADD COLUMN IF NOT EXISTS tpa_timeout_ms INTEGER;
ALTER TABLE postos_pdv ADD COLUMN IF NOT EXISTS balanca_modo VARCHAR(20);
ALTER TABLE postos_pdv ADD COLUMN IF NOT EXISTS balanca_porta VARCHAR(50);
ALTER TABLE postos_pdv ADD COLUMN IF NOT EXISTS balanca_baud INTEGER;
