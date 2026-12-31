package ao.allon.kubata.faturacao.service.agt;

import ao.allon.kubata.faturacao.domain.Cliente;
import ao.allon.kubata.faturacao.domain.Fatura;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.ExecutionException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AGTElectronicInvoiceServiceTest {

    private MockEnvironment ambienteProd() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("prod");
        return environment;
    }

    @Test
    void producaoNaoDevolveAceitacaoSimuladaQuandoApiEstaDesativada() {
        AGTInvoiceMapperService mapper = mock(AGTInvoiceMapperService.class);
        JWSDigitalSignatureService signatures = mock(JWSDigitalSignatureService.class);
        AGTElectronicInvoiceService service = new AGTElectronicInvoiceService(mapper, signatures);
        ReflectionTestUtils.setField(service, "environment", ambienteProd());
        ReflectionTestUtils.setField(service, "agtApiEnabled", false);

        assertThrows(ExecutionException.class,
                () -> service.submitInvoicesAsync(List.of(new Fatura())).get());
        assertThrows(IllegalStateException.class,
                () -> service.consultValidationStatus("TEST-CODE"));
        verifyNoInteractions(mapper);
    }

    @Test
    void producaoRecusaSubmissaoSemEndpointEChaveOficiais() {
        AGTElectronicInvoiceService service = new AGTElectronicInvoiceService(
                mock(AGTInvoiceMapperService.class), mock(JWSDigitalSignatureService.class));
        ReflectionTestUtils.setField(service, "environment", ambienteProd());
        ReflectionTestUtils.setField(service, "agtApiEnabled", true);
        ReflectionTestUtils.setField(service, "agtApiUrl", "");
        ReflectionTestUtils.setField(service, "agtApiKey", "");

        assertThrows(ExecutionException.class,
                () -> service.submitInvoicesAsync(List.of(new Fatura())).get());
    }

    @Test
    void producaoNaoApresentaNifNaoConsultadoComoValidado() {
        AGTElectronicInvoiceService service = new AGTElectronicInvoiceService(
                mock(AGTInvoiceMapperService.class), mock(JWSDigitalSignatureService.class));
        ReflectionTestUtils.setField(service, "environment", ambienteProd());

        var result = service.validateNif("5000000001");

        assertFalse(result.valid());
        assertTrue(result.message().contains("indisponível"));
    }

    @Test
    void producaoNaoValidaNifDeConsumidorFinalSemConsultaOficial() {
        AGTElectronicInvoiceService service = new AGTElectronicInvoiceService(
                mock(AGTInvoiceMapperService.class), mock(JWSDigitalSignatureService.class));
        ReflectionTestUtils.setField(service, "environment", ambienteProd());

        var result = service.validateNif("999123456");

        assertFalse(result.valid());
        assertTrue(result.message().contains("indisponível"));
    }

    @Test
    void producaoNaoSubstituiFalhaDeAssinaturaPorPlaceholder() {
        JWSDigitalSignatureService signatures = mock(JWSDigitalSignatureService.class);
        when(signatures.signDocument(anyString(), anyString(), any(BigDecimal.class), anyString(), anyString()))
                .thenThrow(new IllegalStateException("certificado ausente"));
        AGTElectronicInvoiceService service = new AGTElectronicInvoiceService(
                mock(AGTInvoiceMapperService.class), signatures);
        ReflectionTestUtils.setField(service, "environment", ambienteProd());

        Cliente cliente = new Cliente();
        cliente.setNif("5000000001");
        Fatura fatura = new Fatura();
        fatura.setNumero("FT 2026/1");
        fatura.setDataEmissao(LocalDate.of(2026, 12, 24));
        fatura.setTotal(new BigDecimal("100.00"));
        fatura.setHash("hash-documento");
        fatura.setCliente(cliente);

        assertThrows(IllegalStateException.class, () -> service.generateDocumentSignature(fatura));
    }
}
