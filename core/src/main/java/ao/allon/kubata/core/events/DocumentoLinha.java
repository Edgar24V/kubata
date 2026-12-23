package ao.allon.kubata.core.events;

import java.math.BigDecimal;

/**
 * Linha de um documento comercial transportada nos eventos de domínio.
 *
 * <p>DTO neutro, sem dependências de nenhum módulo, para que qualquer módulo
 * consumidor (Stock, Tesouraria, Contabilidade, ...) possa reagir ao evento
 * sem conhecer as entidades internas do módulo emissor.</p>
 */
public record DocumentoLinha(
        Long produtoId,
        String descricao,
        int quantidade,
        BigDecimal precoUnitario,
        BigDecimal taxaIva
) {
}
