package ao.allon.kubata.core.domain.converter;

import org.hibernate.boot.MetadataBuilder;
import org.hibernate.boot.spi.MetadataBuilderContributor;

/**
 * Regista os converters epoch ({@link LocalDateTimeToLongConverter} e
 * {@link LocalDateToLongConverter}) como auto-aplicáveis.
 *
 * <p>O SQLite do Kubata guarda datas como INTEGER (epoch), pelo que estes converters são
 * necessários. No entanto, em PostgreSQL/H2 as mesmas colunas são TIMESTAMP/DATE nativos, e
 * forçar a leitura como BIGINT provoca o erro
 * "Data conversion error converting TIMESTAMP to BIGINT".
 *
 * <p>Por isso, este contributor é registado <b>apenas nos perfis SQLite</b> através da
 * propriedade {@code spring.jpa.properties.hibernate.metadata_builder_contributor}
 * ({@code hibernate.metadata_builder_contributor}). Nos perfis PostgreSQL/H2 não é
 * registado, ficando o Hibernate com o mapeamento nativo de data/hora.
 */
public class SqliteEpochConvertersContributor implements MetadataBuilderContributor {

    @Override
    public void contribute(MetadataBuilder metadataBuilder) {
        metadataBuilder.applyAttributeConverter(LocalDateTimeToLongConverter.class, true);
        metadataBuilder.applyAttributeConverter(LocalDateToLongConverter.class, true);
    }
}
