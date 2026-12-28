package ao.allon.kubata.core.domain.converter;

import jakarta.persistence.AttributeConverter;
import java.time.LocalDate;
import java.time.ZoneOffset;

/**
 * Converte LocalDate para Long (epoch days) para armazenamento no SQLite.
 * Resolve o erro "Error parsing time stamp" ou problemas de conversão de data no SQLite.
 *
 * <p>NÃO é auto-aplicado globalmente: é registado apenas no perfil SQLite através de
 * {@link SqliteEpochConvertersContributor} (via
 * {@code hibernate.metadata_builder_contributor}). Em PostgreSQL/H2 usa-se o mapeamento
 * nativo DATE, evitando o erro "Data conversion error converting DATE to BIGINT".
 */
public class LocalDateToLongConverter implements AttributeConverter<LocalDate, Long> {

    @Override
    public Long convertToDatabaseColumn(LocalDate date) {
        return date == null ? null : date.toEpochDay();
    }

    @Override
    public LocalDate convertToEntityAttribute(Long epochDay) {
        return epochDay == null ? null : LocalDate.ofEpochDay(epochDay);
    }
}
