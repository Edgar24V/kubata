-- Cria as tabelas RBAC necessárias ao módulo Faturação (PostgreSQL).
-- Executa depois da V45 e antes da V46/V48/V49, que inserem permissões nestas tabelas.
-- Espelho PostgreSQL da migração SQLite V47_1.

CREATE TABLE IF NOT EXISTS adm_perfil_acesso (
    id BIGSERIAL PRIMARY KEY,
    codigo VARCHAR(20) NOT NULL UNIQUE,
    descricao VARCHAR(100) NOT NULL,
    observacoes VARCHAR(500),
    sistema BOOLEAN DEFAULT FALSE,
    activo BOOLEAN DEFAULT TRUE,
    empresa_id BIGINT
);

CREATE TABLE IF NOT EXISTS adm_permissao_perfil (
    id BIGSERIAL PRIMARY KEY,
    perfil_id BIGINT NOT NULL,
    modulo VARCHAR(50) NOT NULL,
    recurso VARCHAR(50) NOT NULL,
    operacao VARCHAR(50) NOT NULL,
    permitido BOOLEAN DEFAULT FALSE NOT NULL,
    valor_restricao VARCHAR(255),
    CONSTRAINT uk_permissao_perfil
        UNIQUE (perfil_id, modulo, recurso, operacao),
    CONSTRAINT fk_permissao_perfil
        FOREIGN KEY (perfil_id)
        REFERENCES adm_perfil_acesso(id)
        ON DELETE CASCADE
);

INSERT INTO adm_perfil_acesso (codigo, descricao, sistema, activo)
SELECT 'ADMIN', 'Administrador do Sistema', TRUE, TRUE
WHERE NOT EXISTS (SELECT 1 FROM adm_perfil_acesso WHERE codigo = 'ADMIN');

INSERT INTO adm_perfil_acesso (codigo, descricao, sistema, activo)
SELECT 'CONSULTOR', 'Perfil de Consulta Global', TRUE, TRUE
WHERE NOT EXISTS (SELECT 1 FROM adm_perfil_acesso WHERE codigo = 'CONSULTOR');
