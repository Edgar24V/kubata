-- PDV: Postos/terminais de frente de loja
CREATE TABLE postos_pdv (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6),
    active TINYINT(1) NOT NULL DEFAULT 1,
    codigo VARCHAR(50) NOT NULL,
    nome VARCHAR(150) NOT NULL,
    localizacao VARCHAR(255),
    armazem_id BIGINT,
    serie_id BIGINT,
    impressora VARCHAR(255),
    desconto_max_percentual DECIMAL(5, 2),
    permitir_stock_negativo TINYINT(1) NOT NULL DEFAULT 0,
    observacoes TEXT,
    CONSTRAINT uq_postos_pdv_codigo UNIQUE (codigo),
    FOREIGN KEY (armazem_id) REFERENCES armazens(id),
    FOREIGN KEY (serie_id) REFERENCES series(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
