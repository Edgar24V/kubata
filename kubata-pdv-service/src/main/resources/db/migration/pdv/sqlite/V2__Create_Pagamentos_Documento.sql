-- PDV: Pagamentos ao nível do documento (troco, turno, posto, idempotência)
CREATE TABLE IF NOT EXISTS pagamentos_documento (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP,
    active BOOLEAN NOT NULL DEFAULT 1,
    fatura_id INTEGER NOT NULL,
    caixa_id INTEGER,
    posto_id INTEGER,
    metodo VARCHAR(50) NOT NULL,
    valor DECIMAL(19, 2) NOT NULL,
    troco DECIMAL(19, 2) NOT NULL DEFAULT 0,
    idempotency_key VARCHAR(80),
    CONSTRAINT uq_pagamentos_documento_idem UNIQUE (idempotency_key, metodo),
    FOREIGN KEY (fatura_id) REFERENCES faturas(id),
    FOREIGN KEY (caixa_id) REFERENCES caixa(id),
    FOREIGN KEY (posto_id) REFERENCES postos_pdv(id)
);

CREATE INDEX IF NOT EXISTS idx_pagamentos_documento_fatura ON pagamentos_documento(fatura_id);
CREATE INDEX IF NOT EXISTS idx_pagamentos_documento_caixa ON pagamentos_documento(caixa_id);
CREATE INDEX IF NOT EXISTS idx_pagamentos_documento_idem ON pagamentos_documento(idempotency_key);
