-- Migration V60: Guarda de dados da empresa (não altera estrutura).
-- Espelho PostgreSQL da guarda 'empresa -> empresas'.
-- A tabela partilhada 'empresas' é criada de forma idempotente para que a cadeia de migrações
-- da Faturação seja autossuficiente (mesmo padrão de 'backup_config' e da cadeia SQLite):
-- quando o Kubata Administrator já a criou, este CREATE IF NOT EXISTS é um no-op.
-- 'capital_social' e 'slogan' ficam de fora: texto livre sem formato numérico garantido.

CREATE TABLE IF NOT EXISTS empresas (
    id          BIGSERIAL PRIMARY KEY,
    nome        VARCHAR(255) NOT NULL,
    nif         VARCHAR(255),
    nif_fiscal  VARCHAR(255),
    nif_seguranca_social VARCHAR(255),
    email       VARCHAR(255),
    telefone    VARCHAR(255),
    fax         VARCHAR(255),
    website     VARCHAR(255),
    morada      VARCHAR(255),
    codigo_postal VARCHAR(255),
    locality    VARCHAR(255),
    cae         VARCHAR(255),
    capital_social NUMERIC(19,4),
    regime_fiscal VARCHAR(255),
    modulos     TEXT,
    setores     TEXT,
    ativa       BOOLEAN DEFAULT TRUE NOT NULL,
    active      BOOLEAN DEFAULT TRUE NOT NULL,
    created_at  TIMESTAMP,
    updated_at  TIMESTAMP,
    banco       VARCHAR(255),
    caixa_postal VARCHAR(255),
    telemovel   VARCHAR(255),
    iban        VARCHAR(255),
    conta_bancaria VARCHAR(255),
    descricao_actividade VARCHAR(255),
    data_constituicao DATE,
    conservatoria VARCHAR(255),
    matricula_comercial VARCHAR(255),
    numero_certificado_agt VARCHAR(255),
    versao_certificado_agt VARCHAR(255),
    data_certificado_agt DATE,
    hash_certificado_agt VARCHAR(255),
    moeda_base  VARCHAR(10) DEFAULT 'AOA',
    casas_decimais_valor INTEGER DEFAULT 2,
    casas_decimais_quantidade INTEGER DEFAULT 3,
    exercicio_actual INTEGER,
    logotipo    BYTEA,
    logotipo_mime_type VARCHAR(255),
    rodape_documento VARCHAR(500),
    mensagem_fatura VARCHAR(255),
    nome_comercial VARCHAR(255),
    tipo_contribuinte VARCHAR(50),
    municipio   VARCHAR(255),
    provincia   VARCHAR(255),
    pais        VARCHAR(10) DEFAULT 'AO',
    identificador VARCHAR(3),
    bairro_fiscal VARCHAR(255),
    volume_negocios_previsto NUMERIC(19,4),
    capital_nacional NUMERIC(19,4),
    capital_estrangeiro NUMERIC(19,4),
    capital_publico NUMERIC(19,4),
    ano_inicio  INTEGER,
    moeda_alternativa VARCHAR(10),
    predefinida BOOLEAN NOT NULL DEFAULT FALSE
);

INSERT INTO empresas (nome, nif, morada, locality, email, telefone, regime_fiscal, website,
                      conservatoria, banco, iban, logotipo,
                      ativa, predefinida, active, created_at, updated_at)
SELECT e.nome,
       e.nif,
       e.endereco,
       e.cidade,
       e.email,
       e.telefone,
       e.regime_iva,
       e.website,
       e.conservatoria,
       e.banco1,
       e.iban1,
       e.logotipo,
       TRUE,
       (SELECT COUNT(*) FROM empresas) = 0,
       TRUE,
       now(),
       now()
FROM empresa e
WHERE e.nome IS NOT NULL
  AND e.nif IS NOT NULL
  AND e.id = (SELECT MIN(id) FROM empresa)
  AND NOT EXISTS (SELECT 1 FROM empresas p WHERE p.nif = e.nif);
