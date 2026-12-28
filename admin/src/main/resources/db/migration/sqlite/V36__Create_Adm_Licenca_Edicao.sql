-- V36: Licenciamento por edição do produto (Kubata Starter / POS / Professional).
--
-- A aplicação Faturação cria estas tabelas na migração V62. Como a base de dados é
-- partilhada por todas as aplicações Kubata e o Administrator pode ser executado
-- isoladamente sobre uma base nova, garantimos aqui a sua existência (idempotente).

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

CREATE TABLE IF NOT EXISTS adm_modulos_ativos (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    edicao VARCHAR(20) NOT NULL,
    codigo_modulo VARCHAR(30) NOT NULL,
    ativo BOOLEAN DEFAULT 1 NOT NULL,
    active BOOLEAN DEFAULT 1 NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at TIMESTAMP,
    UNIQUE (edicao, codigo_modulo)
);

-- Edição ativa por omissão: Professional (mantém o comportamento atual, todos os módulos ativos).
-- Inserção condicional para evitar duplicação quando a migração V62 do Fatucação já semeou o registo.
INSERT INTO adm_licenca (edicao, titular, ativa, active)
SELECT 'PROFESSIONAL', 'Kubata', 1, 1
WHERE NOT EXISTS (SELECT 1 FROM adm_licenca);

-- Matriz de licenciamento por edição.
INSERT OR IGNORE INTO adm_modulos_ativos (edicao, codigo_modulo, ativo) VALUES
('STARTER', 'VENDAS', 1),
('STARTER', 'STOCK', 1),
('STARTER', 'COMPRAS', 0),
('STARTER', 'FINANCEIRO', 0),
('STARTER', 'CONTABILIDADE', 0),
('STARTER', 'RH', 0),
('STARTER', 'FISCAL', 0),
('STARTER', 'POS', 0),
('POS', 'VENDAS', 1),
('POS', 'POS', 1),
('POS', 'STOCK', 1),
('POS', 'COMPRAS', 0),
('POS', 'FINANCEIRO', 0),
('POS', 'CONTABILIDADE', 0),
('POS', 'RH', 0),
('POS', 'FISCAL', 0),
('PROFESSIONAL', 'VENDAS', 1),
('PROFESSIONAL', 'POS', 1),
('PROFESSIONAL', 'STOCK', 1),
('PROFESSIONAL', 'COMPRAS', 1),
('PROFESSIONAL', 'FINANCEIRO', 1),
('PROFESSIONAL', 'CONTABILIDADE', 1),
('PROFESSIONAL', 'RH', 1),
('PROFESSIONAL', 'FISCAL', 1);
