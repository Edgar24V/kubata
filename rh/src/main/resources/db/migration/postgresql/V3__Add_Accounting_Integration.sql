-- Alinhamento das entidades RH com BaseEntity e integração com Contabilidade.
-- users, plano_contas e lancamentos_contabeis são geridos pelo módulo Faturação.

DO $rh$
DECLARE
    v_plano_id_type TEXT;
    v_plano_parent_type TEXT;
    v_lancamento_id_type TEXT;
    v_debito_type TEXT;
    v_credito_type TEXT;
    v_usuario_type TEXT;
BEGIN
    IF to_regclass('plano_contas') IS NULL OR to_regclass('lancamentos_contabeis') IS NULL THEN
        RAISE EXCEPTION
            'Esquema de Contabilidade não encontrado no schema %. Execute primeiro as migrações PostgreSQL do Kubata Faturação.',
            current_schema();
    END IF;

    SELECT data_type INTO v_plano_id_type
      FROM information_schema.columns
     WHERE table_schema = current_schema()
       AND table_name = 'plano_contas' AND column_name = 'id';
    SELECT data_type INTO v_plano_parent_type
      FROM information_schema.columns
     WHERE table_schema = current_schema()
       AND table_name = 'plano_contas' AND column_name = 'conta_pai_id';
    SELECT data_type INTO v_lancamento_id_type
      FROM information_schema.columns
     WHERE table_schema = current_schema()
       AND table_name = 'lancamentos_contabeis' AND column_name = 'id';
    SELECT data_type INTO v_debito_type
      FROM information_schema.columns
     WHERE table_schema = current_schema()
       AND table_name = 'lancamentos_contabeis' AND column_name = 'conta_debito_id';
    SELECT data_type INTO v_credito_type
      FROM information_schema.columns
     WHERE table_schema = current_schema()
       AND table_name = 'lancamentos_contabeis' AND column_name = 'conta_credito_id';
    SELECT data_type INTO v_usuario_type
      FROM information_schema.columns
     WHERE table_schema = current_schema()
       AND table_name = 'lancamentos_contabeis' AND column_name = 'usuario_id';

    IF v_plano_id_type IS DISTINCT FROM 'bigint'
       OR v_plano_parent_type IS DISTINCT FROM 'bigint'
       OR v_lancamento_id_type IS DISTINCT FROM 'bigint'
       OR v_debito_type IS DISTINCT FROM 'bigint'
       OR v_credito_type IS DISTINCT FROM 'bigint'
       OR v_usuario_type IS DISTINCT FROM 'bigint' THEN
        RAISE EXCEPTION
            'IDs contabilísticos incompatíveis com BaseEntity(Long). Execute a migração PostgreSQL V66 do módulo Faturação antes do RH.';
    END IF;
END;
$rh$;

ALTER TABLE rh_departamentos RENAME COLUMN data_criacao TO created_at;
ALTER TABLE rh_departamentos RENAME COLUMN data_actualizacao TO updated_at;
ALTER TABLE rh_departamentos RENAME COLUMN ativo TO active;

ALTER TABLE rh_cargos RENAME COLUMN data_criacao TO created_at;
ALTER TABLE rh_cargos RENAME COLUMN data_actualizacao TO updated_at;
ALTER TABLE rh_cargos RENAME COLUMN ativo TO active;

ALTER TABLE rh_colaboradores RENAME COLUMN data_criacao TO created_at;
ALTER TABLE rh_colaboradores RENAME COLUMN data_actualizacao TO updated_at;
ALTER TABLE rh_colaboradores ADD COLUMN active BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE rh_colaboradores ADD COLUMN salario_base NUMERIC(19,2);

ALTER TABLE rh_contratos RENAME COLUMN data_criacao TO created_at;
ALTER TABLE rh_contratos RENAME COLUMN data_actualizacao TO updated_at;
ALTER TABLE rh_contratos ADD COLUMN active BOOLEAN NOT NULL DEFAULT TRUE;

-- Contas de integração RH, inseridas sem duplicar códigos já existentes no PGC.
INSERT INTO plano_contas (codigo, descricao, classe, natureza, nivel, movimento, conta_pai_id)
VALUES ('7', 'Custos e Perdas por Natureza', 'CLASSE_7', 'DEVEDORA', 1, FALSE, NULL)
ON CONFLICT (codigo) DO NOTHING;

INSERT INTO plano_contas (codigo, descricao, classe, natureza, nivel, movimento, conta_pai_id)
SELECT '75', 'Custos com Pessoal', 'CLASSE_7', 'DEVEDORA', 2, FALSE, id
FROM plano_contas WHERE codigo = '7'
ON CONFLICT (codigo) DO NOTHING;

INSERT INTO plano_contas (codigo, descricao, classe, natureza, nivel, movimento, conta_pai_id)
SELECT '75.1', 'Remunerações do Pessoal', 'CLASSE_7', 'DEVEDORA', 3, TRUE, id
FROM plano_contas WHERE codigo = '75'
ON CONFLICT (codigo) DO NOTHING;

INSERT INTO plano_contas (codigo, descricao, classe, natureza, nivel, movimento, conta_pai_id)
VALUES ('3', 'Terceiros', 'CLASSE_3', 'MISTA', 1, FALSE, NULL)
ON CONFLICT (codigo) DO NOTHING;

INSERT INTO plano_contas (codigo, descricao, classe, natureza, nivel, movimento, conta_pai_id)
SELECT '36', 'Pessoal', 'CLASSE_3', 'CREDORA', 2, FALSE, id
FROM plano_contas WHERE codigo = '3'
ON CONFLICT (codigo) DO NOTHING;

INSERT INTO plano_contas (codigo, descricao, classe, natureza, nivel, movimento, conta_pai_id)
SELECT '36.1', 'Remunerações a Pagar', 'CLASSE_3', 'CREDORA', 3, TRUE, id
FROM plano_contas WHERE codigo = '36'
ON CONFLICT (codigo) DO NOTHING;
