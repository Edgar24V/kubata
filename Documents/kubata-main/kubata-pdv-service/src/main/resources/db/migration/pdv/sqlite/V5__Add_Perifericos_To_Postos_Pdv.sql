-- PDV: Periféricos (TPA / terminal de pagamento e balança) no cadastro de Posto de Venda (SQLite)
-- O PdvSchemaCallback/PostoPdvAdminService garante idempotência se a coluna já existir.
ALTER TABLE postos_pdv ADD COLUMN tpa_modo VARCHAR(20);
ALTER TABLE postos_pdv ADD COLUMN tpa_porta VARCHAR(50);
ALTER TABLE postos_pdv ADD COLUMN tpa_baud INTEGER;
ALTER TABLE postos_pdv ADD COLUMN tpa_host VARCHAR(100);
ALTER TABLE postos_pdv ADD COLUMN tpa_porta_tcp INTEGER;
ALTER TABLE postos_pdv ADD COLUMN tpa_timeout_ms INTEGER;
ALTER TABLE postos_pdv ADD COLUMN balanca_modo VARCHAR(20);
ALTER TABLE postos_pdv ADD COLUMN balanca_porta VARCHAR(50);
ALTER TABLE postos_pdv ADD COLUMN balanca_baud INTEGER;
