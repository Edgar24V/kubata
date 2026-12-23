package ao.allon.kubata.core.license;

import ao.allon.kubata.core.domain.ModuloSistema;
import ao.allon.kubata.core.repository.ModuloSistemaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ponto único de verificação de licenciamento modular.
 *
 * <p>Os listeners de integração automática consultam este serviço antes de
 * executar qualquer efeito colateral. Assim, é possível ativar ou desativar um
 * módulo (e todos os listeners que dele dependem) através da licença/estado
 * registado na tabela {@code adm_modulo_sistema}, sem alterar o código.</p>
 *
 * <p>Um módulo sem registo administrativo é considerado ativo (comportamento
 * de instalação por omissão); apenas os estados {@code INACTIVO} e
 * {@code ERRO} desativam o módulo.</p>
 */
@Service
public class ModuloLicencaService {

    private final ModuloSistemaRepository moduloSistemaRepository;

    public ModuloLicencaService(ModuloSistemaRepository moduloSistemaRepository) {
        this.moduloSistemaRepository = moduloSistemaRepository;
    }

    /**
     * @param codigoModulo código do módulo (ex.: STOCK, BILLING, HR, POS)
     * @return {@code true} se o módulo estiver licenciado e ativo
     */
    @Transactional(readOnly = true)
    public boolean isAtivo(String codigoModulo) {
        if (codigoModulo == null || codigoModulo.isBlank()) {
            return true;
        }
        return moduloSistemaRepository.findByCodigoIgnoreCase(codigoModulo)
                .map(modulo -> modulo.getEstado() != ModuloSistema.EstadoModulo.INACTIVO
                        && modulo.getEstado() != ModuloSistema.EstadoModulo.ERRO)
                .orElse(true);
    }
}
