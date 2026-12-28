-- Migration V60: Guarda de dados da empresa (não altera estrutura).
-- A Faturação passou a ler a tabela partilhada 'empresas' (entidade core.domain.Empresa),
-- administrada pelo Kubata Administrator. Esta guarda preserva, para instalações já em uso,
-- a empresa configurada na antiga tabela 'empresa'; nunca duplica um NIF já registado e
-- só marca como predefinida quando a instalação ainda não tem nenhuma empresa.
-- 'capital_social' e 'slogan' ficam de fora: na tabela antiga eram texto livre sem formato
-- numérico garantido, e um valor interpretado errado num campo fiscal seria pior que vazio.
-- A tabela 'empresa' mantém-se física para permitir rollback por leitura.
--
-- A tabela partilhada 'empresas' é criada de forma idempotente para que a cadeia de migrações
-- da Faturação seja autossuficiente (mesmo padrão de 'backup_config'): quando o Kubata
-- Administrator já a criou, este CREATE IF NOT EXISTS é um no-op. O esquema replica a
-- definição do Administrator (V1 + V7 + V8 + V17 + V24).

CREATE TABLE IF NOT EXISTS empresas (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    nome        TEXT NOT NULL,
    nif         TEXT,
    nif_fiscal  TEXT,
    nif_seguranca_social TEXT,
    email       TEXT,
    telefone    TEXT,
    fax         TEXT,
    website     TEXT,
    morada      TEXT,
    codigo_postal TEXT,
    locality    TEXT,
    cae         TEXT,
    capital_social REAL,
    regime_fiscal TEXT,
    modulos     TEXT,
    setores     TEXT,
    ativa       INTEGER DEFAULT 1,
    active      INTEGER DEFAULT 1,
    created_at  TEXT,
    updated_at  TEXT,
    banco       TEXT,
    caixa_postal TEXT,
    telemovel   TEXT,
    iban        TEXT,
    conta_bancaria TEXT,
    descricao_actividade TEXT,
    data_constituicao TEXT,
    conservatoria TEXT,
    matricula_comercial TEXT,
    numero_certificado_agt TEXT,
    versao_certificado_agt TEXT,
    data_certificado_agt TEXT,
    hash_certificado_agt TEXT,
    moeda_base  TEXT DEFAULT 'AOA',
    casas_decimais_valor INTEGER DEFAULT 2,
    casas_decimais_quantidade INTEGER DEFAULT 3,
    exercicio_actual INTEGER,
    logotipo    BLOB,
    logotipo_mime_type TEXT,
    rodape_documento TEXT,
    mensagem_fatura TEXT,
    nome_comercial TEXT,
    tipo_contribuinte TEXT,
    municipio   TEXT,
    provincia   TEXT,
    pais        TEXT DEFAULT 'AO',
    identificador TEXT,
    bairro_fiscal TEXT,
    volume_negocios_previsto REAL,
    capital_nacional REAL,
    capital_estrangeiro REAL,
    capital_publico REAL,
    ano_inicio  INTEGER,
    moeda_alternativa TEXT,
    predefinida INTEGER NOT NULL DEFAULT 0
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
       1,
       CASE WHEN (SELECT COUNT(*) FROM empresas) = 0 THEN 1 ELSE 0 END,
       1,
       datetime('now'),
       datetime('now')
FROM empresa e
WHERE e.nome IS NOT NULL
  AND e.nif IS NOT NULL
  AND e.id = (SELECT MIN(id) FROM empresa)
  AND NOT EXISTS (SELECT 1 FROM empresas p WHERE p.nif = e.nif);
