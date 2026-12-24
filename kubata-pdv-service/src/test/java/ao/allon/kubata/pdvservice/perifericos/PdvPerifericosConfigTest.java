package ao.allon.kubata.pdvservice.perifericos;

import ao.allon.kubata.pdvservice.domain.PostoPdv;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PdvPerifericosConfigTest {

    private static final String[] CHAVES = {
            "kubata.pdv.tpa.modo", "kubata.pdv.tpa.porta", "kubata.pdv.tpa.baud",
            "kubata.pdv.tpa.host", "kubata.pdv.tpa.portaTcp", "kubata.pdv.tpa.timeoutMs",
            "kubata.pdv.balanca.modo", "kubata.pdv.balanca.porta", "kubata.pdv.balanca.baud"
    };

    @BeforeEach
    @AfterEach
    void limparPropriedades() {
        for (String c : CHAVES) System.clearProperty(c);
    }

    @Test
    void postoPrevaleceSobrePropriedadesDeSistema() {
        System.setProperty("kubata.pdv.tpa.modo", "SIMULADO");
        System.setProperty("kubata.pdv.balanca.modo", "OFF");

        PostoPdv posto = new PostoPdv();
        posto.setTpaModo("SERIAL");
        posto.setTpaPorta("COM7");
        posto.setTpaBaud(115200);
        posto.setBalancaModo("SERIAL");
        posto.setBalancaPorta("COM8");
        posto.setBalancaBaud(4800);

        PdvPerifericosConfig cfg = PdvPerifericosConfig.from(posto);
        assertEquals("SERIAL", cfg.tpaModo());
        assertEquals("COM7", cfg.tpaPorta());
        assertEquals(115200, cfg.tpaBaud());
        assertTrue(cfg.balancaSerial());
        assertEquals("COM8", cfg.balancaPorta());
        assertEquals(4800, cfg.balancaBaud());
    }

    @Test
    void usaPropriedadesDeSistemaQuandoOPostoNaoDefine() {
        System.setProperty("kubata.pdv.tpa.modo", "TCP");
        System.setProperty("kubata.pdv.tpa.host", "10.0.0.5");
        System.setProperty("kubata.pdv.tpa.portaTcp", "8000");

        PdvPerifericosConfig cfg = PdvPerifericosConfig.from(null);
        assertEquals("TCP", cfg.tpaModo());
        assertEquals("10.0.0.5", cfg.tpaHost());
        assertEquals(8000, cfg.tpaPortaTcp());
    }

    @Test
    void valoresPorDefeitoQuandoNadaEstaConfigurado() {
        PdvPerifericosConfig cfg = PdvPerifericosConfig.from(null);
        assertEquals(PdvPerifericosConfig.TPA_SIMULADO, cfg.tpaModo());
        assertTrue(cfg.tpaSimulado());
        assertEquals(9600, cfg.tpaBaud());
        assertEquals(9100, cfg.tpaPortaTcp());
        assertEquals(15000, cfg.tpaTimeoutMs());
        assertEquals(PdvPerifericosConfig.BALANCA_OFF, cfg.balancaModo());
        assertFalse(cfg.balancaSerial());
    }

    @Test
    void modoExternoLegadoEhTratadoComoManual() {
        PostoPdv posto = new PostoPdv();
        posto.setTpaModo("EXTERNO");
        PdvPerifericosConfig cfg = PdvPerifericosConfig.from(posto);
        assertTrue(cfg.tpaManual());
        assertFalse(cfg.tpaSimulado());
    }
}
