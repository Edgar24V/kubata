package ao.allon.kubata.pdvservice.perifericos.tpa;

import ao.allon.kubata.pdvservice.perifericos.PdvPerifericosConfig;
import ao.allon.kubata.pdvservice.service.PdvTpaService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class TpaDriverManualTest {

    @Test
    void devolveTransacaoNaoAprovadaEPedeReferenciaManual() {
        TpaDriverManual driver = new TpaDriverManual();

        assertEquals(PdvPerifericosConfig.TPA_MANUAL, driver.getModo());
        assertTrue(driver.requerReferenciaManual());

        PdvTpaService.Transacao t = driver.autorizar(new BigDecimal("100.00"), "MULTICAIXA");
        assertFalse(t.aprovada());
        assertNull(t.autorizacao());
        assertFalse(t.mensagem().isBlank());
    }
}
