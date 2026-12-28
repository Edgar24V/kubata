-- PDV: Pagamentos ao nível do documento (troco, turno, posto, idempotência)
CREATE TABLE pagamentos_documento (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6),
    active TINYINT(1) NOT NULL DEFAULT 1,
    fatura_id BIGINT NOT NULL,
    caixa_id BIGINT,
    posto_id BIGINT,
    metodo VARCHAR(50) NOT NULL,
    valor DECIMAL(19, 2) NOT NULL,
    troco DECIMAL(19, 2) NOT NULL DEFAULT 0,
    idempotency_key VARCHAR(80),
    CONSTRAINT uq_pagamentos_documento_idem UNIQUE (idempotency_key, metodo),
    FOREIGN KEY (fatura_id) REFERENCES faturas(id),
    FOREIGN KEY (caixa_id) REFERENCES caixa(id),
    FOREIGN KEY (posto_id) REFERENCES postos_pdv(id),
    INDEX idx_pagamentos_documento_fatura (fatura_id),
    INDEX idx_pagamentos_documento_caixa (caixa_id),
    INDEX idx_pagamentos_documento_idem (idempotency_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
