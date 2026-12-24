package ao.allon.kubata.core.license;

import ao.allon.kubata.core.domain.LicencaEdicao;
import ao.allon.kubata.core.domain.ModuloAtivo;
import ao.allon.kubata.core.repository.LicencaEdicaoRepository;
import ao.allon.kubata.core.repository.ModuloAtivoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.util.ReflectionTestUtils;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.security.KeyPair;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LicencaEdicaoServiceTest {

    private static final String SEGREDO = "segredo-teste";

    @Mock
    private LicencaEdicaoRepository licencaEdicaoRepository;

    @Mock
    private ModuloAtivoRepository moduloAtivoRepository;

    private LicencaEdicaoService service;

    @BeforeEach
    void setUp() {
        service = new LicencaEdicaoService(licencaEdicaoRepository, moduloAtivoRepository, SEGREDO);
    }

    private MockEnvironment ambienteProd() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("prod");
        return environment;
    }

    @Test
    void edicaoAtivaDevolveOmissoQuandoSemLicenca() {
        when(licencaEdicaoRepository.findFirstByAtivaTrueOrderByIdAsc()).thenReturn(Optional.empty());

        assertEquals("NAO_LICENCIADA", service.edicaoAtiva());
    }

    @Test
    void resumoEstadoSemLicencaNaoAssumeProfessional() {
        when(licencaEdicaoRepository.findFirstByAtivaTrueOrderByIdAsc()).thenReturn(Optional.empty());

        LicencaEdicaoService.ResumoEstado resumo = service.resumoEstado(LocalDate.now());

        assertEquals("NAO_LICENCIADA", resumo.edicao());
        assertEquals(LicencaChaveV2.EstadoLicenca.SEM_LICENCA, resumo.estado());
        assertFalse(resumo.configurada());
    }

    @Test
    void modulosDaEdicaoSemLicencaDevolveListaVazia() {
        assertTrue(service.modulosDaEdicao(LicencaEdicaoService.EDICAO_POR_OMISSAO).isEmpty());
        verifyNoInteractions(moduloAtivoRepository);
    }

    @Test
    void producaoBloqueiaAtivacaoManualDeEdicao() {
        ReflectionTestUtils.setField(service, "environment", new MockEnvironment().setActiveProfiles("prod"));

        assertThrows(IllegalStateException.class,
                () -> service.definirEdicao("POS", "Cliente", null, LocalDate.now().plusYears(1)));
        verifyNoInteractions(licencaEdicaoRepository);
    }

    @Test
    void producaoRejeitaChaveLegadaKb1() {
        ReflectionTestUtils.setField(service, "environment", new MockEnvironment().setActiveProfiles("prod"));
        String chaveKb1 = LicencaChave.gerar("POS", "Cliente", LocalDate.now().plusDays(30), SEGREDO);

        assertThrows(IllegalArgumentException.class,
                () -> service.ativarComChave(chaveKb1, LocalDate.now()));
        verifyNoInteractions(licencaEdicaoRepository);
    }

    @Test
    void producaoNaoPermiteAtivarModuloForaDaLicencaKb2() {
        KeyPair par = LicencaChaveV2.gerarParDeChaves();
        String pub = LicencaChaveV2.codificarChavePublica(par.getPublic());
        LicencaEdicaoService serviceV2 = new LicencaEdicaoService(
                licencaEdicaoRepository, moduloAtivoRepository, SEGREDO, pub);
        ReflectionTestUtils.setField(serviceV2, "environment", new MockEnvironment().setActiveProfiles("prod"));

        String chave = LicencaChaveV2.gerar(
                new LicencaChaveV2.LicencaPayload(null, "POS", "Loja", null,
                        LicencaChaveV2.TIPO_SUBSCRICAO, LocalDate.now(), LocalDate.now().plusYears(1),
                        List.of("VENDAS", "POS", "STOCK"), 1, 5, null),
                par.getPrivate());
        LicencaEdicao ativa = new LicencaEdicao();
        ativa.setEdicao("POS");
        ativa.setChaveLicenca(chave);
        ativa.setTitular("Loja");
        ativa.setValidade(LocalDate.now().plusYears(1));
        ativa.setAtiva(true);
        when(licencaEdicaoRepository.findFirstByAtivaTrueOrderByIdAsc()).thenReturn(Optional.of(ativa));

        assertThrows(IllegalStateException.class,
                () -> serviceV2.definirModuloAtivo("POS", "FINANCEIRO", true));
        verifyNoInteractions(moduloAtivoRepository);
    }

    @Test
    void definirEdicaoDesativaAnterioresEPersisteNova() {
        when(licencaEdicaoRepository.findAll()).thenReturn(List.of());
        when(licencaEdicaoRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        LicencaEdicao resultado = service.definirEdicao("pos", "Cliente X", null, LocalDate.now().plusYears(1));

        assertEquals("POS", resultado.getEdicao());
        assertEquals("Cliente X", resultado.getTitular());
        assertTrue(resultado.getAtiva());
        verify(licencaEdicaoRepository).save(any());
    }

    @Test
    void ativarComChaveValidaAplicaEdicaoDaChave() {
        String chave = LicencaChave.gerar("POS", "Cliente Y", LocalDate.now().plusYears(1), SEGREDO);
        when(licencaEdicaoRepository.findAll()).thenReturn(List.of());
        when(licencaEdicaoRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        LicencaEdicao resultado = service.ativarComChave(chave, LocalDate.now());

        assertEquals("POS", resultado.getEdicao());
        assertEquals("Cliente Y", resultado.getTitular());
    }

    @Test
    void ativarComChaveInvalidaLancaExcecao() {
        assertThrows(IllegalArgumentException.class,
                () -> service.ativarComChave("KB1.invalido.invalido", LocalDate.now()));
    }

    @Test
    void definirModuloAtivoCriaQuandoNaoExiste() {
        when(moduloAtivoRepository.findByEdicaoAndCodigoModuloIgnoreCase("POS", "STOCK"))
                .thenReturn(Optional.empty());
        when(moduloAtivoRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.definirModuloAtivo("pos", "stock", true);

        ArgumentCaptor<ModuloAtivo> captor = ArgumentCaptor.forClass(ModuloAtivo.class);
        verify(moduloAtivoRepository).save(captor.capture());
        assertEquals("POS", captor.getValue().getEdicao());
        assertEquals("STOCK", captor.getValue().getCodigoModulo());
        assertTrue(captor.getValue().getAtivo());
    }

    @Test
    void ativarComChaveKb2SincronizaModulos() {
        KeyPair par = LicencaChaveV2.gerarParDeChaves();
        String pubB64 = LicencaChaveV2.codificarChavePublica(par.getPublic());
        LicencaEdicaoService serviceV2 = new LicencaEdicaoService(
                licencaEdicaoRepository, moduloAtivoRepository, SEGREDO, pubB64);

        ModuloAtivo antigo = new ModuloAtivo("POS", "FINANCEIRO", true);
        when(licencaEdicaoRepository.findAll()).thenReturn(List.of());
        when(licencaEdicaoRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(moduloAtivoRepository.findByEdicaoOrderByCodigoModuloAsc("POS")).thenReturn(List.of(antigo));
        when(moduloAtivoRepository.findByEdicaoAndCodigoModuloIgnoreCase(eq("POS"), anyString()))
                .thenReturn(Optional.empty());
        when(moduloAtivoRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        String chave = LicencaChaveV2.gerar(
                new LicencaChaveV2.LicencaPayload(null, "POS", "Loja Central", "5000000001",
                        LicencaChaveV2.TIPO_SUBSCRICAO, LocalDate.now(), LocalDate.now().plusYears(1),
                        List.of("VENDAS", "POS"), 1, 5, null),
                par.getPrivate());

        LicencaEdicao resultado = serviceV2.ativarComChave(chave, LocalDate.now());

        assertEquals("POS", resultado.getEdicao());
        assertEquals("Loja Central", resultado.getTitular());
        assertFalse(antigo.getAtivo());
    }

    @Test
    void resumoEstadoDetetaLicencaExpirada() {
        LicencaEdicao exp = new LicencaEdicao();
        exp.setEdicao("POS");
        exp.setTitular("Cliente Exp");
        exp.setValidade(LocalDate.now().minusDays(2));
        exp.setChaveLicenca("KB2.x.y");
        when(licencaEdicaoRepository.findFirstByAtivaTrueOrderByIdAsc()).thenReturn(Optional.of(exp));

        LicencaEdicaoService.ResumoEstado resumo = service.resumoEstado(LocalDate.now());

        assertEquals(LicencaChaveV2.EstadoLicenca.EXPIRADA, resumo.estado());
        assertEquals("KB2", resumo.formato());
        assertTrue(resumo.configurada());
        assertNotNull(resumo.fingerprintLocal());
    }
}
