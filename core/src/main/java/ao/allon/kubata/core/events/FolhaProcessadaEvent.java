package ao.allon.kubata.core.events;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Evento de domínio publicado pelo módulo de RH quando a folha de pagamento é
 * processada.
 *
 * <p>Transporta o resumo do processamento para que os módulos consumidores
 * (Contabilidade/Tesouraria) efetuem os lançamentos automáticos, dentro da
 * mesma transação. Substitui a chamada direta que o serviço de RH fazia ao
 * serviço de contabilidade.</p>
 *
 * @param mes            mês do processamento
 * @param ano            ano do processamento
 * @param totalSalarios  valor total dos salários processados
 * @param data           data do processamento
 */
public record FolhaProcessadaEvent(
        int mes,
        int ano,
        BigDecimal totalSalarios,
        LocalDate data
) {
}
