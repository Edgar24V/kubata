package ao.allon.kubata.core.events;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Evento de domínio publicado quando é emitida uma Nota de Crédito.
 *
 * <p>Reutilizado pelos listeners cujo efeito é inverso ao de uma venda
 * (por exemplo, reposição de stock).</p>
 *
 * @param notaCreditoId   identificador da nota de crédito emitida
 * @param numero          número sequencial do documento
 * @param faturaOriginalId identificador do documento retificado (pode ser nulo)
 * @param clienteId       identificador do cliente (pode ser nulo)
 * @param total           valor total do documento
 * @param totalImposto    valor total de imposto do documento
 * @param dataEmissao     data de emissão
 * @param linhas          linhas do documento
 */
public record NotaCreditoEmitidaEvent(
        Long notaCreditoId,
        String numero,
        Long faturaOriginalId,
        Long clienteId,
        BigDecimal total,
        BigDecimal totalImposto,
        LocalDate dataEmissao,
        List<DocumentoLinha> linhas
) {
}
