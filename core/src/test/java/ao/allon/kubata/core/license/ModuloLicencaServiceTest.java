package ao.allon.kubata.core.license;

import ao.allon.kubata.core.domain.LicencaEdicao;
import ao.allon.kubata.core.domain.ModuloAtivo;
import ao.allon.kubata.core.repository.LicencaEdicaoRepository;
import ao.allon.kubata.core.repository.ModuloAtivoRepository;
import ao.allon.kubata.core.repository.ModuloSistemaRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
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
    void bloqueiaModuloQuandoLicencaExpirou() {
        LicencaEdicao licenca = new LicencaEdicao();
        licenca.setEdicao("POS");
        licenca.setValidade(LocalDate.now().minusDays(1));
        when(licencaEdicaoRepository.findFirstByAtivaTrueOrderByIdAsc()).thenReturn(Optional.of(licenca));

        assertFalse(service.isAtivo("POS"));
        verifyNoInteractions(moduloAtivoRepository);
    }
}
