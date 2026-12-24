-- V62: Contas correntes (Tesouraria) e licenciamento modular por edição.
--
-- 1. contas_correntes            -> conta corrente de clientes/fornecedores (multi-empresa via empresa_id)
-- 2. movimentos_conta_corrente   -> movimentos de débito/crédito, sempre com o documento de origem
-- 3. adm_modulos_ativos          -> flags de licença (edição x módulo x ativo)
-- 4. adm_licenca                 -> edição ativa da instalação (Starter / POS / Professional)

CREATE TABLE IF NOT EXISTS contas_correntes (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    empresa_id INTEGER,
    tipo VARCHAR(20) NOT NULL,          -- CLIENTE / FORNECEDOR
    entidade_id INTEGER NOT NULL,       -- id do cliente ou do fornecedor
    descricao VARCHAR(255),
    active BOOLEAN DEFAULT 1 NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at TIMESTAMP,
    UNIQUE (empresa_id, tipo, entidade_id)
);

CREATE TABLE IF NOT EXISTS movimentos_conta_corrente (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    conta_corrente_id INTEGER NOT NULL,
    tipo VARCHAR(10) NOT NULL,          -- DEBITO / CREDITO
    valor DECIMAL(19, 2) NOT NULL,
    documento_origem VARCHAR(60),
    tipo_documento VARCHAR(30),
    descricao VARCHAR(255),
    data_movimento DATE NOT NULL,
    usuario_id INTEGER,
    active BOOLEAN DEFAULT 1 NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at TIMESTAMP,
    FOREIGN KEY (conta_corrente_id) REFERENCES contas_correntes(id)
);

CREATE INDEX IF NOT EXISTS idx_mcc_conta ON movimentos_conta_corrente(conta_corrente_id);

CREATE TABLE IF NOT EXISTS adm_modulos_ativos (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    edicao VARCHAR(20) NOT NULL,        -- STARTER / POS / PROFESSIONAL
    codigo_modulo VARCHAR(30) NOT NULL, -- VENDAS / STOCK / COMPRAS / FINANCEIRO / CONTABILIDADE / RH / FISCAL / POS
    ativo BOOLEAN DEFAULT 1 NOT NULL,
    active BOOLEAN DEFAULT 1 NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at TIMESTAMP,
    UNIQUE (edicao, codigo_modulo)
);

CREATE TABLE IF NOT EXISTS adm_licenca (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    edicao VARCHAR(20) NOT NULL DEFAULT 'STARTER',
    chave_licenca VARCHAR(500),
    titular VARCHAR(200),
    validade DATE,
    ativa BOOLEAN DEFAULT 1 NOT NULL,
    active BOOLEAN DEFAULT 1 NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at TIMESTAMP
);

-- Edição ativa por omissão: Professional (mantém o comportamento atual, todos os módulos ativos).
INSERT OR IGNORE INTO adm_licenca (edicao, titular, ativa, active)
VALUES ('PROFESSIONAL', 'Kubata', 1, 1);

-- Matriz de licenciamento por edição (Kubata Starter / POS / Professional).
INSERT OR IGNORE INTO adm_modulos_ativos (edicao, codigo_modulo, ativo) VALUES
-- Kubata Starter: apenas Vendas, Stock básico e Clientes
('STARTER', 'VENDAS', 1),
('STARTER', 'STOCK', 1),
('STARTER', 'COMPRAS', 0),
('STARTER', 'FINANCEIRO', 0),
('STARTER', 'CONTABILIDADE', 0),
('STARTER', 'RH', 0),
('STARTER', 'FISCAL', 0),
('STARTER', 'POS', 0),
-- Kubata POS: interface tátil sobre o mesmo VendasService (+ Stock)
('POS', 'VENDAS', 1),
('POS', 'POS', 1),
('POS', 'STOCK', 1),
('POS', 'COMPRAS', 0),
('POS', 'FINANCEIRO', 0),
('POS', 'CONTABILIDADE', 0),
('POS', 'RH', 0),
('POS', 'FISCAL', 0),
-- Kubata Professional: todos os módulos e listeners de integração autónoma ativos
('PROFESSIONAL', 'VENDAS', 1),
('PROFESSIONAL', 'POS', 1),
('PROFESSIONAL', 'STOCK', 1),
('PROFESSIONAL', 'COMPRAS', 1),
('PROFESSIONAL', 'FINANCEIRO', 1),
('PROFESSIONAL', 'CONTABILIDADE', 1),
('PROFESSIONAL', 'RH', 1),
('PROFESSIONAL', 'FISCAL', 1);
