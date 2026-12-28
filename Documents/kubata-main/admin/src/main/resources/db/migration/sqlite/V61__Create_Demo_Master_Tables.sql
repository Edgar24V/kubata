-- V61: Garantir tabelas de dados mestres usadas por Dados de Demonstração no Administrator
-- quando o Kubata Administrator arranca isoladamente sobre uma base SQLite nova
-- (antes de o módulo Faturação ter corrido a sua migração inicial).
-- Todas as definições usam CREATE TABLE IF NOT EXISTS para preservar bases já existentes.

CREATE TABLE IF NOT EXISTS categorias (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    nome VARCHAR(255) NOT NULL UNIQUE,
    descricao TEXT,
    active BOOLEAN DEFAULT 1 NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at TIMESTAMP
);

CREATE TABLE IF NOT EXISTS produtos (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    nome VARCHAR(255) NOT NULL,
    descricao TEXT,
    codigo_barra VARCHAR(255) NOT NULL UNIQUE,
    preco_unitario DECIMAL(19, 2) NOT NULL,
    preco_compra DECIMAL(19, 2) DEFAULT 0.00,
    percentual_iva DECIMAL(5, 2) DEFAULT 14.00 NOT NULL,
    unidade_medida VARCHAR(20) DEFAULT 'UNIDADE' NOT NULL,
    unidade_compra VARCHAR(20) DEFAULT 'UNIDADE',
    fator_conversao DECIMAL(19, 4) DEFAULT 1.0000,
    step_venda DECIMAL(19, 3),
    casas_decimais_quantidade INTEGER,
    stock INTEGER DEFAULT 0 NOT NULL,
    stock_minimo INTEGER DEFAULT 5 NOT NULL,
    stock_maximo INTEGER,
    marca VARCHAR(255),
    localizacao VARCHAR(255),
    categoria_id INTEGER,
    imposto_id INTEGER,
    sujeito_retencao BOOLEAN DEFAULT 0 NOT NULL,
    active BOOLEAN DEFAULT 1 NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at TIMESTAMP,
    FOREIGN KEY (categoria_id) REFERENCES categorias(id)
);

CREATE TABLE IF NOT EXISTS clientes (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    nome VARCHAR(255) NOT NULL,
    nif VARCHAR(255) NOT NULL UNIQUE,
    endereco VARCHAR(255),
    cidade VARCHAR(255),
    telefone VARCHAR(255),
    email VARCHAR(255),
    tipo VARCHAR(50) NOT NULL,
    data_nascimento DATE,
    genero VARCHAR(50),
    estado_civil VARCHAR(50),
    bi VARCHAR(100),
    passaporte VARCHAR(100),
    provincia VARCHAR(100),
    municipio VARCHAR(100),
    categoria_cliente VARCHAR(100),
    limite_credito DECIMAL(19, 2),
    estatuto VARCHAR(100),
    active BOOLEAN DEFAULT 1 NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at TIMESTAMP
);

CREATE TABLE IF NOT EXISTS fornecedores (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    nome VARCHAR(255) NOT NULL,
    nif VARCHAR(255) UNIQUE,
    telefone VARCHAR(255),
    email VARCHAR(255),
    endereco TEXT,
    cidade VARCHAR(255),
    pessoa_contacto VARCHAR(255),
    observacoes TEXT,
    termos_pagamento VARCHAR(255),
    avaliacao INTEGER,
    active BOOLEAN DEFAULT 1 NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at TIMESTAMP
);
