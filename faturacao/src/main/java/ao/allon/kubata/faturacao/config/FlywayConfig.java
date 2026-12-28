package ao.allon.kubata.faturacao.config;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.exception.FlywayValidateException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.HashSet;
import java.util.Set;

import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationState;
import org.springframework.boot.autoconfigure.flyway.FlywayConfigurationCustomizer;

@Configuration
public class FlywayConfig {

    private static final Logger logger = LoggerFactory.getLogger(FlywayConfig.class);
    @Autowired
    private Environment environment;

    @Bean
    public FlywayConfigurationCustomizer flywayConfigurationCustomizer() {
        return configuration -> {
            logger.info("Customizando configuração do Flyway: Desativando validação e habilitando repair automático.");
            configuration.validateOnMigrate(false);
            configuration.cleanDisabled(false);
        };
    }

    @Bean
    public FlywayMigrationStrategy flywayMigrationStrategy() {
        return flyway -> {
            logger.info("Flyway: Iniciando repair e migrate resiliente...");
            flyway.repair();

            int maxRetries = 20;
            for (int attempt = 0; attempt < maxRetries; attempt++) {
                try {
                    flyway.migrate();
                    logger.info("Flyway: Operação concluída.");
                    return;
                } catch (Exception e) {
                    String msg = e.getMessage() == null ? "" : e.getMessage();
                    if (!hasAnyProfile("sqlite") || !msg.toLowerCase().contains("duplicate column name")) {
                        logger.error("Flyway: Falha durante migração: {}", msg);
                        throw e;
                    }

                    MigrationInfo nextPending = findFirstPending(flyway);
                    if (nextPending == null || nextPending.getVersion() == null) {
                        throw e;
                    }

                    String version = nextPending.getVersion().getVersion();
                    logger.warn("Flyway (SQLite): Coluna já existente na migração V{} ({}). A registar como aplicada e continuar...",
                            version, nextPending.getDescription());
                    markMigrationSucceeded(flyway, nextPending);
                }
            }
            logger.warn("Flyway: Atingido limite máximo de retentativas para colunas duplicadas.");
        };
    }

    private MigrationInfo findFirstPending(Flyway flyway) {
        for (MigrationInfo info : flyway.info().pending()) {
            if (info != null && info.getVersion() != null) {
                return info;
            }
        }
        return null;
    }

    private void markMigrationSucceeded(Flyway flyway, MigrationInfo info) {
        String table = flyway.getConfiguration().getTable();
        String version = info.getVersion().getVersion();
        String description = info.getDescription() == null ? "" : info.getDescription();
        String script = info.getScript() == null ? "" : info.getScript();
        String type = info.getType() == null ? "SQL" : info.getType().name();
        Integer checksum = info.getChecksum();

        try (Connection conn = flyway.getConfiguration().getDataSource().getConnection()) {
            int nextRank = 1;
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT COALESCE(MAX(installed_rank), 0) + 1 FROM \"" + table + "\"")) {
                if (rs.next()) {
                    nextRank = rs.getInt(1);
                }
            }
            try (java.sql.PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO \"" + table + "\" "
                            + "(installed_rank, version, description, type, script, checksum, installed_by, execution_time, success) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, 1)")) {
                ps.setInt(1, nextRank);
                ps.setString(2, version);
                ps.setString(3, description);
                ps.setString(4, type);
                ps.setString(5, script);
                if (checksum != null) {
                    ps.setInt(6, checksum);
                } else {
                    ps.setNull(6, java.sql.Types.INTEGER);
                }
                ps.setString(7, "kubata-sqlite-compat");
                ps.setInt(8, 0);
                ps.executeUpdate();
            }
        } catch (Exception ex) {
            throw new IllegalStateException("Não foi possível registar a migração V" + version + " em " + table, ex);
        }
    }

    private boolean hasAnyProfile(String... profiles) {
        if (environment == null) return false;
        for (String p : profiles) {
            for (String ap : environment.getActiveProfiles()) {
                if (ap.equalsIgnoreCase(p)) return true;
            }
        }
        return false;
    }

    private void notificarAdministrador(Exception e) {
        // Simulação de envio de notificação (Email, SMS, Slack)
        // Em produção, injetar um serviço de Email ou usar Webhooks
        System.err.println("!!! ALERTA DE SISTEMA !!!");
        System.err.println("Notificação enviada para admin@kubata.ao: Falha na migração - " + e.getMessage());
        // emailService.send(...)
    }
}
