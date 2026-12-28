package ao.allon.kubata.pdvservice.perifericos.tpa;

import ao.allon.kubata.pdvservice.service.PdvTpaService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class TpaProtocoloTest {

    @Test
    void deveMontarPedidoComValorFormatadoEBandeira() {
        String pedido = TpaProtocolo.montarPedido(new BigDecimal("1250.5"), "MULTICAIXA");
        assertEquals("VENDA;1250.50;MULTICAIXA\n", pedido);
    }

    @Test
    void deveUsarBandeiraPorDefeitoQuandoAusente() {
        String pedido = TpaProtocolo.montarPedido(new BigDecimal("100"), null);
        assertEquals("VENDA;100.00;MULTICAIXA\n", pedido);
    }

    @Test
    void deveInterpretarRespostaAprovada() {
        PdvTpaService.Transacao t = TpaProtocolo.interpretarResposta(
                "APROVADO;A123456;000123;MULTICAIXA", new BigDecimal("100.00"), "MULTICAIXA");

        assertTrue(t.aprovada());
        assertEquals("A123456", t.autorizacao());
        assertEquals("000123", t.nsu());
        assertEquals("MULTICAIXA", t.bandeira());
    }

    @Test
    void deveInterpretarRespostaRecusada() {
        PdvTpaService.Transacao t = TpaProtocolo.interpretarResposta(
                "RECUSADO;Saldo insuficiente", new BigDecimal("100.00"), "MULTICAIXA");

        assertFalse(t.aprovada());
        assertNull(t.autorizacao());
        assertTrue(t.mensagem().contains("Saldo insuficiente"));
    }

    @Test
    void respostaVaziaEhRecusada() {
        assertFalse(TpaProtocolo.interpretarResposta("   ", new BigDecimal("10.00"), "VISA").aprovada());
        assertFalse(TpaProtocolo.interpretarResposta(null, new BigDecimal("10.00"), "VISA").aprovada());
    }
}
