package ao.allon.kubata.pdvservice.perifericos.tpa;

import ao.allon.kubata.pdvservice.service.PdvTpaService;

import java.math.BigDecimal;

/**
 * Contrato de um driver de terminal de pagamento (TPA / PIN pad).
 *
 * <p>Cada implementação comunicação com um tipo de terminal. O driver é
 * selecionado em tempo de execução pela {@link TpaDriverFactory} conforme o
 * modo configurado no posto ({@code SIMULADO}, {@code SERIAL}, {@code TCP} ou
 * {@code MANUAL}).</p>
 */
public interface TpaDriver {

    /** Identificador do modo (ex.: {@code SIMULADO}). */
    String getModo();

    /**
     * Solicita a autorização de um pagamento.
     *
     * @param valor    valor já arredondado a 2 casas decimais
     * @param bandeira bandeira/operador efectivo (nunca {@code null})
     */
    PdvTpaService.Transacao autorizar(BigDecimal valor, String bandeira);

    /** {@code true} se o driver espera que o operador introduza a referência manualmente. */
    default boolean requerReferenciaManual() {
        return false;
    }

    /** Liberta recursos do periférico (por defeito nada — a porta é aberta por transação). */
    default void fechar() {
    }
}
