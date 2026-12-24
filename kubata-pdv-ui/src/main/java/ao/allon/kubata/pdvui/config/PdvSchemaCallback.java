package ao.allon.kubata.pdvui.config;

import org.flywaydb.core.api.callback.Callback;
import org.flywaydb.core.api.callback.Context;
import org.flywaydb.core.api.callback.Event;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Executa os scripts DDL do PDV após as migrações Flyway base (afterMigrate),
 * na mesma ligação — garante que as tabelas existem antes do Hibernate validar
 * o schema, sem criar uma segunda cadeia de histórico Flyway.
 *
 * <p>Os scripts vivem em {@code db/migration/pdv/<dialecto>/} e são idempotentes
 * (CREATE TABLE/INDEX IF NOT EXISTS).</p>
 */
public class PdvSchemaCallback implements Callback {

    private static final Logger log = LoggerFactory.getLogger(PdvSchemaCallback.class);
    private static final String[] SCRIPTS = {
            "V1__Create_Postos_Pdv.sql",
            "V2__Create_Pagamentos_Documento.sql",
            "V3__Create_Contabilidade_Tables.sql",
            "V4__Extend_Postos_Pdv_Primavera.sql",
            "V5__Add_Perifericos_To_Postos_Pdv.sql"
    };

    @Override
    public boolean supports(Event event, Context context) {
        return event == Event.AFTER_MIGRATE;
    }

    @Override
    public boolean canHandleInTransaction(Event event, Context context) {
        return false;
    }

    @Override
    public void handle(Event event, Context context) {
        try {
            aplicarScripts(context.getConnection());
        } catch (Exception e) {
            throw new IllegalStateException("Falha ao aplicar o schema PDV", e);
        }
    }

    @Override
    public String getCallbackName() {
        return "pdv-schema";
    }

    private void aplicarScripts(Connection connection) throws Exception {
        String dialect = detetarDialect(connection);
        String dir = "db/migration/pdv/" + dialect + "/";
        log.info("A aplicar schema PDV (dialecto: {})", dialect);

        try (Statement stmt = connection.createStatement()) {
            for (String script : SCRIPTS) {
                String sql = lerRecurso(dir + script);
                if (sql == null) {
                    log.warn("Script PDV não encontrado: {}", dir + script);
                    continue;
                }
                for (String comando : dividirComandos(sql)) {
                    if (!comando.isBlank()) {
                        try {
                            stmt.execute(comando);
                        } catch (Exception ex) {
                            String msg = ex.getMessage() == null ? "" : ex.getMessage().toLowerCase();
                            if (msg.contains("duplicate column") || msg.contains("already exists")) {
                                log.debug("Coluna/objecto já existe, a ignorar: {}", msg);
                            } else {
                                throw ex;
                            }
                        }
                    }
                }
            }
        }
        log.info("Schema PDV aplicado com sucesso.");
    }

    private String detetarDialect(Connection connection) throws Exception {
        String product = connection.getMetaData().getDatabaseProductName();
        if (product == null) return "sqlite";
        String p = product.toLowerCase();
        if (p.contains("mysql") || p.contains("mariadb")) return "mysql";
        if (p.contains("postgres")) return "postgresql";
        return "sqlite";
    }

    private String lerRecurso(String path) throws Exception {
        ClassPathResource resource = new ClassPathResource(path);
        if (!resource.exists()) return null;
        StringBuilder sb = new StringBuilder();
        try (InputStream in = resource.getInputStream();
             BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.startsWith("--")) continue; // remover comentários de linha
                sb.append(line).append('\n');
            }
        }
        return sb.toString();
    }

    private List<String> dividirComandos(String sql) {
        List<String> comandos = new ArrayList<>();
        // os scripts PDV não contêm procedures nem triggers — split simples por ';'
        for (String parte : sql.split(";")) {
            String limpo = parte.trim();
            if (!limpo.isEmpty()) comandos.add(limpo);
        }
        return comandos;
    }
}
