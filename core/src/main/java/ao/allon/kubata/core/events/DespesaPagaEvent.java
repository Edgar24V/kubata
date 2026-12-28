package ao.allon.kubata.core.events;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Evento de domínio publicado quando é registado um pagamento de despesa.
 *
 * <p>Permite que o módulo de Tesouraria/Financeiro movimente a conta bancária
 * e o módulo de Contabilidade gere o lançamento (débito de fornecedores/custos
 * e crédito de caixa/banco), sem acoplamento direto ao serviço de despesas.</p>
 *
 * @param despesaId       identificador da despesa
 * @param descricao       descrição da despesa
 * @param referencia      referência do documento/pagamento (pode ser nulo)
 * @param valor           valor pago
 * @param fornecedorId    identificador do fornecedor (pode ser nulo)
 * @param contaBancariaId identificador da conta bancária a debitar (pode ser nulo)
 * @param categoriaNome   designação da categoria, usada no movimento bancário (pode ser nulo)
 * @param data            data do pagamento
 */
public record DespesaPagaEvent(
        Long despesaId,
        String descricao,
        String referencia,
        BigDecimal valor,
        Long fornecedorId,
        Long contaBancariaId,
        String categoriaNome,
        LocalDate data
) {
}
