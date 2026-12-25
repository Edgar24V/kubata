-- V66: alinhar os IDs do módulo de Contabilidade com BaseEntity (Long/BIGINT).
-- A operação é de alargamento: preserva valores, relações e estado das sequências SERIAL.

ALTER TABLE plano_contas
    DROP CONSTRAINT IF EXISTS plano_contas_conta_pai_id_fkey;

ALTER TABLE lancamentos_contabeis
    DROP CONSTRAINT IF EXISTS lancamentos_contabeis_conta_debito_id_fkey;
ALTER TABLE lancamentos_contabeis
    DROP CONSTRAINT IF EXISTS lancamentos_contabeis_conta_credito_id_fkey;

ALTER TABLE plano_contas
    ALTER COLUMN id TYPE BIGINT USING id::BIGINT;
ALTER TABLE plano_contas
    ALTER COLUMN conta_pai_id TYPE BIGINT USING conta_pai_id::BIGINT;

ALTER TABLE lancamentos_contabeis
    ALTER COLUMN id TYPE BIGINT USING id::BIGINT;
ALTER TABLE lancamentos_contabeis
    ALTER COLUMN conta_debito_id TYPE BIGINT USING conta_debito_id::BIGINT;
ALTER TABLE lancamentos_contabeis
    ALTER COLUMN conta_credito_id TYPE BIGINT USING conta_credito_id::BIGINT;
ALTER TABLE lancamentos_contabeis
    ALTER COLUMN usuario_id TYPE BIGINT USING usuario_id::BIGINT;

-- SERIAL cria sequências INTEGER; alarga-as para evitar o limite de 32 bits.
ALTER SEQUENCE IF EXISTS plano_contas_id_seq AS BIGINT;
ALTER SEQUENCE IF EXISTS lancamentos_contabeis_id_seq AS BIGINT;

ALTER TABLE plano_contas
    ADD CONSTRAINT fk_plano_contas_conta_pai
    FOREIGN KEY (conta_pai_id) REFERENCES plano_contas(id);

ALTER TABLE lancamentos_contabeis
    ADD CONSTRAINT fk_lancamento_conta_debito
    FOREIGN KEY (conta_debito_id) REFERENCES plano_contas(id);
ALTER TABLE lancamentos_contabeis
    ADD CONSTRAINT fk_lancamento_conta_credito
    FOREIGN KEY (conta_credito_id) REFERENCES plano_contas(id);
