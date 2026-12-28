-- Contabilidade PDV: Plano de contas, lançamentos contabilísticos e linhas de lançamento
CREATE TABLE IF NOT EXISTS ctb_plano_contas (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP,
    active BOOLEAN NOT NULL DEFAULT 1,
    codigo VARCHAR(30) NOT NULL,
    designacao VARCHAR(180) NOT NULL,
    tipo VARCHAR(30) NOT NULL,
    natureza VARCHAR(20) NOT NULL,
    aceita_lancamentos BOOLEAN NOT NULL DEFAULT 1,
    CONSTRAINT uq_ctb_plano_contas_codigo UNIQUE (codigo)
);

CREATE TABLE IF NOT EXISTS ctb_lancamentos_contabeis (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP,
    active BOOLEAN NOT NULL DEFAULT 1,
    numero VARCHAR(60) NOT NULL,
    data_lancamento TIMESTAMP NOT NULL,
    diario VARCHAR(40) NOT NULL,
    descricao VARCHAR(255) NOT NULL,
    origem_tipo VARCHAR(40),
    origem_id BIGINT,
    origem_numero VARCHAR(80),
    estado VARCHAR(20) NOT NULL,
    CONSTRAINT uq_ctb_lancamentos_numero UNIQUE (numero)
);

CREATE INDEX IF NOT EXISTS idx_ctb_lancamentos_origem ON ctb_lancamentos_contabeis (origem_tipo, origem_id);
CREATE INDEX IF NOT EXISTS idx_ctb_lancamentos_estado ON ctb_lancamentos_contabeis (estado);

CREATE TABLE IF NOT EXISTS ctb_linhas_lancamento (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP,
    active BOOLEAN NOT NULL DEFAULT 1,
    lancamento_id INTEGER NOT NULL,
    conta_id INTEGER NOT NULL,
    descricao VARCHAR(255),
    debito DECIMAL(19, 2) NOT NULL DEFAULT 0,
    credito DECIMAL(19, 2) NOT NULL DEFAULT 0,
    FOREIGN KEY (lancamento_id) REFERENCES ctb_lancamentos_contabeis(id),
    FOREIGN KEY (conta_id) REFERENCES ctb_plano_contas(id)
);

CREATE INDEX IF NOT EXISTS idx_ctb_linhas_lancamento_cab ON ctb_linhas_lancamento (lancamento_id);
