package ao.allon.kubata.faturacao;

import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class FaturaSchemaValidationTest {

    @BeforeAll
    static void setupJavaFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // Toolkit já inicializado.
        }
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldHaveCorrectColumnsInFaturasTable() {
        List<Map<String, Object>> columns = jdbcTemplate.queryForList("PRAGMA table_info(faturas)");

        assertThat(columns).extracting("name")
                .contains("numero_sequencial", "tipo_documento", "system_entry_date");
    }
}
