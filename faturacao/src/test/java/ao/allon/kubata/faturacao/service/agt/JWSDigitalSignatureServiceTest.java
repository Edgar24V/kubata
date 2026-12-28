package ao.allon.kubata.faturacao.service.agt;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertThrows;

class JWSDigitalSignatureServiceTest {

    private MockEnvironment ambienteProd() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("prod");
        return environment;
    }

    @Test
    void bloqueiaHmacMesmoQuandoExisteSegredoEmProducao() {
        JWSDigitalSignatureService service = new JWSDigitalSignatureService();
        ReflectionTestUtils.setField(service, "environment", ambienteProd());
        ReflectionTestUtils.setField(service, "signatureType", "HMAC_SHA256");
        ReflectionTestUtils.setField(service, "hmacSecretKey", "segredo-nao-vazio");

        assertThrows(RuntimeException.class, () -> service.signDocument(
                "FT 2026/1", "2026-12-24", new BigDecimal("100.00"), "5000000001", "hash-documento"));
    }

    @Test
    void bloqueiaAssinaturaDeDesenvolvimentoEmProducaoSemCertificado() {
        JWSDigitalSignatureService service = new JWSDigitalSignatureService();
        ReflectionTestUtils.setField(service, "environment", ambienteProd());
        ReflectionTestUtils.setField(service, "signatureType", "RSA_SHA256");
        ReflectionTestUtils.setField(service, "certificatePath", "");
        ReflectionTestUtils.setField(service, "certificatePassword", "");

        assertThrows(RuntimeException.class, () -> service.signDocument(
                "FT 2026/1", "2026-12-24", new BigDecimal("100.00"), "5000000001", "hash-documento"));
    }
}
