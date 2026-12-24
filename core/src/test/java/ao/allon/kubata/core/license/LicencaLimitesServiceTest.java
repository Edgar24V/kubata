package ao.allon.kubata.core.license;

import ao.allon.kubata.core.domain.LicencaEdicao;
import ao.allon.kubata.core.repository.EmpresaRepository;
import ao.allon.kubata.core.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LicencaLimitesServiceTest {

    @Mock
    private LicencaEdicaoService licencaEdicaoService;
    @Mock
    private EmpresaRepository empresaRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private AntiRollbackRelogio antiRollbackRelogio;

    private LicencaLimitesService service;

    @BeforeEach
    void setUp() {
        service = new LicencaLimitesService(
                licencaEdicaoService, empresaRepository, userRepository, antiRollbackRelogio);
        when(antiRollbackRelogio.verificarERegistar(any()))
                .thenReturn(new AntiRollbackRelogio.Resultado(true, false, LocalDate.now(), "OK"));
    }

    @Test
    void semLicencaOuSemLimitesPermiteCriar() {
        when(licencaEdicaoService.licencaAtiva()).thenReturn(Optional.empty());
        when(empresaRepository.countByAtivaTrue()).thenReturn(5L);
        when(userRepository.count()).thenReturn(50L);

        assertTrue(service.podeCriarEmpresa());
        assertTrue(service.podeCriarUtilizador());
    }

    @Test
    void bloqueiaQuandoLimiteEmpresasOUtilizadoresAtingido() {
        LicencaEdicao licenca = new LicencaEdicao();
        licenca.setChaveLicenca("KB2.a.b");
        LicencaChaveV2.LicencaPayload payload = new LicencaChaveV2.LicencaPayload(
                "1", "POS", "Cliente", null, "SUBSCRICAO",
                LocalDate.now(), LocalDate.now().plusYears(1),
                List.of("VENDAS", "POS"), 1, 3, null);

        when(licencaEdicaoService.licencaAtiva()).thenReturn(Optional.of(licenca));
        when(licencaEdicaoService.validarChaveDetalhada(any(), any()))
                .thenReturn(new LicencaChaveV2.ResultadoValidacao(
                        true, "KB2", LicencaChaveV2.EstadoLicenca.VALIDA, "OK", payload));
        when(empresaRepository.countByAtivaTrue()).thenReturn(1L);
        when(userRepository.count()).thenReturn(3L);

        assertThrows(IllegalStateException.class, () -> service.exigirPodeCriarEmpresa());
        assertThrows(IllegalStateException.class, () -> service.exigirPodeCriarUtilizador());
    }
}
