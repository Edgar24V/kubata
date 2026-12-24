package ao.allon.kubata.core.domain.converter;

import jakarta.persistence.AttributeConverter;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * Converte LocalDateTime para Long (epoch milliseconds) para armazenamento no SQLite.
 * Resolve o erro "Error parsing time stamp" causado por dados numéricos onde o driver espera strings.
 *
 * <p>NÃO é auto-aplicado globalmente: é registado apenas no perfil SQLite através de
 * {@link SqliteEpochConvertersContributor} (via
 * {@code hibernate.metadata_builder_contributor}). Em PostgreSQL/H2 usa-se o mapeamento
 * nativo TIMESTAMP, evitando o erro "Data conversion error converting TIMESTAMP to BIGINT".
 */
public class LocalDateTimeToLongConverter implements AttributeConverter<LocalDateTime, Long> {

    @Override
    public Long convertToDatabaseColumn(LocalDateTime ldt) {
        return ldt == null ? null : ldt.toInstant(ZoneOffset.UTC).toEpochMilli();
    }

    @Override
    public LocalDateTime convertToEntityAttribute(Long epochMilli) {
        return epochMilli == null ? null : 
               LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMilli), ZoneOffset.UTC);
    }
}
