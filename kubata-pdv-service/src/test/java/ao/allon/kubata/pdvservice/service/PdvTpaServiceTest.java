package ao.allon.kubata.pdvservice.service;

import ao.allon.kubata.faturacao.service.AuditLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.env.Environment;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PdvTpaServiceTest {

    @Mock private AuditLogService auditLogService;

    private PdvTpaService service;

    @BeforeEach
    void setUp() {
        service = new PdvTpaService(auditLogService);
    }

    @Test
    void deveAprovarPagamentoNoModoSimuladoEAuditar() {
        System.clearProperty("kubata.pdv.tpa.modo");
        PdvTpaService.Transacao t = service.solicitarPagamento(new BigDecimal("1500.00"), "MULTICAIXA");

        assertTrue(t.aprovada());
        assertEquals("MULTICAIXA", t.bandeira());
        assertEquals(0, new BigDecimal("1500.00").compareTo(t.valor()));
        assertNotNull(t.autorizacao());
        assertNotNull(t.nsu());
        verify(auditLogService).log(org.mockito.ArgumentMatchers.eq("PDV_TPA"), contains("1500.00"));
    }

    @Test
    void deveUsarBandeiraPadraoQuandoNaoInformada() {
        PdvTpaService.Transacao t = service.solicitarPagamentoCartao(new BigDecimal("250.00"));
        assertEquals("MULTICAIXA", t.bandeira());
        assertTrue(t.aprovada());
    }

    @Test
    void producaoRejeitaTpaSimuladoOuNaoConfigurado() {
        Environment environment = mock(Environment.class);
        when(environment.getActiveProfiles()).thenReturn(new String[]{"prod"});
        PdvTpaService servicoProducao = new PdvTpaService(auditLogService, environment);

        assertThrows(IllegalStateException.class,
                () -> servicoProducao.solicitarPagamento(new BigDecimal("10.00"), "MULTICAIXA"));
        verify(auditLogService, never()).log(anyString(), anyString());
    }

    @Test
    void deveRejeitarValorNaoPositivo() {
        assertThrows(IllegalArgumentException.class,
                () -> service.solicitarPagamento(BigDecimal.ZERO, null));
        assertThrows(IllegalArgumentException.class,
                () -> service.solicitarPagamento(null, null));
    }
}
