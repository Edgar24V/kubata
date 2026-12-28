package ao.allon.kubata.rh.config;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PostgresMigrationCompatibilityTest {

    private static final List<String> MIGRATIONS = List.of(
            "V1__Ensure_Core_Tables.sql",
            "V2__Create_RH_Tables.sql",
            "V3__Add_Accounting_Integration.sql",
            "V4__Align_RH_BaseEntity_Fields.sql"
    );

    @Test
    void productionMigrationsExistAndDoNotUseSqliteOnlySyntax() throws IOException {
        for (String migration : MIGRATIONS) {
            String sql = readResource("/db/migration/postgresql/" + migration);
            String normalized = sql.toUpperCase(Locale.ROOT);

            assertFalse(normalized.contains("AUTOINCREMENT"), migration + " must not use AUTOINCREMENT");
            assertFalse(normalized.contains("INSERT OR IGNORE"), migration + " must not use INSERT OR IGNORE");
            assertFalse(normalized.matches("(?s).*\\bDATETIME\\b.*"), migration + " must not use DATETIME");
        }
    }

    @Test
    void approvalColumnTypesMatchTheRhEntityMappings() throws IOException {
        String sql = readResource("/db/migration/postgresql/V2__Create_RH_Tables.sql");
        assertTrue(tableDefinition(sql, "rh_registo_ponto").contains("data_aprovacao TIMESTAMP"));
        assertTrue(tableDefinition(sql, "rh_faltas").contains("data_aprovacao DATE"));
        assertTrue(tableDefinition(sql, "rh_horas_extra").contains("data_aprovacao DATE"));
        assertTrue(tableDefinition(sql, "rh_pedidos_ferias").contains("data_aprovacao DATE"));
        assertTrue(tableDefinition(sql, "rh_licencas").contains("data_aprovacao DATE"));
    }

    @Test
    void baseEntityActiveColumnsAreNonNull() throws IOException {
        String accounting = readResource("/db/migration/postgresql/V3__Add_Accounting_Integration.sql");
        String remaining = readResource("/db/migration/postgresql/V4__Align_RH_BaseEntity_Fields.sql");

        assertTrue(accounting.contains("rh_colaboradores ADD COLUMN active BOOLEAN NOT NULL DEFAULT TRUE"));
        assertTrue(accounting.contains("rh_contratos ADD COLUMN active BOOLEAN NOT NULL DEFAULT TRUE"));
        assertFalse(accounting.contains("ADD COLUMN active BOOLEAN DEFAULT TRUE"));

        assertTrue(remaining.contains("ADD COLUMN active BOOLEAN NOT NULL DEFAULT TRUE"));
        assertFalse(remaining.contains("ADD COLUMN active BOOLEAN DEFAULT TRUE"));
    }

    @Test
    void uniqueConstraintsMatchTheRhEntityDefinitions() throws IOException {
        String sql = readResource("/db/migration/postgresql/V2__Create_RH_Tables.sql");

        assertTrue(tableDefinition(sql, "rh_colaboradores").contains("CONSTRAINT uk_colaborador_bi UNIQUE (bi)"));
        assertTrue(tableDefinition(sql, "rh_colaboradores").contains("CONSTRAINT uk_colaborador_nif UNIQUE (nif)"));
        assertTrue(tableDefinition(sql, "rh_colaboradores").contains("CONSTRAINT uk_colaborador_mecanografico UNIQUE (numero_mecanografico)"));
        assertTrue(tableDefinition(sql, "rh_registo_ponto").contains("CONSTRAINT uk_registo_ponto_colaborador_data"));
        assertTrue(tableDefinition(sql, "rh_periodo_ferias").contains("CONSTRAINT uk_periodo_ferias_colaborador_ano"));
    }

    @Test
    void rhRequiresAccountingIdsAlignedWithCoreLongMappings() throws IOException {
        String accounting = readResource("/db/migration/postgresql/V3__Add_Accounting_Integration.sql");

        assertTrue(accounting.contains("v_plano_id_type IS DISTINCT FROM 'bigint'"));
        assertTrue(accounting.contains("v_lancamento_id_type IS DISTINCT FROM 'bigint'"));
        assertTrue(accounting.contains("migração PostgreSQL V66 do módulo Faturação"));
    }

    @Test
    void productionProfileRequiresExplicitDatabaseCredentials() throws IOException {
        String properties = readResource("/application-prod.properties");

        assertTrue(properties.contains("spring.datasource.url=${DB_URL}"));
        assertTrue(properties.contains("spring.datasource.username=${DB_USERNAME}"));
        assertTrue(properties.contains("spring.datasource.password=${DB_PASSWORD}"));
        assertTrue(properties.contains("spring.flyway.locations=classpath:db/migration/postgresql"));
        assertTrue(properties.contains("spring.flyway.table=flyway_schema_history_rh"));

        assertFalse(properties.contains("senha_producao"));
        assertFalse(properties.contains("jdbc:postgresql://localhost"));
        assertFalse(properties.contains("${DB_PASSWORD:"));
    }

    @Test
    void productionMigrationsRequireTheSharedCoreAndAccountingSchema() throws IOException {
        String core = readResource("/db/migration/postgresql/V1__Ensure_Core_Tables.sql");
        String accounting = readResource("/db/migration/postgresql/V3__Add_Accounting_Integration.sql");

        assertTrue(core.contains("to_regclass('users')"));
        assertTrue(accounting.contains("to_regclass('plano_contas')"));
        assertTrue(accounting.contains("to_regclass('lancamentos_contabeis')"));
        assertTrue(core.contains("DO $rh$"));
        assertTrue(core.contains("END;"));
        assertTrue(core.contains("$rh$;"));
        assertTrue(accounting.contains("DO $rh$"));
        assertTrue(accounting.contains("END;"));
        assertTrue(accounting.contains("$rh$;"));
        assertFalse(core.toUpperCase(Locale.ROOT).contains("INSERT INTO USERS"));
    }


    private String tableDefinition(String sql, String tableName) {
        String marker = "CREATE TABLE IF NOT EXISTS " + tableName + " (";
        int start = sql.indexOf(marker);
        assertTrue(start >= 0, "Missing table definition: " + tableName);
        int end = sql.indexOf(");", start);
        assertTrue(end >= 0, "Unterminated table definition: " + tableName);
        return sql.substring(start, end);
    }

    private String readResource(String name) throws IOException {
        try (InputStream input = getClass().getResourceAsStream(name)) {
            assertNotNull(input, "Missing classpath resource: " + name);
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
