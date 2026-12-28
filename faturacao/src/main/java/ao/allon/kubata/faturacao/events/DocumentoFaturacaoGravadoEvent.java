package ao.allon.kubata.faturacao.events;

/**
 * Evento publicado depois de um documento de faturação ser persistido.
 *
 * O listener visual só actualiza as vistas após o commit da transacção,
 * para nunca apresentar uma linha que ainda possa ser revertida pela BD.
 */
public record DocumentoFaturacaoGravadoEvent(Long faturaId) {
}
