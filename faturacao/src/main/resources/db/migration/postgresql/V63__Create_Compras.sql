-- V63: Documentos de compra (faturas de fornecedor) e respetivas linhas.
--
-- 1. compras       -> cabeçalho do documento de compra
-- 2. itens_compra  -> linhas com produto, quantidade e preço de compra
--
-- A entrada de stock, a atualização do custo médio e a criação da dívida na
-- conta corrente do fornecedor são desencadeadas pelo CompraRegistadaEvent,
-- dentro da mesma transação do documento.

CREATE TABLE IF NOT EXISTS compras (
    id BIGSERIAL PRIMARY KEY,
    fornecedor_id BIGINT REFERENCES fornecedores(id),
    numero VARCHAR(60),
    data_emissao DATE NOT NULL,
    data_vencimento DATE,
    observacoes VARCHAR(500),
    total DECIMAL(19, 2) NOT NULL DEFAULT 0,
    total_imposto DECIMAL(19, 2) NOT NULL DEFAULT 0,
    active BOOLEAN DEFAULT TRUE NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at TIMESTAMP
);

CREATE TABLE IF NOT EXISTS itens_compra (
    id BIGSERIAL PRIMARY KEY,
    compra_id BIGINT NOT NULL REFERENCES compras(id),
    produto_id BIGINT,
    descricao VARCHAR(255) NOT NULL,
    quantidade INTEGER NOT NULL,
    preco_unitario DECIMAL(19, 2) NOT NULL DEFAULT 0,
    percentual_iva DECIMAL(5, 2) NOT NULL DEFAULT 0,
    subtotal DECIMAL(19, 2) NOT NULL DEFAULT 0,
    valor_iva DECIMAL(19, 2) NOT NULL DEFAULT 0,
    total DECIMAL(19, 2) NOT NULL DEFAULT 0,
    active BOOLEAN DEFAULT TRUE NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_itens_compra_compra ON itens_compra(compra_id);
