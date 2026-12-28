package ao.allon.kubata.pdvservice.perifericos.tpa;

import ao.allon.kubata.pdvservice.perifericos.PdvPerifericosConfig;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class TpaDriverFactoryTest {

    private static PdvPerifericosConfig cfg(String modo) {
        return new PdvPerifericosConfig(modo, "COM3", 9600, "127.0.0.1", 9100, 15000, "OFF", null, 9600);
    }

    @Test
    void deveSelecionarDriverPorModo() {
        assertInstanceOf(TpaDriverSimulado.class, TpaDriverFactory.criar(cfg("SIMULADO")));
        assertInstanceOf(TpaDriverSerial.class, TpaDriverFactory.criar(cfg("SERIAL")));
        assertInstanceOf(TpaDriverTcp.class, TpaDriverFactory.criar(cfg("TCP")));
        assertInstanceOf(TpaDriverManual.class, TpaDriverFactory.criar(cfg("MANUAL")));
    }

    @Test
    void modoLegadoExternoRecaiEmManual() {
        assertInstanceOf(TpaDriverManual.class, TpaDriverFactory.criar(cfg("EXTERNO")));
    }

    @Test
    void modoDesconhecidoOuNuloRecaiEmSimulado() {
        assertInstanceOf(TpaDriverSimulado.class, TpaDriverFactory.criar(cfg("XYZ")));
        assertInstanceOf(TpaDriverSimulado.class, TpaDriverFactory.criar(null));
    }
}
