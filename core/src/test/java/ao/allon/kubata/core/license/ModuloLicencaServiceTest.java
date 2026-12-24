package ao.allon.kubata.core.license;

import ao.allon.kubata.core.domain.LicencaEdicao;
import ao.allon.kubata.core.domain.ModuloAtivo;
import ao.allon.kubata.core.repository.LicencaEdicaoRepository;
import ao.allon.kubata.core.repository.ModuloAtivoRepository;
import ao.allon.kubata.core.repository.ModuloSistemaRepository;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.security.KeyPair;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ModuloLicencaServiceTest {

    private final ModuloSistemaRepository moduloSistemaRepository = mock(ModuloSistemaRepository.class);
    private final LicencaEdicaoRepository licencaEdicaoRepository = mock(LicencaEdicaoRepository.class);
    private final ModuloAtivoRepository moduloAtivoRepository = mock(ModuloAtivoRepository.class);
    private final ModuloLicencaService service = new ModuloLicencaService(
            moduloSistemaRepository, licencaEdicaoRepository, moduloAtivoRepository);

    @Test
    void bloqueiaModuloQuandoNaoExisteLicencaAtiva() {
        when(licencaEdicaoRepository.findFirstByAtivaTrueOrderByIdAsc()).thenReturn(Optional.empty());

        assertFalse(service.isAtivo("POS"));
        assertFalse(service.isAtivo(null));
        assertFalse(service.isAtivo(" "));
    }

    @Test
    void bloqueiaModuloQuandoFlagDaEdicaoNaoExiste() {
        LicencaEdicao licenca = new LicencaEdicao();
        licenca.setEdicao("POS");
        licenca.setValidade(LocalDate.now().plusDays(30));
        when(licencaEdicaoRepository.findFirstByAtivaTrueOrderByIdAsc()).thenReturn(Optional.of(licenca));
        when(moduloAtivoRepository.findByEdicaoAndCodigoModuloIgnoreCase("POS", "POS"))
                .thenReturn(Optional.empty());

        assertFalse(service.isAtivo("POS"));
    }

    @Test
    void permiteModuloExplicitamenteIncluidoEmLicencaValida() {
        LicencaEdicao licenca = new LicencaEdicao();
        licenca.setEdicao("POS");
        licenca.setValidade(LocalDate.now().plusDays(30));
        when(licencaEdicaoRepository.findFirstByAtivaTrueOrderByIdAsc()).thenReturn(Optional.of(licenca));
        when(moduloAtivoRepository.findByEdicaoAndCodigoModuloIgnoreCase("POS", "POS"))
                .thenReturn(Optional.of(new ModuloAtivo("POS", "POS", true)));

        assertTrue(service.isAtivo("POS"));
    }

    @Test
    void producaoBloqueiaLicencaManualMesmoComFlagAtiva() {
        LicencaEdicao manual = new LicencaEdicao();
        manual.setEdicao("POS");
        manual.setValidade(LocalDate.now().plusDays(30));
        when(licencaEdicaoRepository.findFirstByAtivaTrueOrderByIdAsc()).thenReturn(Optional.of(manual));
        when(moduloAtivoRepository.findByEdicaoAndCodigoModuloIgnoreCase("POS", "POS"))
                .thenReturn(Optional.of(new ModuloAtivo("POS", "POS", true)));

        ModuloLicencaService servicoProd = servicoProd();
        assertFalse(servicoProd.isAtivo("POS"));
    }

    @Test
    void producaoExigeModuloDeclaradoNaChaveKb2Assinada() {
        KeyPair par = LicencaChaveV2.gerarParDeChaves();
        String chavePublica = LicencaChaveV2.codificarChavePublica(par.getPublic());
        String chave = LicencaChaveV2.gerar(
                new LicencaChaveV2.LicencaPayload(null, "POS", "Loja", null,
                        LicencaChaveV2.TIPO_SUBSCRICAO, LocalDate.now(), LocalDate.now().plusYears(1),
                        List.of("POS"), 1, 5, null),
                par.getPrivate());

        LicencaEdicao assinada = new LicencaEdicao();
        assinada.setEdicao("POS");
        assinada.setChaveLicenca(chave);
        assinada.setTitular("Loja");
        assinada.setValidade(LocalDate.now().plusYears(1));
        assinada.setAtiva(true);
        when(licencaEdicaoRepository.findFirstByAtivaTrueOrderByIdAsc()).thenReturn(Optional.of(assinada));
        when(moduloAtivoRepository.findByEdicaoAndCodigoModuloIgnoreCase("POS", "POS"))
                .thenReturn(Optional.of(new ModuloAtivo("POS", "POS", true)));
        when(moduloAtivoRepository.findByEdicaoAndCodigoModuloIgnoreCase("POS", "FINANCEIRO"))
                .thenReturn(Optional.of(new ModuloAtivo("POS", "FINANCEIRO", true)));

        LicencaEdicaoService edicaoService = new LicencaEdicaoService(
                licencaEdicaoRepository, moduloAtivoRepository, "segredo-teste", chavePublica);
        ModuloLicencaService servicoProd = servicoProd(edicaoService);

        assertTrue(servicoProd.isAtivo("POS"));
        assertFalse(servicoProd.isAtivo("FINANCEIRO"));
    }

    private MockEnvironment ambienteProd() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("prod");
        return environment;
    }

    private ModuloLicencaService servicoProd() {
        return servicoProd(null);
    }

    private ModuloLicencaService servicoProd(LicencaEdicaoService edicaoService) {
        ModuloLicencaService servico = new ModuloLicencaService(
                moduloSistemaRepository, licencaEdicaoRepository, moduloAtivoRepository);
        ReflectionTestUtils.setField(servico, "licencaEdicaoService", edicaoService);
        ReflectionTestUtils.setField(servico, "environment", new MockEnvironment().setActiveProfiles("prod"));
        return servico;
    }

    @Test
    void bloqueiaModuloQuandoLicencaExpirou() {
        LicencaEdicao licenca = new LicencaEdicao();
        licenca.setEdicao("POS");
        licenca.setValidade(LocalDate.now().minusDays(1));
        when(licencaEdicaoRepository.findFirstByAtivaTrueOrderByIdAsc()).thenReturn(Optional.of(licenca));

        assertFalse(service.isAtivo("POS"));
        verifyNoInteractions(moduloAtivoRepository);
    }
}
