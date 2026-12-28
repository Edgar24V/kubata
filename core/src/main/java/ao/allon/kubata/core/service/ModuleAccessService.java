package ao.allon.kubata.core.service;

import ao.allon.kubata.core.domain.ModuloSistema;
import ao.allon.kubata.core.domain.User;
import ao.allon.kubata.core.exception.AuthenticationException;
import ao.allon.kubata.core.repository.ModuloSistemaRepository;
import ao.allon.kubata.core.security.PermissionCatalog;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class ModuleAccessService {

    private final ModuloSistemaRepository moduloSistemaRepository;
    private final SecurityService securityService;

    public ModuleAccessService(
            ModuloSistemaRepository moduloSistemaRepository,
            SecurityService securityService
    ) {
        this.moduloSistemaRepository = moduloSistemaRepository;
        this.securityService = securityService;
    }

    @Transactional(readOnly = true)
    public boolean isCatalogEnabled(String catalogOrApplicationCode) {
        String catalogCode = PermissionCatalog.catalogCodeForApplication(catalogOrApplicationCode);
        if (catalogCode == null || catalogCode.isBlank()) {
            return true;
        }

        String permissionModule = PermissionCatalog.permissionModuleForApplication(catalogOrApplicationCode);
        for (String candidate : PermissionCatalog.catalogCodesForPermission(
                permissionModule == null ? catalogCode : permissionModule)) {
            Optional<ModuloSistema> registered = moduloSistemaRepository.findByCodigoIgnoreCase(candidate);
            if (registered.isEmpty()) {
                String mappedPermission = PermissionCatalog.permissionModuleForCatalog(candidate);
                if (mappedPermission != null && !mappedPermission.equalsIgnoreCase(candidate)) {
                    registered = moduloSistemaRepository.findByCodigoIgnoreCase(mappedPermission);
                }
            }
            if (registered.isPresent()) {
                ModuloSistema.EstadoModulo estado = registered.get().getEstado();
                if (estado == ModuloSistema.EstadoModulo.INACTIVO
                        || estado == ModuloSistema.EstadoModulo.ERRO) {
                    return false;
                }
            }
        }

        return true;
    }

    @Transactional(readOnly = true)
    public boolean canEnterApplication(User user, String applicationCode) {
        if (user == null || applicationCode == null || applicationCode.isBlank()) {
            return false;
        }
        if (!isCatalogEnabled(applicationCode)) {
            return false;
        }
        return PermissionCatalog.entryModulesForApplication(applicationCode).stream()
                .anyMatch(module -> securityService.hasModuleAccess(user, module));
    }

    @Transactional(readOnly = true, noRollbackFor = AuthenticationException.class)
    public void assertCanEnterApplication(User user, String applicationCode) {
        if (!isCatalogEnabled(applicationCode)) {
            throw new AuthenticationException(
                    "O módulo \"" + applicationCode + "\" está desactivado ou não está incluído na edição activa.\n\n"
                            + "Como resolver:\n"
                            + "1. Abra o Kubata Administrator.\n"
                            + "2. Aceda a Segurança → Licenças (ou Início → Aplicação → Licenciamento).\n"
                            + "3. Active uma licença válida (.lic / KB2) cuja edição inclua este módulo e clique em «Sincronizar módulos»."
            );
        }
        if (!canEnterApplication(user, applicationCode)) {
            throw new AuthenticationException(
                    "Não tem permissão ou licença activa para aceder ao módulo \"" + applicationCode + "\".\n\n"
                            + "Como resolver:\n"
                            + "1. Verifique no Kubata Administrator (Segurança → Licenças) se a edição activa inclui este módulo.\n"
                            + "2. Em Segurança → Perfis / Utilizadores, confirme que a sua conta tem acesso ao módulo."
            );
        }
    }

    @Transactional(readOnly = true)
    public boolean isPermissionModuleEnabled(String permissionModule) {
        String catalogCode = PermissionCatalog.catalogCodeForApplication(permissionModule);
        return isCatalogEnabled(catalogCode == null ? permissionModule : catalogCode);
    }
}
