-- V62: Contas correntes (Tesouraria) e licenciamento modular por edição.
--
-- 1. contas_correntes            -> conta corrente de clientes/fornecedores (multi-empresa via empresa_id)
-- 2. movimentos_conta_corrente   -> movimentos de débito/crédito, sempre com o documento de origem
-- 3. adm_modulos_ativos          -> flags de licença (edição x módulo x ativo)
-- 4. adm_licenca                 -> edição ativa da instalação (Starter / POS / Professional)

CREATE TABLE IF NOT EXISTS contas_correntes (
    id BIGSERIAL PRIMARY KEY,
    empresa_id BIGINT,
    tipo VARCHAR(20) NOT NULL,          -- CLIENTE / FORNECEDOR
    entidade_id BIGINT NOT NULL,        -- id do cliente ou do fornecedor
    descricao VARCHAR(255),
    active BOOLEAN DEFAULT TRUE NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at TIMESTAMP,
    UNIQUE (empresa_id, tipo, entidade_id)
);

CREATE TABLE IF NOT EXISTS movimentos_conta_corrente (
    id BIGSERIAL PRIMARY KEY,
    conta_corrente_id BIGINT NOT NULL REFERENCES contas_correntes(id),
    tipo VARCHAR(10) NOT NULL,          -- DEBITO / CREDITO
    valor DECIMAL(19, 2) NOT NULL,
    documento_origem VARCHAR(60),
    tipo_documento VARCHAR(30),
    descricao VARCHAR(255),
    data_movimento DATE NOT NULL,
    usuario_id BIGINT,
    active BOOLEAN DEFAULT TRUE NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_mcc_conta ON movimentos_conta_corrente(conta_corrente_id);

CREATE TABLE IF NOT EXISTS adm_modulos_ativos (
    id BIGSERIAL PRIMARY KEY,
    edicao VARCHAR(20) NOT NULL,        -- STARTER / POS / PROFESSIONAL
    codigo_modulo VARCHAR(30) NOT NULL, -- VENDAS / STOCK / COMPRAS / FINANCEIRO / CONTABILIDADE / RH / FISCAL / POS
    ativo BOOLEAN DEFAULT TRUE NOT NULL,
    active BOOLEAN DEFAULT TRUE NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at TIMESTAMP,
    UNIQUE (edicao, codigo_modulo)
);

CREATE TABLE IF NOT EXISTS adm_licenca (
    id BIGSERIAL PRIMARY KEY,
    edicao VARCHAR(20) NOT NULL DEFAULT 'STARTER',
    chave_licenca VARCHAR(500),
    titular VARCHAR(200),
    validade DATE,
    ativa BOOLEAN DEFAULT TRUE NOT NULL,
    active BOOLEAN DEFAULT TRUE NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at TIMESTAMP
);

-- Edição ativa por omissão: Professional (mantém o comportamento atual, todos os módulos ativos).
INSERT INTO adm_licenca (edicao, titular, ativa, active)
SELECT 'PROFESSIONAL', 'Kubata', TRUE, TRUE
WHERE NOT EXISTS (SELECT 1 FROM adm_licenca);

-- Matriz de licenciamento por edição (Kubata Starter / POS / Professional).
INSERT INTO adm_modulos_ativos (edicao, codigo_modulo, ativo)
SELECT v.edicao, v.codigo_modulo, v.ativo
FROM (
    SELECT 'STARTER' AS edicao, 'VENDAS' AS codigo_modulo, TRUE AS ativo
    UNION ALL SELECT 'STARTER', 'STOCK', TRUE
    UNION ALL SELECT 'STARTER', 'COMPRAS', FALSE
    UNION ALL SELECT 'STARTER', 'FINANCEIRO', FALSE
    UNION ALL SELECT 'STARTER', 'CONTABILIDADE', FALSE
    UNION ALL SELECT 'STARTER', 'RH', FALSE
    UNION ALL SELECT 'STARTER', 'FISCAL', FALSE
    UNION ALL SELECT 'STARTER', 'POS', FALSE
    UNION ALL SELECT 'POS', 'VENDAS', TRUE
    UNION ALL SELECT 'POS', 'POS', TRUE
    UNION ALL SELECT 'POS', 'STOCK', TRUE
    UNION ALL SELECT 'POS', 'COMPRAS', FALSE
    UNION ALL SELECT 'POS', 'FINANCEIRO', FALSE
    UNION ALL SELECT 'POS', 'CONTABILIDADE', FALSE
    UNION ALL SELECT 'POS', 'RH', FALSE
    UNION ALL SELECT 'POS', 'FISCAL', FALSE
    UNION ALL SELECT 'PROFESSIONAL', 'VENDAS', TRUE
    UNION ALL SELECT 'PROFESSIONAL', 'POS', TRUE
    UNION ALL SELECT 'PROFESSIONAL', 'STOCK', TRUE
    UNION ALL SELECT 'PROFESSIONAL', 'COMPRAS', TRUE
    UNION ALL SELECT 'PROFESSIONAL', 'FINANCEIRO', TRUE
    UNION ALL SELECT 'PROFESSIONAL', 'CONTABILIDADE', TRUE
    UNION ALL SELECT 'PROFESSIONAL', 'RH', TRUE
    UNION ALL SELECT 'PROFESSIONAL', 'FISCAL', TRUE
) v
WHERE NOT EXISTS (
    SELECT 1 FROM adm_modulos_ativos m
    WHERE m.edicao = v.edicao AND m.codigo_modulo = v.codigo_modulo
);
