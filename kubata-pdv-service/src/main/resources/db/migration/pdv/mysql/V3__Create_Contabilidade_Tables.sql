-- Contabilidade PDV: Plano de contas, lançamentos contabilísticos e linhas de lançamento
CREATE TABLE IF NOT EXISTS ctb_plano_contas (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6),
    active TINYINT(1) NOT NULL DEFAULT 1,
    codigo VARCHAR(30) NOT NULL,
    designacao VARCHAR(180) NOT NULL,
    tipo VARCHAR(30) NOT NULL,
    natureza VARCHAR(20) NOT NULL,
    aceita_lancamentos TINYINT(1) NOT NULL DEFAULT 1,
    CONSTRAINT uq_ctb_plano_contas_codigo UNIQUE (codigo)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS ctb_lancamentos_contabeis (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6),
    active TINYINT(1) NOT NULL DEFAULT 1,
    numero VARCHAR(60) NOT NULL,
    data_lancamento DATETIME(6) NOT NULL,
    diario VARCHAR(40) NOT NULL,
    descricao VARCHAR(255) NOT NULL,
    origem_tipo VARCHAR(40),
    origem_id BIGINT,
    origem_numero VARCHAR(80),
    estado VARCHAR(20) NOT NULL,
    CONSTRAINT uq_ctb_lancamentos_numero UNIQUE (numero),
    INDEX idx_ctb_lancamentos_origem (origem_tipo, origem_id),
    INDEX idx_ctb_lancamentos_estado (estado)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS ctb_linhas_lancamento (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6),
    active TINYINT(1) NOT NULL DEFAULT 1,
    lancamento_id BIGINT NOT NULL,
    conta_id BIGINT NOT NULL,
    descricao VARCHAR(255),
    debito DECIMAL(19, 2) NOT NULL DEFAULT 0,
    credito DECIMAL(19, 2) NOT NULL DEFAULT 0,
    FOREIGN KEY (lancamento_id) REFERENCES ctb_lancamentos_contabeis(id),
    FOREIGN KEY (conta_id) REFERENCES ctb_plano_contas(id),
    INDEX idx_ctb_linhas_lancamento_cab (lancamento_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
