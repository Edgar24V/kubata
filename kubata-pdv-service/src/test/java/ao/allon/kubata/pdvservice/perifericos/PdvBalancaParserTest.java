package ao.allon.kubata.pdvservice.perifericos;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class PdvBalancaParserTest {

    // Formato por defeito: [2][PLU 6][peso 5 em gramas][controlo 1] = 13 dígitos

    @Test
    void deveReconhecerEtiquetaDeBalancaValida() {
        assertTrue(PdvBalancaParser.pareceEtiquetaBalanca("2001234015000"));
    }

    @Test
    void deveRejeitarCodigoComFormatoDiferente() {
        assertFalse(PdvBalancaParser.pareceEtiquetaBalanca(null));
        assertFalse(PdvBalancaParser.pareceEtiquetaBalanca(""));
        assertFalse(PdvBalancaParser.pareceEtiquetaBalanca("123"));
        // prefixo errado
        assertFalse(PdvBalancaParser.pareceEtiquetaBalanca("3001234015000"));
        // contém caracteres não numéricos
        assertFalse(PdvBalancaParser.pareceEtiquetaBalanca("20012340150AB"));
    }

    @Test
    void deveInterpretarPluEPesoEmQuilogramas() {
        PdvBalancaParser.Etiqueta et = PdvBalancaParser.analisar("2001234015000");
        assertNotNull(et);
        assertEquals("001234", et.plu());
        assertEquals(0, new BigDecimal("1.500").compareTo(et.quantidade()));
    }

    @Test
    void deveDevolverNullParaCodigoInvalido() {
        assertNull(PdvBalancaParser.analisar("123"));
        assertNull(PdvBalancaParser.analisar(null));
    }

    @Test
    void deveDevolverNullQuandoPesoEhZero() {
        assertNull(PdvBalancaParser.analisar("2001234000000"));
    }
}
