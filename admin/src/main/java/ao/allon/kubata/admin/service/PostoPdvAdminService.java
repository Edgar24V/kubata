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
import java.time.Year;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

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
            String tpaModo,
            String tpaPorta,
            Integer tpaBaud,
            String tpaHost,
            Integer tpaPortaTcp,
            Integer tpaTimeoutMs,
            String balancaModo,
            String balancaPorta,
            Integer balancaBaud,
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
                       impressora,
                       tpa_modo, tpa_porta, tpa_baud, tpa_host, tpa_porta_tcp, tpa_timeout_ms,
                       balanca_modo, balanca_porta, balanca_baud,
                       desconto_max_percentual, permitir_stock_negativo,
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
                    rs.getString("tpa_modo"),
                    rs.getString("tpa_porta"),
                    toInt(rs.getObject("tpa_baud")),
                    rs.getString("tpa_host"),
                    toInt(rs.getObject("tpa_porta_tcp")),
                    toInt(rs.getObject("tpa_timeout_ms")),
                    rs.getString("balanca_modo"),
                    rs.getString("balanca_porta"),
                    toInt(rs.getObject("balanca_baud")),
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
                        impressora,
                        tpa_modo, tpa_porta, tpa_baud, tpa_host, tpa_porta_tcp, tpa_timeout_ms,
                        balanca_modo, balanca_porta, balanca_baud,
                        desconto_max_percentual,
                        permitir_stock_negativo, observacoes
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    now, now, dto.active(), codigo, nome,
                    blankToNull(dto.localizacao()),
                    dto.empresaId(), tipoDoc,
                    dto.armazemId(), dto.serieId(),
                    dto.clientePadraoId(), moeda,
                    blankToNull(dto.caixaTesourariaNome()),
                    formas, ruptura,
                    blankToNull(dto.impressora()),
                    blankToNull(dto.tpaModo()), blankToNull(dto.tpaPorta()), dto.tpaBaud(),
                    blankToNull(dto.tpaHost()), dto.tpaPortaTcp(), dto.tpaTimeoutMs(),
                    blankToNull(dto.balancaModo()), blankToNull(dto.balancaPorta()), dto.balancaBaud(),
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
                        impressora = ?,
                        tpa_modo = ?, tpa_porta = ?, tpa_baud = ?, tpa_host = ?, tpa_porta_tcp = ?, tpa_timeout_ms = ?,
                        balanca_modo = ?, balanca_porta = ?, balanca_baud = ?,
                        desconto_max_percentual = ?,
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
                    blankToNull(dto.tpaModo()), blankToNull(dto.tpaPorta()), dto.tpaBaud(),
                    blankToNull(dto.tpaHost()), dto.tpaPortaTcp(), dto.tpaTimeoutMs(),
                    blankToNull(dto.balancaModo()), blankToNull(dto.balancaPorta()), dto.balancaBaud(),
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
                series.isEmpty() ? "Nenhuma série encontrada. Crie séries em Administrator → Séries Documentais." : series.size() + " série(s) disponível(is)."));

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
                    "SELECT id, nome FROM empresas ORDER BY nome",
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

    /**
     * Lista as séries geridas em Administrator → Séries Documentais
     * ({@code adm_serie_documento}). Cada série é espelhada na tabela {@code series}
     * (usada pelo runtime do PDV) e o item devolvido usa o id dessa linha, de modo
     * a que a selecção no posto PDV corresponda à série efectivamente aplicada na venda.
     */
    public List<LookupItem> listSeries() {
        ensureSchema();
        List<LookupItem> items = new ArrayList<>();
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT id, tipo_documento, serie, descricao, exercicio FROM adm_serie_documento "
                            + "ORDER BY exercicio DESC, tipo_documento ASC, serie ASC");
            for (Map<String, Object> row : rows) {
                Object idVal = row.get("id");
                if (idVal == null) continue;
                Long seriesId = ensureSeriesMirror(((Number) idVal).longValue());
                if (seriesId == null) continue;
                items.add(new LookupItem(seriesId, buildSeriesLabel(row)));
            }
        } catch (Exception ex) {
            log.warn("Não foi possível listar séries de adm_serie_documento: {}", ex.getMessage());
        }
        return items;
    }

    private String buildSeriesLabel(Map<String, Object> row) {
        String tipo = row.get("tipo_documento") == null ? "" : String.valueOf(row.get("tipo_documento")).trim();
        String serie = row.get("serie") == null ? "" : String.valueOf(row.get("serie")).trim();
        String descricao = row.get("descricao") == null ? "" : String.valueOf(row.get("descricao")).trim();
        Object exercicio = row.get("exercicio");
        StringBuilder sb = new StringBuilder();
        if (!tipo.isEmpty()) sb.append(tipo).append(' ');
        sb.append(serie);
        if (!descricao.isEmpty()) sb.append(" — ").append(descricao);
        if (exercicio != null) sb.append(" (").append(exercicio).append(')');
        return sb.toString().trim();
    }

    /**
     * Garante que a série escolhida em Administrator ({@code adm_serie_documento})
     * passe a existir na tabela {@code series}, que é a efectivamente consumida pelo
     * runtime do PDV ({@code postos_pdv.serie_id} → {@code Serie}). Devolve o id da
     * linha em {@code series} a gravar no posto, ou {@code null} se não for possível.
     */
    private Long ensureSeriesMirror(Long admSerieId) {
        if (admSerieId == null) return null;
        try {
            Map<String, Object> row = jdbc.queryForMap(
                    "SELECT tipo_documento, serie, descricao, exercicio, ultimo_numero FROM adm_serie_documento WHERE id = ?",
                    admSerieId);
            String serie = row.get("serie") == null ? null : String.valueOf(row.get("serie"));
            if (serie == null || serie.isBlank()) return null;
            String descricao = row.get("descricao") == null ? null : String.valueOf(row.get("descricao"));
            int ano = row.get("exercicio") == null ? Year.now().getValue() : ((Number) row.get("exercicio")).intValue();
            long ultimoNumero = row.get("ultimo_numero") == null ? 0L : ((Number) row.get("ultimo_numero")).longValue();
            String tipoDoc = mapSeriesTipoDocumento(String.valueOf(row.get("tipo_documento")));
            String designacao = (descricao != null && !descricao.isBlank()) ? descricao.trim() : serie.trim();

            Long existing = jdbc.query(
                    "SELECT id FROM series WHERE tipo_documento = ? AND designacao = ? AND ano = ?",
                    (rs, i) -> rs.getLong("id"), tipoDoc, designacao, ano).stream().findFirst().orElse(null);
            if (existing != null) return existing;

            jdbc.update(
                    """
                    INSERT INTO series (designacao, tipo_documento, ano, ultimo_numero, ativa, padrao, hash_anterior)
                    VALUES (?, ?, ?, ?, 1, 0, '')
                    """,
                    designacao, tipoDoc, ano, ultimoNumero);
            return jdbc.query(
                    "SELECT id FROM series WHERE tipo_documento = ? AND designacao = ? AND ano = ?",
                    (rs, i) -> rs.getLong("id"), tipoDoc, designacao, ano).stream().findFirst().orElse(null);
        } catch (Exception ex) {
            log.warn("Não foi possível espelhar a série {} na tabela series: {}", admSerieId, ex.getMessage());
            return null;
        }
    }

    /**
     * Converte o tipo de documento do Administrator (TipoDocumentoSAFT: FT, FR, VD, ...)
     * para o nome do enum usado pela tabela {@code series} (faturacao.TipoDocumento).
     */
    private String mapSeriesTipoDocumento(String admTipo) {
        if (admTipo == null) return "OUTROS";
        return switch (admTipo.trim().toUpperCase(Locale.ROOT)) {
            case "FT" -> "FATURA";
            case "FR" -> "FATURA_RECIBO";
            case "VD" -> "VENDA_A_DINHEIRO";
            case "NC" -> "NOTA_CREDITO";
            case "ND" -> "NOTA_DEBITO";
            case "GT" -> "GUIA_TRANSPORTE";
            case "GR" -> "GUIA_REMESSA";
            case "RG" -> "RECIBO";
            case "ORC" -> "ORCAMENTO";
            case "DC" -> "DOC_CONFERENCIA";
            default -> "OUTROS";
        };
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
                            tpa_modo VARCHAR(20),
                            tpa_porta VARCHAR(50),
                            tpa_baud INT,
                            tpa_host VARCHAR(100),
                            tpa_porta_tcp INT,
                            tpa_timeout_ms INT,
                            balanca_modo VARCHAR(20),
                            balanca_porta VARCHAR(50),
                            balanca_baud INT,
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
                            tpa_modo VARCHAR(20),
                            tpa_porta VARCHAR(50),
                            tpa_baud INTEGER,
                            tpa_host VARCHAR(100),
                            tpa_porta_tcp INTEGER,
                            tpa_timeout_ms INTEGER,
                            balanca_modo VARCHAR(20),
                            balanca_porta VARCHAR(50),
                            balanca_baud INTEGER,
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
                            tpa_modo VARCHAR(20),
                            tpa_porta VARCHAR(50),
                            tpa_baud INT,
                            tpa_host VARCHAR(100),
                            tpa_porta_tcp INT,
                            tpa_timeout_ms INT,
                            balanca_modo VARCHAR(20),
                            balanca_porta VARCHAR(50),
                            balanca_baud INT,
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
                // Periféricos (TPA / balança)
                addColumnSafe("ALTER TABLE postos_pdv ADD COLUMN tpa_modo VARCHAR(20)");
                addColumnSafe("ALTER TABLE postos_pdv ADD COLUMN tpa_porta VARCHAR(50)");
                addColumnSafe("ALTER TABLE postos_pdv ADD COLUMN tpa_baud INTEGER");
                addColumnSafe("ALTER TABLE postos_pdv ADD COLUMN tpa_host VARCHAR(100)");
                addColumnSafe("ALTER TABLE postos_pdv ADD COLUMN tpa_porta_tcp INTEGER");
                addColumnSafe("ALTER TABLE postos_pdv ADD COLUMN tpa_timeout_ms INTEGER");
                addColumnSafe("ALTER TABLE postos_pdv ADD COLUMN balanca_modo VARCHAR(20)");
                addColumnSafe("ALTER TABLE postos_pdv ADD COLUMN balanca_porta VARCHAR(50)");
                addColumnSafe("ALTER TABLE postos_pdv ADD COLUMN balanca_baud INTEGER");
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

    private Integer toInt(Object val) {
        if (val instanceof Number n) return n.intValue();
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
