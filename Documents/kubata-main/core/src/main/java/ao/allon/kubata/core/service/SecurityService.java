package ao.allon.kubata.core.service;

import ao.allon.kubata.core.domain.*;
import ao.allon.kubata.core.license.ModuloLicencaService;
import ao.allon.kubata.core.repository.UserAccessPermissionRepository;
import ao.allon.kubata.core.security.ModuleAccessRules;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class SecurityService {

    private final UserAccessPermissionRepository permissionRepository;
    private final UserSecurityProfileService userSecurityProfileService;

    @Autowired(required = false)
    private ModuloLicencaService moduloLicencaService;

    public SecurityService(UserAccessPermissionRepository permissionRepository,
                           UserSecurityProfileService userSecurityProfileService) {
        this.permissionRepository = permissionRepository;
        this.userSecurityProfileService = userSecurityProfileService;
    }

    /** Permite configurar opcionalmente o serviço de licenciamento (ex.: testes). */
    public void setModuloLicencaService(ModuloLicencaService moduloLicencaService) {
        this.moduloLicencaService = moduloLicencaService;
    }

    /**
     * Verifica se o módulo está licenciado na edição activa.
     * Módulos de sistema (ex.: {@code ADMINISTRATOR}) ficam sempre disponíveis
     * para que o administrador possa gerir licenças, utilizadores e perfis.
     */
    private boolean isModuloLicenciado(String modulo) {
        if (moduloLicencaService == null) {
            return true;
        }
        String licenseCode = ModuleAccessRules.toLicenseModuleCode(modulo);
        if (licenseCode == null) {
            return true;
        }
        return moduloLicencaService.isAtivo(licenseCode);
    }

    /** Perfis do utilizador, mesmo quando a instância recebida está desanexada. */
    private List<PerfilAcesso> perfisDe(User user) {
        return userSecurityProfileService.perfisDe(user);
    }

    /**
     * Verifica se um utilizador tem permissão para uma determinada operação num recurso/módulo.
     * 
     * @param user O utilizador a verificar
     * @param modulo O módulo (ex: FATURACAO, CLIENTES)
     * @param operacao A operação (ex: VER, CRIAR, EDITAR, REMOVER)
     * @return true se tiver permissão ou for ADMIN
     */
    @Transactional(readOnly = true)
    public boolean hasPermission(User user, String modulo, String operacao) {
        if (user == null || modulo == null || modulo.isBlank()) return false;

        // Bloqueia módulos não licenciados na edição activa (mesmo para ADMIN).
        if (!isModuloLicenciado(modulo)) {
            return false;
        }

        // O perfil individual funciona como uma restrição adicional ao RBAC.
        if (!userSecurityProfileService.isModuleAllowed(user, modulo)) {
            return false;
        }

        // Superadmin ou ADMIN têm acesso total no RBAC, mas continuam sujeitos
        // às restrições explícitas do perfil de segurança individual.
        if (user.isSuperadmin() || user.getRole() == Role.ADMIN) {
            return true;
        }

        // 1. Verifica permissões legadas (diretas no usuário)
        List<UserAccessPermission> directPerms = permissionRepository.findByUser(user);
        boolean hasDirect = directPerms.stream()
                .anyMatch(permission -> permission != null
                        && ModuleAccessRules.moduleMatches(permission.getModulo(), modulo)
                        && ModuleAccessRules.operationMatches(permission.getOpcao(), operacao));
        if (hasDirect) return true;

        // 2. Verifica permissões via Perfis (RBAC)
        return perfisDe(user).stream()
            .filter(PerfilAcesso::getActivo)
            .filter(perfil -> perfil.getPermissoes() != null)
            .flatMap(perfil -> perfil.getPermissoes().stream())
            .anyMatch(permission ->
                ModuleAccessRules.moduleMatches(permission.getModulo(), modulo) &&
                permission.getRecurso() != null &&
                (permission.getRecurso().equalsIgnoreCase(modulo) || permission.getRecurso().equalsIgnoreCase("TODOS")) &&
                permission.getOperacao() != null &&
                ModuleAccessRules.operationMatches(permission.getOperacao().name(), operacao) &&
                Boolean.TRUE.equals(permission.getPermitido())
            );
    }

    /**
     * Versão sobrecarregada para aceitar o enum Operacao.
     */
    @Transactional(readOnly = true)
    public boolean hasPermission(User user, String modulo, String recurso, PermissaoPerfil.Operacao operacao) {
        if (user == null || modulo == null || modulo.isBlank()
                || recurso == null || recurso.isBlank() || operacao == null) return false;
        if (!isModuloLicenciado(modulo)) return false;
        if (!userSecurityProfileService.isModuleAllowed(user, modulo)) return false;
        if (user.isSuperadmin() || user.getRole() == Role.ADMIN) return true;

        boolean hasDirect = permissionRepository.findByUser(user).stream()
                .anyMatch(permission -> permission != null
                        && ModuleAccessRules.moduleMatches(permission.getModulo(), modulo)
                        && ModuleAccessRules.operationMatches(permission.getOpcao(), operacao.name()));
        if (hasDirect) return true;

        return perfisDe(user).stream()
                .filter(PerfilAcesso::getActivo)
                .filter(perfil -> perfil.getPermissoes() != null)
                .flatMap(perfil -> perfil.getPermissoes().stream())
                .anyMatch(permission -> permission.getModulo() != null
                        && ModuleAccessRules.moduleMatches(permission.getModulo(), modulo)
                        && permission.getRecurso() != null
                        && (permission.getRecurso().equalsIgnoreCase(recurso)
                            || permission.getRecurso().equalsIgnoreCase("TODOS"))
                        && permission.getOperacao() == operacao
                        && Boolean.TRUE.equals(permission.getPermitido()));
    }

    /**
     * Obtém o valor de restrição (context filter) para um determinado recurso.
     * Ex: getRestrictionValue(user, "FATURACAO", "FATURAS", "SERIE")
     */
    @Transactional(readOnly = true)
    public String getRestrictionValue(User user, String modulo, String recurso) {
        if (user == null || user.isSuperadmin() || user.getRole() == Role.ADMIN) return null;

        return perfisDe(user).stream()
            .filter(PerfilAcesso::getActivo)
            .flatMap(p -> p.getPermissoes().stream())
            .filter(pm -> ModuleAccessRules.moduleMatches(pm.getModulo(), modulo) &&
                          pm.getRecurso().equalsIgnoreCase(recurso) &&
                          pm.getValorRestricao() != null)
            .map(PermissaoPerfil::getValorRestricao)
            .findFirst()
            .orElse(null);
    }

    /**
     * Verifica se o utilizador tem acesso a pelo menos uma operação no módulo.
     */
    @Transactional(readOnly = true)
    public boolean hasModuleAccess(User user, String modulo) {
        if (user == null || modulo == null || modulo.isBlank()) return false;
        if (!isModuloLicenciado(modulo)) return false;
        if (!userSecurityProfileService.isModuleAllowed(user, modulo)) return false;
        if (user.isSuperadmin() || user.getRole() == Role.ADMIN) return true;

        // Verifica permissões legadas
        List<UserAccessPermission> perms = permissionRepository.findByUser(user);
        if (perms.stream().anyMatch(permission -> permission != null
                && ModuleAccessRules.moduleMatches(permission.getModulo(), modulo))) return true;

        // Verifica nos perfis
        return perfisDe(user).stream()
            .filter(PerfilAcesso::getActivo)
            .flatMap(p -> p.getPermissoes().stream())
            .anyMatch(pm -> ModuleAccessRules.moduleMatches(pm.getModulo(), modulo)
                    && Boolean.TRUE.equals(pm.getPermitido()));
    }
}
