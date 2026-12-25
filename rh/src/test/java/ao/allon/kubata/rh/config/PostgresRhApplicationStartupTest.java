package ao.allon.kubata.rh.config;

import ao.allon.kubata.rh.KubataRhApplication;
import jakarta.persistence.EntityManagerFactory;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Profiles;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Arranque de integração contra uma base PostgreSQL de staging já preparada
 * com o esquema partilhado Core/Faturação e as migrações RH.
 *
 * Definir KUBATA_RH_STAGING_DB_URL, KUBATA_RH_STAGING_DB_USERNAME e
 * KUBATA_RH_STAGING_DB_PASSWORD para ativar este teste.
 */
class PostgresRhApplicationStartupTest {

    @Test
    void startsTheCompleteRhSpringContextWithHibernateSchemaValidation() {
        String url = System.getenv("KUBATA_RH_STAGING_DB_URL");
        String username = System.getenv("KUBATA_RH_STAGING_DB_USERNAME");
        String password = System.getenv("KUBATA_RH_STAGING_DB_PASSWORD");
        String schema = System.getenv().getOrDefault("KUBATA_RH_STAGING_DB_SCHEMA", "public");

        assumeTrue(url != null && !url.isBlank(),
                "RH staging startup test disabled: KUBATA_RH_STAGING_DB_URL is missing");
        assumeTrue(username != null && !username.isBlank(),
                "RH staging startup test disabled: KUBATA_RH_STAGING_DB_USERNAME is missing");
        assumeTrue(password != null && !password.isBlank(),
                "RH staging startup test disabled: KUBATA_RH_STAGING_DB_PASSWORD is missing");

        String[] arguments = {
                "--spring.profiles.active=prod",
                "--spring.main.web-application-type=none",
                "--spring.main.lazy-initialization=false",
                "--spring.datasource.url=" + url,
                "--spring.datasource.username=" + username,
                "--spring.datasource.password=" + password,
                "--spring.jpa.hibernate.ddl-auto=validate",
                "--spring.flyway.enabled=true",
                "--spring.flyway.locations=classpath:db/migration/postgresql",
                "--spring.flyway.table=flyway_schema_history_rh",
                "--spring.flyway.default-schema=" + schema,
                "--spring.flyway.schemas=" + schema,
                "--spring.jpa.properties.hibernate.default_schema=" + schema
        };

        try (ConfigurableApplicationContext context =
                     new SpringApplicationBuilder(KubataRhApplication.class)
                             .headless(true)
                             .run(arguments)) {
            assertTrue(context.getEnvironment().acceptsProfiles(Profiles.of("prod")),
                    "The RH startup validation must use the prod profile");
            assertNotNull(context.getBean(EntityManagerFactory.class),
                    "Hibernate EntityManagerFactory must initialize and validate every mapped entity");
        }
    }
}
