package ao.allon.kubata.core.license;

import ao.allon.kubata.core.domain.ModuloSistema;
import ao.allon.kubata.core.repository.LicencaEdicaoRepository;
import ao.allon.kubata.core.repository.ModuloAtivoRepository;
import ao.allon.kubata.core.repository.ModuloSistemaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Optional;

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
 *       com estado {@code INACTIVO} ou {@code ERRO} está desativado. Um módulo
 *       sem registo é considerado ativo (instalação por omissão).</li>
 *   <li>Licença por edição do produto ({@code adm_licenca} + {@code adm_modulos_ativos}):
 *       a edição ativa (Starter / POS / Professional) determina se o módulo está
 *       licenciado. Se não existir flag de licença para o módulo, é considerado
 *       ativo (retrocompatível).</li>
 * </ol>
 */
@Service
public class ModuloLicencaService {

    private final ModuloSistemaRepository moduloSistemaRepository;
    private final LicencaEdicaoRepository licencaEdicaoRepository;
    private final ModuloAtivoRepository moduloAtivoRepository;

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
            return true;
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
     * Avalia a flag de licença do módulo para a edição ativa. Na ausência de
     * registo de licença, o módulo é considerado ativo. Se a licença ativa estiver
     * expirada, o módulo é considerado não licenciado.
     */
    private boolean licenciadoNaEdicaoAtiva(String codigoModulo) {
        return licencaEdicaoRepository.findFirstByAtivaTrueOrderByIdAsc()
                .map(licenca -> {
                    if (licenca.getValidade() != null && licenca.getValidade().isBefore(LocalDate.now())) {
                        return false;
                    }
                    return moduloAtivoRepository
                            .findByEdicaoAndCodigoModuloIgnoreCase(licenca.getEdicao(), codigoModulo)
                            .map(moduloAtivo -> Boolean.TRUE.equals(moduloAtivo.getAtivo()))
                            .orElse(true);
                })
                .orElse(true);
    }
}
