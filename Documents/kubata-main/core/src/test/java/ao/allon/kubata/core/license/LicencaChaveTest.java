package ao.allon.kubata.core.license;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class LicencaChaveTest {

    private static final String SEGREDO = "segredo-teste";

    @Test
    void gerarEValidarChaveComValidade() {
        LocalDate validade = LocalDate.now().plusYears(1);

        String chave = LicencaChave.gerar("POS", "Cliente X", validade, SEGREDO);

        assertTrue(chave.startsWith("KB1."));
        Optional<LicencaChave.Conteudo> conteudo = LicencaChave.validar(chave, SEGREDO, LocalDate.now());
        assertTrue(conteudo.isPresent());
        assertEquals("POS", conteudo.get().edicao());
        assertEquals("Cliente X", conteudo.get().titular());
        assertEquals(validade, conteudo.get().validade());
    }

    @Test
    void gerarEValidarChaveSemExpiracao() {
        String chave = LicencaChave.gerar("PROFESSIONAL", "Kubata", null, SEGREDO);

        Optional<LicencaChave.Conteudo> conteudo = LicencaChave.validar(chave, SEGREDO, LocalDate.now());
        assertTrue(conteudo.isPresent());
        assertEquals("PROFESSIONAL", conteudo.get().edicao());
        assertNull(conteudo.get().validade());
    }

    @Test
    void chaveComSegredoErradoEInvalida() {
        String chave = LicencaChave.gerar("POS", "Cliente", LocalDate.now().plusDays(10), SEGREDO);

        assertTrue(LicencaChave.validar(chave, "outro-segredo", LocalDate.now()).isEmpty());
    }

    @Test
    void chaveAdulteradaEInvalida() {
        String chave = LicencaChave.gerar("STARTER", "Cliente", LocalDate.now().plusDays(10), SEGREDO);
        String adulterada = chave.substring(0, chave.length() - 2) + "AA";

        assertTrue(LicencaChave.validar(adulterada, SEGREDO, LocalDate.now()).isEmpty());
    }

    @Test
    void chaveExpiradaERejeitada() {
        String chave = LicencaChave.gerar("POS", "Cliente", LocalDate.now().minusDays(1), SEGREDO);

        assertTrue(LicencaChave.validar(chave, SEGREDO, LocalDate.now()).isEmpty());
    }

    @Test
    void chaveMalFormadaEInvalida() {
        assertTrue(LicencaChave.validar(null, SEGREDO, LocalDate.now()).isEmpty());
        assertTrue(LicencaChave.validar("", SEGREDO, LocalDate.now()).isEmpty());
        assertTrue(LicencaChave.validar("KB1.semassinatura", SEGREDO, LocalDate.now()).isEmpty());
        assertTrue(LicencaChave.validar("XX1.aaa.bbb", SEGREDO, LocalDate.now()).isEmpty());
    }
}
