package ao.allon.kubata.core.license;

import ao.allon.kubata.core.domain.LicencaEdicao;
import ao.allon.kubata.core.repository.EmpresaRepository;
import ao.allon.kubata.core.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Optional;

/**
 * Verificação e aplicação dos limites comerciais codificados numa licença {@code KB2}
 * (n.º máximo de empresas ativas e n.º máximo de utilizadores).
 *
 * <p>Licenças legadas ({@code KB1}), manuais ou sem limites definidos no payload são
 * tratadas como ilimitadas ({@code null}) para total retrocompatibilidade.</p>
 */
@Service
public class LicencaLimitesService {

    private final LicencaEdicaoService licencaEdicaoService;
    private final EmpresaRepository empresaRepository;
    private final UserRepository userRepository;
    private final AntiRollbackRelogio antiRollbackRelogio;

    /** Fotografia atual da utilização face aos limites da licença ativa. */
    public record EstadoLimites(
            long empresasAtuais,
            Integer limiteEmpresas,
            long utilizadoresAtuais,
            Integer limiteUtilizadores,
            boolean relogioValido,
            String mensagemRelogio
    ) {
        public boolean podeCriarEmpresa() {
            return limiteEmpresas == null || empresasAtuais < limiteEmpresas;
        }

        public boolean podeCriarUtilizador() {
            return limiteUtilizadores == null || utilizadoresAtuais < limiteUtilizadores;
        }
    }

    public LicencaLimitesService(LicencaEdicaoService licencaEdicaoService,
                                 EmpresaRepository empresaRepository,
                                 UserRepository userRepository,
                                 AntiRollbackRelogio antiRollbackRelogio) {
        this.licencaEdicaoService = licencaEdicaoService;
        this.empresaRepository = empresaRepository;
        this.userRepository = userRepository;
        this.antiRollbackRelogio = antiRollbackRelogio;
    }

    @Transactional(readOnly = true)
    public EstadoLimites estadoAtual(LocalDate hoje) {
        Integer limiteEmpresas = null;
        Integer limiteUtilizadores = null;

        Optional<LicencaEdicao> opt = licencaEdicaoService.licencaAtiva();
        if (opt.isPresent()) {
            String chave = opt.get().getChaveLicenca();
            if (chave != null && !chave.isBlank()) {
                LicencaChaveV2.ResultadoValidacao res = licencaEdicaoService.validarChaveDetalhada(chave, hoje);
                if (res.payload() != null) {
                    limiteEmpresas = res.payload().limiteEmpresas();
                    limiteUtilizadores = res.payload().limiteUtilizadores();
                }
            }
        }

        long empresasAtuais = empresaRepository.countByAtivaTrue();
        long utilizadoresAtuais = userRepository.count();
        AntiRollbackRelogio.Resultado clock = antiRollbackRelogio.verificarERegistar(hoje);

        return new EstadoLimites(
                empresasAtuais,
                limiteEmpresas,
                utilizadoresAtuais,
                limiteUtilizadores,
                clock.valido(),
                clock.mensagem()
        );
    }

    @Transactional(readOnly = true)
    public boolean podeCriarEmpresa() {
        return estadoAtual(LocalDate.now()).podeCriarEmpresa();
    }

    @Transactional(readOnly = true)
    public boolean podeCriarUtilizador() {
        return estadoAtual(LocalDate.now()).podeCriarUtilizador();
    }

    /** Lança {@link IllegalStateException} se o limite de empresas da licença foi atingido. */
    @Transactional(readOnly = true)
    public void exigirPodeCriarEmpresa() {
        EstadoLimites estado = estadoAtual(LocalDate.now());
        if (!estado.podeCriarEmpresa()) {
            throw new IllegalStateException(
                    "Limite de empresas da licença atingido (" + estado.empresasAtuais()
                            + "/" + estado.limiteEmpresas() + "). Atualize a licença para adicionar mais empresas."
            );
        }
    }

    /** Lança {@link IllegalStateException} se o limite de utilizadores da licença foi atingido. */
    @Transactional(readOnly = true)
    public void exigirPodeCriarUtilizador() {
        EstadoLimites estado = estadoAtual(LocalDate.now());
        if (!estado.podeCriarUtilizador()) {
            throw new IllegalStateException(
                    "Limite de utilizadores da licença atingido (" + estado.utilizadoresAtuais()
                            + "/" + estado.limiteUtilizadores() + "). Atualize a licença para adicionar mais utilizadores."
            );
        }
    }
}
