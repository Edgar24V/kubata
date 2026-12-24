package ao.allon.kubata.core.license;

import org.junit.jupiter.api.Test;

import java.security.KeyPair;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LicencaChaveV2Test {

    @Test
    void gerarEValidarChaveEd25519Completa() {
        KeyPair par = LicencaChaveV2.gerarParDeChaves();
        LocalDate validade = LocalDate.now().plusYears(1);
        String fp = LicencaChaveV2.fingerprintMaquina();

        LicencaChaveV2.LicencaPayload payload = new LicencaChaveV2.LicencaPayload(
                "lic-001",
                "POS",
                "Supermercado Luanda",
                "5000123456",
                LicencaChaveV2.TIPO_SUBSCRICAO,
                LocalDate.now(),
                validade,
                List.of("VENDAS", "POS", "STOCK"),
                2,
                10,
                fp
        );

        String chave = LicencaChaveV2.gerar(payload, par.getPrivate());
        assertTrue(chave.startsWith("KB2."));

        LicencaChaveV2.ResultadoValidacao res = LicencaChaveV2.validar(
                chave, par.getPublic(), LocalDate.now(), fp);
        assertTrue(res.valida());
        assertEquals("KB2", res.formato());
        assertEquals(LicencaChaveV2.EstadoLicenca.VALIDA, res.estado());
        assertEquals("POS", res.payload().edicao());
        assertEquals("5000123456", res.payload().nif());
        assertEquals(List.of("VENDAS", "POS", "STOCK"), res.payload().modulos());
        assertEquals(2, res.payload().limiteEmpresas());
        assertEquals(10, res.payload().limiteUtilizadores());
    }

    @Test
    void rejeitaChaveAssinadaComOutraChavePrivada() {
        KeyPair parEmissor = LicencaChaveV2.gerarParDeChaves();
        KeyPair parOutro = LicencaChaveV2.gerarParDeChaves();

        LicencaChaveV2.LicencaPayload payload = new LicencaChaveV2.LicencaPayload(
                null, "PROFESSIONAL", "Cliente", null, null,
                LocalDate.now(), LocalDate.now().plusYears(1), List.of(), null, null, null);
        String chave = LicencaChaveV2.gerar(payload, parOutro.getPrivate());

        LicencaChaveV2.ResultadoValidacao res = LicencaChaveV2.validar(
                chave, parEmissor.getPublic(), LocalDate.now(), null);
        assertFalse(res.valida());
        assertEquals(LicencaChaveV2.EstadoLicenca.INVALIDA, res.estado());
    }

    @Test
    void rejeitaChaveAdulterada() {
        KeyPair par = LicencaChaveV2.gerarParDeChaves();
        LicencaChaveV2.LicencaPayload payload = new LicencaChaveV2.LicencaPayload(
                null, "STARTER", "Cliente", null, null,
                LocalDate.now(), LocalDate.now().plusYears(1), List.of("VENDAS"), null, null, null);
        String chave = LicencaChaveV2.gerar(payload, par.getPrivate());
        String[] partes = chave.split("\\.");
        String assinatura = partes[2];
        char primeiro = assinatura.charAt(0) == 'A' ? 'B' : 'A';
        String adulterada = partes[0] + "." + partes[1] + "." + primeiro + assinatura.substring(1);

        LicencaChaveV2.ResultadoValidacao res = LicencaChaveV2.validar(
                adulterada, par.getPublic(), LocalDate.now(), null);
        assertFalse(res.valida());
    }

    @Test
    void rejeitaChaveExpiradaEDetetaAExpirar() {
        KeyPair par = LicencaChaveV2.gerarParDeChaves();
        LocalDate hoje = LocalDate.now();

        String expirada = LicencaChaveV2.gerar(new LicencaChaveV2.LicencaPayload(
                null, "POS", "Cliente", null, null, hoje.minusYears(1), hoje.minusDays(1),
                List.of(), null, null, null), par.getPrivate());
        LicencaChaveV2.ResultadoValidacao r1 = LicencaChaveV2.validar(expirada, par.getPublic(), hoje, null);
        assertFalse(r1.valida());
        assertEquals(LicencaChaveV2.EstadoLicenca.EXPIRADA, r1.estado());

        String aExpirar = LicencaChaveV2.gerar(new LicencaChaveV2.LicencaPayload(
                null, "POS", "Cliente", null, null, hoje, hoje.plusDays(15),
                List.of(), null, null, null), par.getPrivate());
        LicencaChaveV2.ResultadoValidacao r2 = LicencaChaveV2.validar(aExpirar, par.getPublic(), hoje, null);
        assertTrue(r2.valida());
        assertEquals(LicencaChaveV2.EstadoLicenca.A_EXPIRAR, r2.estado());
    }

    @Test
    void rejeitaFingerprintDiferente() {
        KeyPair par = LicencaChaveV2.gerarParDeChaves();
        String chave = LicencaChaveV2.gerar(new LicencaChaveV2.LicencaPayload(
                null, "POS", "Cliente", null, null, LocalDate.now(), null,
                List.of(), null, null, "AAAA-BBBB-CCCC-DDDD"), par.getPrivate());

        LicencaChaveV2.ResultadoValidacao res = LicencaChaveV2.validar(
                chave, par.getPublic(), LocalDate.now(), "1111-2222-3333-4444");
        assertFalse(res.valida());
        assertEquals(LicencaChaveV2.EstadoLicenca.FINGERPRINT_INVALIDO, res.estado());
    }

    @Test
    void reportaChavePublicaAusente() {
        KeyPair par = LicencaChaveV2.gerarParDeChaves();
        String chave = LicencaChaveV2.gerar(new LicencaChaveV2.LicencaPayload(
                null, "POS", "Cliente", null, null, LocalDate.now(), null,
                List.of(), null, null, null), par.getPrivate());

        LicencaChaveV2.ResultadoValidacao res = LicencaChaveV2.validar(
                chave, null, LocalDate.now(), null);
        assertFalse(res.valida());
        assertEquals(LicencaChaveV2.EstadoLicenca.CHAVE_PUBLICA_AUSENTE, res.estado());
    }

    @Test
    void mantemCompatibilidadeComFallbackKb1() {
        String segredo = "segredo-legacy";
        String kb1 = LicencaChave.gerar("POS", "Cliente Legacy", LocalDate.now().plusMonths(6), segredo);

        LicencaChaveV2.ResultadoValidacao res = LicencaChaveV2.validarComFallback(
                kb1, null, segredo, LocalDate.now(), null);
        assertTrue(res.valida());
        assertEquals("KB1", res.formato());
        assertEquals("POS", res.payload().edicao());
    }

    @Test
    void codificaEDecodificaParDeChaves() {
        KeyPair par = LicencaChaveV2.gerarParDeChaves();
        String privB64 = LicencaChaveV2.codificarChavePrivada(par.getPrivate());
        String pubB64 = LicencaChaveV2.codificarChavePublica(par.getPublic());

        String chave = LicencaChaveV2.gerar(
                new LicencaChaveV2.LicencaPayload(null, "PROFESSIONAL", "Kubata", null, null,
                        LocalDate.now(), null, List.of(), null, null, null),
                LicencaChaveV2.carregarChavePrivada(privB64));

        LicencaChaveV2.ResultadoValidacao res = LicencaChaveV2.validar(
                chave, LicencaChaveV2.carregarChavePublica(pubB64), LocalDate.now(), null);
        assertTrue(res.valida());
    }
}
