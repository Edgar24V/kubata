-- PDV: Campos adicionais ao estilo PRIMAVERA V10 no cadastro de Posto de Venda (SQLite)
-- O PdvSchemaCallback/PostoPdvAdminService garante idempotência se a coluna já existir.
ALTER TABLE postos_pdv ADD COLUMN empresa_id INTEGER;
ALTER TABLE postos_pdv ADD COLUMN tipo_documento VARCHAR(20) DEFAULT 'FR';
ALTER TABLE postos_pdv ADD COLUMN cliente_padrao_id INTEGER;
ALTER TABLE postos_pdv ADD COLUMN moeda VARCHAR(10) DEFAULT 'AOA';
ALTER TABLE postos_pdv ADD COLUMN formas_pagamento VARCHAR(255) DEFAULT 'DINHEIRO,CARTAO_POS,TRANSFERENCIA_BANCARIA';
ALTER TABLE postos_pdv ADD COLUMN ruptura_stock_modo VARCHAR(20) DEFAULT 'BLOQUEAR';
ALTER TABLE postos_pdv ADD COLUMN caixa_tesouraria_nome VARCHAR(150);
