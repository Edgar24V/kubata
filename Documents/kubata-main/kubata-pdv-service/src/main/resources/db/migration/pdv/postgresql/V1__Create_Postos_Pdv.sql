-- PDV: Postos/terminais de frente de loja
CREATE TABLE IF NOT EXISTS postos_pdv (
    id BIGSERIAL PRIMARY KEY,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    codigo VARCHAR(50) NOT NULL,
    nome VARCHAR(150) NOT NULL,
    localizacao VARCHAR(255),
    armazem_id BIGINT,
    serie_id BIGINT,
    impressora VARCHAR(255),
    desconto_max_percentual NUMERIC(5, 2),
    permitir_stock_negativo BOOLEAN NOT NULL DEFAULT FALSE,
    observacoes TEXT,
    CONSTRAINT uq_postos_pdv_codigo UNIQUE (codigo),
    FOREIGN KEY (armazem_id) REFERENCES armazens(id),
    FOREIGN KEY (serie_id) REFERENCES series(id)
);
