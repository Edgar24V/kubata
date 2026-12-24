package ao.allon.kubata.core.license;

import ao.allon.kubata.core.domain.ModuloSistema;
import ao.allon.kubata.core.repository.LicencaEdicaoRepository;
import ao.allon.kubata.core.repository.ModuloAtivoRepository;
import ao.allon.kubata.core.repository.ModuloSistemaRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Optional;
import java.util.Arrays;
import java.util.Locale;

/**
 * Ponto único de verificação de licenciamento modular.
 *
 * <p>Os listeners de integração automática consultam este serviço antes de
 * executar qualquer efeito colateral. Assim, é possível ativar ou desativar um
 * módulo (e todos os listeners que dele dependem) através da licença registada
 * nas tabelas {@code adm_modulo_sistema} e {@code adm_modulos_ativos}, sem
 * alterar o código.</p>
 *
 * <p>São aplicadas duas regras, por ordem:</p>
 * <ol>
 *   <li>Estado administrativo do módulo ({@code adm_modulo_sistema}): um módulo
 *       com estado {@code INACTIVO} ou {@code ERRO} está desativado.</li>
 *   <li>Licença por edição do produto ({@code adm_licenca} + {@code adm_modulos_ativos}):
 *       a edição ativa (Starter / POS / Professional) determina se o módulo está
 *       licenciado. Sem licença ativa ou sem flag explícita, o acesso é negado.</li>
 * </ol>
 */
@Service
public class ModuloLicencaService {

    private final ModuloSistemaRepository moduloSistemaRepository;
    private final LicencaEdicaoRepository licencaEdicaoRepository;
    private final ModuloAtivoRepository moduloAtivoRepository;

    @Autowired(required = false)
    private LicencaEdicaoService licencaEdicaoService;

    @Autowired(required = false)
    private Environment environment;

    public ModuloLicencaService(ModuloSistemaRepository moduloSistemaRepository,
                                LicencaEdicaoRepository licencaEdicaoRepository,
                                ModuloAtivoRepository moduloAtivoRepository) {
        this.moduloSistemaRepository = moduloSistemaRepository;
        this.licencaEdicaoRepository = licencaEdicaoRepository;
        this.moduloAtivoRepository = moduloAtivoRepository;
    }

    /**
     * @param codigoModulo código do módulo (ex.: STOCK, FINANCEIRO, CONTABILIDADE, VENDAS)
     * @return {@code true} se o módulo estiver licenciado e ativo
     */
    @Transactional(readOnly = true)
    public boolean isAtivo(String codigoModulo) {
        if (codigoModulo == null || codigoModulo.isBlank()) {
            return false;
        }
        boolean estadoAdministrativoOk = moduloSistemaRepository.findByCodigoIgnoreCase(codigoModulo)
                .map(modulo -> modulo.getEstado() != ModuloSistema.EstadoModulo.INACTIVO
                        && modulo.getEstado() != ModuloSistema.EstadoModulo.ERRO)
                .orElse(true);
        if (!estadoAdministrativoOk) {
            return false;
        }
        return licenciadoNaEdicaoAtiva(codigoModulo);
    }

    /** Edição ativa da instalação (Starter / POS / Professional), se definida. */
    @Transactional(readOnly = true)
    public Optional<String> edicaoAtiva() {
        return licencaEdicaoRepository.findFirstByAtivaTrueOrderByIdAsc()
                .map(licenca -> licenca.getEdicao());
    }

    /**
     * Indica se a licença ativa está expirada face à data de referência.
     * Uma licença sem data de validade (perpétua) ou sem registo não é considerada expirada.
     */
    @Transactional(readOnly = true)
    public boolean isLicencaExpirada(LocalDate hoje) {
        LocalDate referencia = hoje == null ? LocalDate.now() : hoje;
        return licencaEdicaoRepository.findFirstByAtivaTrueOrderByIdAsc()
                .map(l -> l.getValidade() != null && l.getValidade().isBefore(referencia))
                .orElse(false);
    }

    /**
     * Avalia a flag explícita de licença do módulo. Sem licença ativa, com licença
     * expirada ou sem uma flag de módulo, o acesso é negado.
     */
    private boolean licenciadoNaEdicaoAtiva(String codigoModulo) {
        var licencaOpt = licencaEdicaoRepository.findFirstByAtivaTrueOrderByIdAsc();
        if (licencaOpt.isEmpty()) {
            return false;
        }
        var licenca = licencaOpt.get();
        if (licenca.getValidade() != null && licenca.getValidade().isBefore(LocalDate.now())) {
            return false;
        }

        if (isProduction()) {
            String chave = licenca.getChaveLicenca();
            if (chave == null || !chave.trim().startsWith(LicencaChaveV2.PREFIXO + ".")
                    || licencaEdicaoService == null) {
                return false;
            }
            LicencaChaveV2.ResultadoValidacao validacao =
                    licencaEdicaoService.validarChaveDetalhada(chave, LocalDate.now());
            if (!validacao.valida() || validacao.payload() == null
                    || !licenca.getEdicao().equalsIgnoreCase(validacao.payload().edicao())
                    || !validacao.payload().modulos().contains(codigoModulo.trim().toUpperCase(Locale.ROOT))) {
                return false;
            }
        }

        return moduloAtivoRepository
                .findByEdicaoAndCodigoModuloIgnoreCase(licenca.getEdicao(), codigoModulo)
                .map(moduloAtivo -> Boolean.TRUE.equals(moduloAtivo.getAtivo()))
                .orElse(false);
    }

    private boolean isProduction() {
        return environment != null
                && Arrays.stream(environment.getActiveProfiles()).anyMatch("prod"::equalsIgnoreCase);
    }
}
