package ao.allon.kubata.core.events;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Evento de domínio publicado pelo módulo de Compras quando é registada uma
 * fatura de fornecedor.
 *
 * <p>Desencadeia automaticamente o aumento de stock, a atualização do custo
 * médio e a criação do registo de dívida na conta corrente do fornecedor,
 * sempre dentro da mesma transação.</p>
 *
 * @param compraId      identificador do documento de compra
 * @param numero        número do documento do fornecedor
 * @param fornecedorId  identificador do fornecedor (pode ser nulo)
 * @param total         valor total do documento
 * @param totalImposto  valor total de imposto do documento
 * @param dataEmissao   data do documento
 * @param linhas        linhas do documento
 */
public record CompraRegistadaEvent(
        Long compraId,
        String numero,
        Long fornecedorId,
        BigDecimal total,
        BigDecimal totalImposto,
        LocalDate dataEmissao,
        List<DocumentoLinha> linhas
) {
}
