package ao.allon.kubata.core.events;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Evento de domínio publicado quando é registado um recebimento de cliente.
 *
 * <p>Permite que o módulo de Tesouraria atualize a conta corrente e o módulo
 * de Contabilidade gere os lançamentos de caixa/banco sem acoplamento direto.</p>
 *
 * @param reciboId       identificador do recibo
 * @param numero         número do recibo
 * @param clienteId      identificador do cliente (pode ser nulo)
 * @param valor          valor recebido
 * @param formaPagamento forma de pagamento (ex.: DINHEIRO, TRANSFERENCIA)
 * @param data           data do recebimento
 */
public record RecebimentoRegistadoEvent(
        Long reciboId,
        String numero,
        Long clienteId,
        BigDecimal valor,
        String formaPagamento,
        LocalDate data
) {
}
