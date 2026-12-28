package ao.allon.kubata.core.events;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Evento de domínio publicado pelo módulo de Vendas/Faturação quando um
 * documento é emitido com sucesso.
 *
 * <p>É publicado dentro da mesma transação da emissão, pelo que qualquer
 * listener registado (Stock, Tesouraria, Contabilidade, ...) é executado de
 * forma síncrona e atómica: se um listener falhar, toda a emissão é revertida.</p>
 *
 * @param faturaId      identificador da fatura emitida
 * @param numero        número sequencial do documento (ex.: "FT 2026/1")
 * @param tipoDocumento código do tipo de documento (ex.: FATURA, FATURA_RECIBO, GUIA_REMESSA)
 * @param clienteId     identificador do cliente (pode ser nulo)
 * @param total         valor total do documento (com impostos)
 * @param totalImposto  valor total de imposto (IVA) do documento
 * @param dataEmissao   data de emissão do documento
 * @param linhas        linhas do documento
 */
public record FaturaEmitidaEvent(
        Long faturaId,
        String numero,
        String tipoDocumento,
        Long clienteId,
        BigDecimal total,
        BigDecimal totalImposto,
        LocalDate dataEmissao,
        List<DocumentoLinha> linhas
) {
}
