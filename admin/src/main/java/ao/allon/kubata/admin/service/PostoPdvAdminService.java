package ao.allon.kubata.admin.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Serviço administrativo de gestão da tabela {@code postos_pdv} via JDBC,
 * seguindo o modelo de parametrização do PRIMAVERA V10 (Empresa, Documento/Série,
 * Cliente Padrão, Armazém, Caixa/Tesouraria, Formas de Pagamento e Ruptura de Stock).
 */
@Service
public class PostoPdvAdminService {

    private static final Logger log = LoggerFactory.getLogger(PostoPdvAdminService.class);

    public record PostoPdvDto(
            Long id,
            String codigo,
            String nome,
            String localizacao,
            Long empresaId,
            String empresaNome,
            String tipoDocumento,
            Long armazemId,
            String armazemNome,
            Long serieId,
            String serieNome,
            Long clientePadraoId,
            String clientePadraoNome,
            String moeda,
            String caixaTesourariaNome,
            String formasPagamento,
            String rupturaStockModo,
            String impressora,
            BigDecimal descontoMaxPercentual,
            boolean permitirStockNegativo,
            String observacoes,
            boolean active
    ) {}

    public record LookupItem(Long id, String label) {
        @Override
        public String toString() {
            return label == null ? "" : label;
        }
    }

    public record DiagnosticoItem(String etapa, String titulo, boolean ok, String detalhe) {}

    private final JdbcTemplate jdbc;
    private final DataSource dataSource;
    private volatile boolean schemaChecked;

    public PostoPdvAdminService(JdbcTemplate jdbc, DataSource dataSource) {
        this.jdbc = jdbc;
        this.dataSource = dataSource;
    }

    public List<PostoPdvDto> findAll() {
        ensureSchema();
        List<LookupItem> empresas = listEmpresas();
        List<LookupItem> armazens = listArmazens();
        List<LookupItem> series = listSeries();
        List<LookupItem> clientes = listClientes();

        String sql = """
                SELECT id, codigo, nome, localizacao,
                       empresa_id, tipo_documento, armazem_id, serie_id,
                       cliente_padrao_id, moeda, caixa_tesouraria_nome,
                       formas_pagamento, ruptura_stock_modo,
                       impressora, desconto_max_percentual, permitir_stock_negativo,
                       observacoes, active
                FROM postos_pdv
                ORDER BY active DESC, nome ASC
                """;
        return jdbc.query(sql, (rs, rowNum) -> {
            Long empresaId = toLong(rs.getObject("empresa_id"));
            Long armazemId = toLong(rs.getObject("armazem_id"));
            Long serieId = toLong(rs.getObject("serie_id"));
            Long clienteId = toLong(rs.getObject("cliente_padrao_id"));
            String tipoDoc = rs.getString("tipo_documento");
            String moeda = rs.getString("moeda");
            String formas = rs.getString("formas_pagamento");
            String ruptura = rs.getString("ruptura_stock_modo");
            return new PostoPdvDto(
                    rs.getLong("id"),
                    rs.getString("codigo"),
                    rs.getString("nome"),
                    rs.getString("localizacao"),
                    empresaId,
                    resolveLabel(empresas, empresaId),
                    tipoDoc == null || tipoDoc.isBlank() ? "FR" : tipoDoc,
                    armazemId,
                    resolveLabel(armazens, armazemId),
                    serieId,
                    resolveLabel(series, serieId),
                    clienteId,
                    resolveLabel(clientes, clienteId),
                    moeda == null || moeda.isBlank() ? "AOA" : moeda,
                    rs.getString("caixa_tesouraria_nome"),
                    formas == null || formas.isBlank() ? "DINHEIRO,CARTAO_POS,TRANSFERENCIA_BANCARIA" : formas,
                    ruptura == null || ruptura.isBlank() ? "BLOQUEAR" : ruptura,
                    rs.getString("impressora"),
                    rs.getBigDecimal("desconto_max_percentual"),
                    toBool(rs.getObject("permitir_stock_negativo")),
                    rs.getString("observacoes"),
                    toBool(rs.getObject("active"))
            );
        });
    }

