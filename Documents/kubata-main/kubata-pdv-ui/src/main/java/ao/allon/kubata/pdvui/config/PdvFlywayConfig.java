package ao.allon.kubata.pdvui.config;

import org.flywaydb.core.Flyway;
import org.springframework.boot.autoconfigure.flyway.FlywayConfigurationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Regista o callback que aplica o schema PDV após as migrações base.
 */
@Configuration
public class PdvFlywayConfig {

    @Bean
    public FlywayConfigurationCustomizer pdvSchemaCustomizer() {
        return configuration -> configuration.callbacks(new PdvSchemaCallback());
    }
}
