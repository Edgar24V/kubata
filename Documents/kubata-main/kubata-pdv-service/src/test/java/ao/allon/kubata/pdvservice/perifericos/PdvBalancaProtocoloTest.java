package ao.allon.kubata.pdvservice.perifericos;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class PdvBalancaProtocoloTest {

    @Test
    void extraiUltimoTokenNumericoDaTrama() {
        assertEquals(0, new BigDecimal("1.250")
                .compareTo(PdvBalancaProtocolo.interpretar("ST,GS,+  1.250kg").orElseThrow()));
        assertEquals(0, new BigDecimal("1.250")
                .compareTo(PdvBalancaProtocolo.interpretar("1.250").orElseThrow()));
    }

    @Test
    void aceitaVirgulaComoSeparadorDecimal() {
        assertEquals(0, new BigDecimal("2.500")
                .compareTo(PdvBalancaProtocolo.interpretar("PESO: 2,500 kg").orElseThrow()));
    }

    @Test
    void rejeitaLeiturasInvalidas() {
        assertTrue(PdvBalancaProtocolo.interpretar(null).isEmpty());
        assertTrue(PdvBalancaProtocolo.interpretar("").isEmpty());
        assertTrue(PdvBalancaProtocolo.interpretar("sem numeros").isEmpty());
        // peso zero não é uma leitura válida
        assertTrue(PdvBalancaProtocolo.interpretar("0.000").isEmpty());
    }

    @Test
    void devolveOptionalVazioQuandoNaoHaLeitura() {
        Optional<BigDecimal> r = PdvBalancaProtocolo.interpretar("   ");
        assertTrue(r.isEmpty());
    }
}