    public void save(PostoPdvDto dto) {
        ensureSchema();
        if (dto.codigo() == null || dto.codigo().isBlank()) {
            throw new IllegalArgumentException("O código do posto é obrigatório.");
        }
        if (dto.nome() == null || dto.nome().isBlank()) {
            throw new IllegalArgumentException("O nome do posto é obrigatório.");
        }

        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        String codigo = dto.codigo().trim().toUpperCase(Locale.ROOT);
        String nome = dto.nome().trim();
        String tipoDoc = dto.tipoDocumento() == null || dto.tipoDocumento().isBlank() ? "FR" : dto.tipoDocumento().trim();
        String moeda = dto.moeda() == null || dto.moeda().isBlank() ? "AOA" : dto.moeda().trim().toUpperCase(Locale.ROOT);
        String formas = dto.formasPagamento() == null || dto.formasPagamento().isBlank()
                ? "DINHEIRO,CARTAO_POS,TRANSFERENCIA_BANCARIA" : dto.formasPagamento().trim();
        String ruptura = dto.rupturaStockModo() == null || dto.rupturaStockModo().isBlank()
                ? (dto.permitirStockNegativo() ? "IGNORAR" : "BLOQUEAR") : dto.rupturaStockModo().trim();

        if (dto.id() == null) {
            Integer count = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM postos_pdv WHERE UPPER(codigo) = ?",
                    Integer.class, codigo);
            if (count != null && count > 0) {
                throw new IllegalArgumentException("Já existe um posto PDV com o código " + codigo + ".");
            }
            jdbc.update("""
                    INSERT INTO postos_pdv (
                        created_at, updated_at, active, codigo, nome, localizacao,
                        empresa_id, tipo_documento, armazem_id, serie_id,
                        cliente_padrao_id, moeda, caixa_tesouraria_nome,
                        formas_pagamento, ruptura_stock_modo,
                        impressora, desconto_max_percentual,
                        permitir_stock_negativo, observacoes
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    now, now, dto.active(), codigo, nome,
                    blankToNull(dto.localizacao()),
                    dto.empresaId(), tipoDoc,
                    dto.armazemId(), dto.serieId(),
                    dto.clientePadraoId(), moeda,
                    blankToNull(dto.caixaTesourariaNome()),
                    formas, ruptura,
                    blankToNull(dto.impressora()),
                    dto.descontoMaxPercentual(),
                    dto.permitirStockNegativo(),
                    blankToNull(dto.observacoes())
            );
        } else {
            Integer count = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM postos_pdv WHERE UPPER(codigo) = ? AND id <> ?",
                    Integer.class, codigo, dto.id());
            if (count != null && count > 0) {
                throw new IllegalArgumentException("Já existe outro posto PDV com o código " + codigo + ".");
            }
            jdbc.update("""
                    UPDATE postos_pdv
                    SET updated_at = ?, active = ?, codigo = ?, nome = ?, localizacao = ?,
                        empresa_id = ?, tipo_documento = ?, armazem_id = ?, serie_id = ?,
                        cliente_padrao_id = ?, moeda = ?, caixa_tesouraria_nome = ?,
                        formas_pagamento = ?, ruptura_stock_modo = ?,
                        impressora = ?, desconto_max_percentual = ?,
                        permitir_stock_negativo = ?, observacoes = ?
                    WHERE id = ?
                    """,
                    now, dto.active(), codigo, nome,
                    blankToNull(dto.localizacao()),
                    dto.empresaId(), tipoDoc,
                    dto.armazemId(), dto.serieId(),
                    dto.clientePadraoId(), moeda,
                    blankToNull(dto.caixaTesourariaNome()),
                    formas, ruptura,
                    blankToNull(dto.impressora()),
                    dto.descontoMaxPercentual(),
                    dto.permitirStockNegativo(),
                    blankToNull(dto.observacoes()),
                    dto.id()
            );
        }
    }

    public void setActive(Long id, boolean active) {
        ensureSchema();
        jdbc.update("UPDATE postos_pdv SET active = ?, updated_at = ? WHERE id = ?",
                active, Timestamp.valueOf(LocalDateTime.now()), id);
    }

    public List<DiagnosticoItem> executarDiagnosticoPos() {
        ensureSchema();
        List<DiagnosticoItem> items = new ArrayList<>();

        List<LookupItem> empresas = listEmpresas();
        items.add(new DiagnosticoItem("1. Empresa",
                "Empresa activa configurada",
                !empresas.isEmpty(),
                empresas.isEmpty() ? "Nenhuma empresa encontrada. Configure em Gestão → Empresa." : empresas.size() + " empresa(s) encontrada(s)."));

        List<LookupItem> series = listSeries();
        items.add(new DiagnosticoItem("2. Documento & Série",
                "Série documental para vendas POS",
                !series.isEmpty(),
                series.isEmpty() ? "Nenhuma série encontrada. Configure em Fiscal → Séries." : series.size() + " série(s) disponível(is)."));

        List<LookupItem> clientes = listClientes();
        boolean temConsumidor = clientes.stream()
                .anyMatch(c -> c.label() != null && c.label().toLowerCase(Locale.ROOT).contains("consumidor"));
        items.add(new DiagnosticoItem("3. Cliente Padrão",
                "Cliente Final / Consumidor Final",
                temConsumidor,
                temConsumidor ? "Cliente Consumidor Final disponível." : "Não encontrado — pode criar em 1 clique no Assistente POS."));

        List<LookupItem> armazens = listArmazens();
        items.add(new DiagnosticoItem("4. Logística",
                "Armazém de saída de stock",
                !armazens.isEmpty(),
                armazens.isEmpty() ? "Nenhum armazém encontrado na tabela armazens." : armazens.size() + " armazém(ns) disponível(is)."));

        List<PostoPdvDto> postos = findAll();
        long ativos = postos.stream().filter(PostoPdvDto::active).count();
        items.add(new DiagnosticoItem("5. Posto de Venda",
                "Terminal PDV activo (postos_pdv)",
                ativos > 0,
                ativos > 0 ? ativos + " posto(s) PDV activo(s)." : "Nenhum posto PDV activo. Utilize o Assistente POS para criar."));

        return items;
    }

    public LookupItem garantirClienteConsumidorFinal() {
        List<LookupItem> existing = listClientes();
        for (LookupItem item : existing) {
            if (item.label() != null && item.label().toLowerCase(Locale.ROOT).contains("consumidor final")) {
                return item;
            }
        }
        try {
            Timestamp now = Timestamp.valueOf(LocalDateTime.now());
            jdbc.update("""
                    INSERT INTO clientes (created_at, updated_at, active, nome, nif, tipo, endereco)
                    VALUES (?, ?, ?, 'Consumidor Final', '999999999', 'PARTICULAR', 'Luanda, Angola')
                    """, now, now, true);
        } catch (Exception ex) {
            log.warn("Falha ao criar Consumidor Final via JDBC (tabela clientes pode não existir neste schema): {}", ex.getMessage());
            return null;
        }
        return listClientes().stream()
                .filter(c -> c.label() != null && c.label().toLowerCase(Locale.ROOT).contains("consumidor final"))
                .findFirst()
                .orElse(null);
    }

    public List<LookupItem> listEmpresas() {
        List<LookupItem> items = new ArrayList<>();
        try {
            items.addAll(jdbc.query(
                    "SELECT id, nome FROM adm_empresa ORDER BY nome",
                    (rs, i) -> new LookupItem(rs.getLong("id"), rs.getString("nome"))
            ));
        } catch (Exception ignored) {
            // Tabela não encontrada
        }
        return items;
    }

    public List<LookupItem> listClientes() {
        List<LookupItem> items = new ArrayList<>();
        try {
            items.addAll(jdbc.query(
                    "SELECT id, nome FROM clientes ORDER BY nome",
                    (rs, i) -> new LookupItem(rs.getLong("id"), rs.getString("nome"))
            ));
        } catch (Exception ignored) {
            // Tabela clientes pode ainda não existir
        }
        return items;
    }

    public List<LookupItem> listArmazens() {
        List<LookupItem> items = new ArrayList<>();
        try {
            items.addAll(jdbc.query(
                    "SELECT id, nome FROM armazens ORDER BY nome",
                    (rs, i) -> new LookupItem(rs.getLong("id"), rs.getString("nome"))
            ));
        } catch (Exception ignored) {
            // Tabela armazens pode ainda não existir
        }
        return items;
    }

    public List<LookupItem> listSeries() {
        List<LookupItem> items = new ArrayList<>();
        try {
            items.addAll(jdbc.query(
                    "SELECT id, CONCAT(tipo_documento, ' ', designacao, ' (', ano, ')') AS label FROM series ORDER BY ano DESC, designacao ASC",
                    (rs, i) -> new LookupItem(rs.getLong("id"), rs.getString("label"))
            ));
            return items;
        } catch (Exception ignored) {
        }
        try {
            items.addAll(jdbc.query(
                    "SELECT id, (tipo_documento || ' ' || designacao || ' (' || ano || ')') AS label FROM series ORDER BY ano DESC, designacao ASC",
                    (rs, i) -> new LookupItem(rs.getLong("id"), rs.getString("label"))
            ));
            return items;
        } catch (Exception ignored) {
        }
        try {
            items.addAll(jdbc.query(
                    "SELECT id, (tipo_documento || ' ' || codigo_serie) AS label FROM adm_serie_documento ORDER BY id DESC",
                    (rs, i) -> new LookupItem(rs.getLong("id"), rs.getString("label"))
            ));
        } catch (Exception ignored) {
        }
        return items;
    }

    private void ensureSchema() {
        if (schemaChecked) return;
        synchronized (this) {
            if (schemaChecked) return;
            String dialect = detectDialect();
            String createSql = switch (dialect) {
                case "mysql" -> """
                        CREATE TABLE IF NOT EXISTS postos_pdv (
                            id BIGINT AUTO_INCREMENT PRIMARY KEY,
                            created_at DATETIME(6) NOT NULL,
                            updated_at DATETIME(6),
                            active TINYINT(1) NOT NULL DEFAULT 1,
                            codigo VARCHAR(50) NOT NULL,
                            nome VARCHAR(150) NOT NULL,
                            localizacao VARCHAR(255),
                            empresa_id BIGINT,
                            tipo_documento VARCHAR(20) DEFAULT 'FR',
                            armazem_id BIGINT,
                            serie_id BIGINT,
                            cliente_padrao_id BIGINT,
                            moeda VARCHAR(10) DEFAULT 'AOA',
                            caixa_tesouraria_nome VARCHAR(150),
                            formas_pagamento VARCHAR(255) DEFAULT 'DINHEIRO,CARTAO_POS,TRANSFERENCIA_BANCARIA',
                            ruptura_stock_modo VARCHAR(20) DEFAULT 'BLOQUEAR',
                            impressora VARCHAR(255),
                            desconto_max_percentual DECIMAL(5, 2),
                            permitir_stock_negativo TINYINT(1) NOT NULL DEFAULT 0,
                            observacoes TEXT,
                            CONSTRAINT uq_postos_pdv_codigo UNIQUE (codigo)
                        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
                        """;
                case "postgresql" -> """
                        CREATE TABLE IF NOT EXISTS postos_pdv (
                            id BIGSERIAL PRIMARY KEY,
                            created_at TIMESTAMP NOT NULL,
                            updated_at TIMESTAMP,
                            active BOOLEAN NOT NULL DEFAULT TRUE,
                            codigo VARCHAR(50) NOT NULL,
                            nome VARCHAR(150) NOT NULL,
                            localizacao VARCHAR(255),
                            empresa_id BIGINT,
                            tipo_documento VARCHAR(20) DEFAULT 'FR',
                            armazem_id BIGINT,
                            serie_id BIGINT,
                            cliente_padrao_id BIGINT,
                            moeda VARCHAR(10) DEFAULT 'AOA',
                            caixa_tesouraria_nome VARCHAR(150),
                            formas_pagamento VARCHAR(255) DEFAULT 'DINHEIRO,CARTAO_POS,TRANSFERENCIA_BANCARIA',
                            ruptura_stock_modo VARCHAR(20) DEFAULT 'BLOQUEAR',
                            impressora VARCHAR(255),
                            desconto_max_percentual NUMERIC(5, 2),
                            permitir_stock_negativo BOOLEAN NOT NULL DEFAULT FALSE,
                            observacoes TEXT,
                            CONSTRAINT uq_postos_pdv_codigo UNIQUE (codigo)
                        )
                        """;
                default -> """
                        CREATE TABLE IF NOT EXISTS postos_pdv (
                            id INTEGER PRIMARY KEY AUTOINCREMENT,
                            created_at TIMESTAMP NOT NULL,
                            updated_at TIMESTAMP,
                            active BOOLEAN NOT NULL DEFAULT 1,
                            codigo VARCHAR(50) NOT NULL,
                            nome VARCHAR(150) NOT NULL,
                            localizacao VARCHAR(255),
                            empresa_id INTEGER,
                            tipo_documento VARCHAR(20) DEFAULT 'FR',
                            armazem_id INTEGER,
                            serie_id INTEGER,
                            cliente_padrao_id INTEGER,
                            moeda VARCHAR(10) DEFAULT 'AOA',
                            caixa_tesouraria_nome VARCHAR(150),
                            formas_pagamento VARCHAR(255) DEFAULT 'DINHEIRO,CARTAO_POS,TRANSFERENCIA_BANCARIA',
                            ruptura_stock_modo VARCHAR(20) DEFAULT 'BLOQUEAR',
                            impressora VARCHAR(255),
                            desconto_max_percentual DECIMAL(5, 2),
                            permitir_stock_negativo BOOLEAN NOT NULL DEFAULT 0,
                            observacoes TEXT,
                            CONSTRAINT uq_postos_pdv_codigo UNIQUE (codigo)
                        )
                        """;
            };
            try {
                jdbc.execute(createSql);
                // Colunas Primavera V10 (idempotentes para tabelas criadas anteriormente)
                addColumnSafe("ALTER TABLE postos_pdv ADD COLUMN empresa_id " + (dialect.equals("sqlite") ? "INTEGER" : "BIGINT"));
                addColumnSafe("ALTER TABLE postos_pdv ADD COLUMN tipo_documento VARCHAR(20) DEFAULT 'FR'");
                addColumnSafe("ALTER TABLE postos_pdv ADD COLUMN cliente_padrao_id " + (dialect.equals("sqlite") ? "INTEGER" : "BIGINT"));
                addColumnSafe("ALTER TABLE postos_pdv ADD COLUMN moeda VARCHAR(10) DEFAULT 'AOA'");
                addColumnSafe("ALTER TABLE postos_pdv ADD COLUMN caixa_tesouraria_nome VARCHAR(150)");
                addColumnSafe("ALTER TABLE postos_pdv ADD COLUMN formas_pagamento VARCHAR(255) DEFAULT 'DINHEIRO,CARTAO_POS,TRANSFERENCIA_BANCARIA'");
                addColumnSafe("ALTER TABLE postos_pdv ADD COLUMN ruptura_stock_modo VARCHAR(20) DEFAULT 'BLOQUEAR'");
                schemaChecked = true;
            } catch (Exception ex) {
                log.warn("Não foi possível verificar schema postos_pdv: {}", ex.getMessage());
            }
        }
    }

    private void addColumnSafe(String sql) {
        try {
            jdbc.execute(sql);
        } catch (Exception ignored) {
            // Coluna já existe
        }
    }

    private String detectDialect() {
        try (Connection c = dataSource.getConnection()) {
            String product = c.getMetaData().getDatabaseProductName().toLowerCase(Locale.ROOT);
            if (product.contains("mysql") || product.contains("maria")) return "mysql";
            if (product.contains("postgres")) return "postgresql";
        } catch (Exception ignored) {
        }
        return "sqlite";
    }

    private String resolveLabel(List<LookupItem> list, Long id) {
        if (id == null) return "—";
        return list.stream()
                .filter(i -> id.equals(i.id()))
                .map(LookupItem::label)
                .findFirst()
                .orElse("ID " + id);
    }

    private Long toLong(Object val) {
        if (val instanceof Number n) return n.longValue();
        return null;
    }

    private boolean toBool(Object val) {
        if (val == null) return false;
        if (val instanceof Boolean b) return b;
        if (val instanceof Number n) return n.intValue() != 0;
        return "true".equalsIgnoreCase(val.toString()) || "1".equals(val.toString());
    }

    private String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
