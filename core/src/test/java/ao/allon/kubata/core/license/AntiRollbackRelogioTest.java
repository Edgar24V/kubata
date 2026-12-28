package ao.allon.kubata.core.license;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class AntiRollbackRelogioTest {

    @TempDir
    Path tempDir;

    @Test
    void primeiraExecucaoRegistaData() {
        AntiRollbackRelogio guard = new AntiRollbackRelogio(tempDir.resolve("clock.state"));
        LocalDate hoje = LocalDate.of(2026, 12, 23);

        AntiRollbackRelogio.Resultado res = guard.verificarERegistar(hoje);

        assertTrue(res.valido());
        assertFalse(res.relogioRecuado());
        assertEquals(hoje, guard.lerUltimaData());
    }

    @Test
    void avancarDataAtualizaRegisto() {
        AntiRollbackRelogio guard = new AntiRollbackRelogio(tempDir.resolve("clock.state"));
        guard.verificarERegistar(LocalDate.of(2026, 12, 20));

        AntiRollbackRelogio.Resultado res = guard.verificarERegistar(LocalDate.of(2026, 12, 25));

        assertTrue(res.valido());
        assertFalse(res.relogioRecuado());
        assertEquals(LocalDate.of(2026, 12, 25), guard.lerUltimaData());
    }

    @Test
    void toleraUmDiaDeRecuoPorFusoHorario() {
        AntiRollbackRelogio guard = new AntiRollbackRelogio(tempDir.resolve("clock.state"));
        guard.verificarERegistar(LocalDate.of(2026, 12, 23));

        AntiRollbackRelogio.Resultado res = guard.verificarERegistar(LocalDate.of(2026, 12, 22));

        assertTrue(res.valido());
        assertFalse(res.relogioRecuado());
    }

    @Test
    void detectaRetrocessoSuperiorAUmDia() {
        AntiRollbackRelogio guard = new AntiRollbackRelogio(tempDir.resolve("clock.state"));
        guard.verificarERegistar(LocalDate.of(2026, 12, 23));

        AntiRollbackRelogio.Resultado res = guard.verificarERegistar(LocalDate.of(2026, 12, 10));

        assertFalse(res.valido());
        assertTrue(res.relogioRecuado());
        assertEquals(LocalDate.of(2026, 12, 23), res.ultimaDataVista());
    }
}
