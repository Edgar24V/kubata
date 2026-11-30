package ao.allon.kubata.core.ui.login;

import org.kordamp.ikonli.feather.Feather;

import java.util.Locale;

/**
 * Configuração de template para o ecrã de autenticação partilhado ({@link KubataLoginView}).
 * Permite personalizar identidade visual, textos, contactos de suporte e funcionalidades
 * activas sem duplicar código de UI entre módulos.
 */
public record LoginViewConfig(
        String applicationCode,
        String windowTitle,
        String productSubtitle,
        String description,
        String formSubtitle,
        String loginButtonText,
        String versionLabel,
        String preferenceNode,
        Feather brandingIcon,
        Copy copy,
        Features features
) {
    /**
     * Construtor retrocompatível com 10 argumentos (usa {@link Features#defaults()}).
     */
    public LoginViewConfig(
            String applicationCode,
            String windowTitle,
            String productSubtitle,
            String description,
            String formSubtitle,
            String loginButtonText,
            String versionLabel,
            String preferenceNode,
            Feather brandingIcon,
            Copy copy
    ) {
        this(
                applicationCode,
                windowTitle,
                productSubtitle,
                description,
                formSubtitle,
                loginButtonText,
                versionLabel,
                preferenceNode,
                brandingIcon,
                copy == null ? Copy.defaults() : copy,
                Features.defaults()
        );
    }

    public LoginViewConfig {
        copy = copy == null ? Copy.defaults() : copy;
        features = features == null ? Features.defaults() : features;
        brandingIcon = brandingIcon == null ? Feather.SHIELD : brandingIcon;
    }

    /**
     * Funcionalidades e opções visuais configuráveis no template de login.
     */
    public record Features(
            boolean showBrandingPane,
            boolean showSecurityCard,
            boolean showStatusChip,
            boolean showRememberEmail,
            boolean showRecoverAccess,
            boolean showSecurityHelp,
            boolean showThemeToggle,
            boolean showEnvironmentBadge,
            String environmentLabel,
            String supportContact,
            String accentStyleClass
    ) {
        public static Features defaults() {
            return new Features(
                    true,
                    true,
                    true,
                    true,
                    true,
                    true,
                    true,
                    true,
                    "",
                    "",
                    ""
            );
        }

        public Features withShowBrandingPane(boolean show) {
            return new Features(show, showSecurityCard, showStatusChip, showRememberEmail,
                    showRecoverAccess, showSecurityHelp, showThemeToggle, showEnvironmentBadge,
                    environmentLabel, supportContact, accentStyleClass);
        }

        public Features withShowThemeToggle(boolean show) {
            return new Features(showBrandingPane, showSecurityCard, showStatusChip, showRememberEmail,
                    showRecoverAccess, showSecurityHelp, show, showEnvironmentBadge,
                    environmentLabel, supportContact, accentStyleClass);
        }

        public Features withEnvironmentLabel(String label) {
            return new Features(showBrandingPane, showSecurityCard, showStatusChip, showRememberEmail,
                    showRecoverAccess, showSecurityHelp, showThemeToggle, showEnvironmentBadge,
                    label == null ? "" : label, supportContact, accentStyleClass);
        }

        public Features withSupportContact(String contact) {
            return new Features(showBrandingPane, showSecurityCard, showStatusChip, showRememberEmail,
                    showRecoverAccess, showSecurityHelp, showThemeToggle, showEnvironmentBadge,
                    environmentLabel, contact == null ? "" : contact, accentStyleClass);
        }

        public Features withAccentStyleClass(String styleClass) {
            return new Features(showBrandingPane, showSecurityCard, showStatusChip, showRememberEmail,
                    showRecoverAccess, showSecurityHelp, showThemeToggle, showEnvironmentBadge,
                    environmentLabel, supportContact, styleClass == null ? "" : styleClass);
        }
    }

    /**
     * Textos apresentados pelo ecrã. Vive aqui para que a view não contenha
     * literais e para que uma aplicação possa reescrever a sua própria redacção.
     */
    public record Copy(
            String windowSubtitle,
            String wordmark,
            String securityCardTitle,
            String securityCardText,
            String formTitle,
            String helpLabel,
            String emailLabel,
            String emailPrompt,
            String emailSavedHint,
            String passwordLabel,
            String passwordPrompt,
            String showPasswordLabel,
            String hidePasswordLabel,
            String mfaLabel,
            String mfaHintTotp,
            String mfaHintRecovery,
            String mfaPromptTotp,
            String mfaPromptRecovery,
            String recoveryModeLinkLabel,
            String totpModeLinkLabel,
            String rememberEmailLabel,
            String recoverAccessLabel,
            String footerNote,
            String statusChip,
            String maintenanceNotice
    ) {
        public static Copy defaults() {
            return new Copy(
                    "Acesso seguro",
                    "KUBATA",
                    "Camada de segurança",
                    "Bloqueio automático, expiração de credenciais, MFA "
                            + "e auditoria administrativa.",
                    "Iniciar sessão",
                    "Ajuda",
                    "Email",
                    "nome@empresa.ao",
                    "guardado neste computador",
                    "Palavra-passe",
                    "Introduza a sua palavra-passe",
                    "Mostrar",
                    "Ocultar",
                    "Código MFA",
                    "6 dígitos quando o MFA estiver activo",
                    "Código de recuperação de uso único",
                    "Código de 6 dígitos",
                    "ABCD-EFGH-JKLM",
                    "Usar código de recuperação",
                    "Usar código MFA",
                    "Lembrar email",
                    "Recuperar acesso",
                    "Nunca partilhe a sua palavra-passe ou código MFA.",
                    "Autenticação protegida • MFA disponível • "
                            + "credenciais temporárias exigem troca",
                    "O sistema está temporariamente em manutenção."
            );
        }
    }

    public LoginViewConfig withFeatures(Features newFeatures) {
        return new LoginViewConfig(applicationCode, windowTitle, productSubtitle, description,
                formSubtitle, loginButtonText, versionLabel, preferenceNode, brandingIcon,
                copy, newFeatures);
    }

    public LoginViewConfig withCopy(Copy newCopy) {
        return new LoginViewConfig(applicationCode, windowTitle, productSubtitle, description,
                formSubtitle, loginButtonText, versionLabel, preferenceNode, brandingIcon,
                newCopy, features);
    }

    public LoginViewConfig withEnvironment(String environmentLabel) {
        return withFeatures(features.withEnvironmentLabel(environmentLabel));
    }

    public LoginViewConfig withSupportContact(String supportContact) {
        return withFeatures(features.withSupportContact(supportContact));
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private String applicationCode = "KUBATA";
        private String windowTitle = "KUBATA ERP";
        private String productSubtitle = "Plataforma Empresarial";
        private String description = "Gestão empresarial integrada com segurança centralizada.";
        private String formSubtitle = "Introduza as suas credenciais para continuar.";
        private String loginButtonText = "ENTRAR NO KUBATA";
        private String versionLabel = "KUBATA • v2.0.0";
        private String preferenceNode = "ao.allon.kubata.login";
        private Feather brandingIcon = Feather.SHIELD;
        private Copy copy = Copy.defaults();
        private Features features = Features.defaults();

        public Builder applicationCode(String applicationCode) {
            this.applicationCode = applicationCode;
            return this;
        }

        public Builder windowTitle(String windowTitle) {
            this.windowTitle = windowTitle;
            return this;
        }

        public Builder productSubtitle(String productSubtitle) {
            this.productSubtitle = productSubtitle;
            return this;
        }

        public Builder description(String description) {
            this.description = description;
            return this;
        }

        public Builder formSubtitle(String formSubtitle) {
            this.formSubtitle = formSubtitle;
            return this;
        }

        public Builder loginButtonText(String loginButtonText) {
            this.loginButtonText = loginButtonText;
            return this;
        }

        public Builder versionLabel(String versionLabel) {
            this.versionLabel = versionLabel;
            return this;
        }

        public Builder preferenceNode(String preferenceNode) {
            this.preferenceNode = preferenceNode;
            return this;
        }

        public Builder brandingIcon(Feather brandingIcon) {
            this.brandingIcon = brandingIcon;
            return this;
        }

        public Builder copy(Copy copy) {
            this.copy = copy;
            return this;
        }

        public Builder features(Features features) {
            this.features = features;
            return this;
        }

        public LoginViewConfig build() {
            return new LoginViewConfig(
                    applicationCode, windowTitle, productSubtitle, description,
                    formSubtitle, loginButtonText, versionLabel, preferenceNode,
                    brandingIcon, copy, features
            );
        }
    }

    public static LoginViewConfig administrator() {
        return new LoginViewConfig(
                "ADMINISTRATOR",
                "KUBATA Administrator",
                "Administrator",
                "Gestão centralizada de utilizadores, segurança, configuração e operação empresarial.",
                "Aceda à consola administrativa do Kubata.",
                "ENTRAR NO KUBATA",
                "KUBATA Administrator • v2.0.0",
                "ao.allon.kubata.admin.login",
                Feather.SHIELD,
                Copy.defaults(),
                Features.defaults()
        );
    }

    public static LoginViewConfig faturacao() {
        return new LoginViewConfig(
                "FATURACAO",
                "KUBATA Faturação",
                "Faturação",
                "Faturação, stock, clientes e operação comercial com as mesmas regras de acesso do Administrator.",
                "Aceda ao módulo de faturação do Kubata.",
                "ENTRAR NA FATURAÇÃO",
                "KUBATA Faturação • v1.0.0",
                "ao.allon.kubata.faturacao.login",
                Feather.FILE_TEXT,
                Copy.defaults(),
                Features.defaults()
        );
    }

    public static LoginViewConfig rh() {
        return new LoginViewConfig(
                "RH",
                "KUBATA Recursos Humanos",
                "Recursos Humanos",
                "Colaboradores, assiduidade e férias com utilizadores e permissões definidos no Administrator.",
                "Aceda ao módulo de recursos humanos do Kubata.",
                "ENTRAR NO RH",
                "KUBATA RH • v1.0.0",
                "ao.allon.kubata.rh.login",
                Feather.USERS,
                Copy.defaults(),
                Features.defaults()
        );
    }

    public static LoginViewConfig vendas() {
        return new LoginViewConfig(
                "VENDAS",
                "KUBATA Vendas",
                "Vendas & CRM",
                "Clientes, cotações, encomendas e operação comercial integrada.",
                "Aceda ao módulo de vendas do Kubata.",
                "ENTRAR EM VENDAS",
                "KUBATA Vendas • v1.0.0",
                "ao.allon.kubata.vendas.login",
                Feather.TRENDING_UP,
                Copy.defaults(),
                Features.defaults()
        );
    }

    public static LoginViewConfig compras() {
        return new LoginViewConfig(
                "COMPRAS",
                "KUBATA Compras",
                "Compras & Fornecedores",
                "Fornecedores, requisições e ordens de compra centralizadas.",
                "Aceda ao módulo de compras do Kubata.",
                "ENTRAR EM COMPRAS",
                "KUBATA Compras • v1.0.0",
                "ao.allon.kubata.compras.login",
                Feather.SHOPPING_BAG,
                Copy.defaults(),
                Features.defaults()
        );
    }

    public static LoginViewConfig inventario() {
        return new LoginViewConfig(
                "INVENTARIO",
                "KUBATA Inventário",
                "Inventário & Armazéns",
                "Produtos, armazéns, lotes e movimentação de stock em tempo real.",
                "Aceda ao módulo de inventário do Kubata.",
                "ENTRAR NO INVENTÁRIO",
                "KUBATA Inventário • v1.0.0",
                "ao.allon.kubata.inventario.login",
                Feather.PACKAGE,
                Copy.defaults(),
                Features.defaults()
        );
    }

    public static LoginViewConfig contabilidade() {
        return new LoginViewConfig(
                "CONTABILIDADE",
                "KUBATA Contabilidade",
                "Contabilidade",
                "Plano de contas, lançamentos contabilísticos e exercícios fiscais.",
                "Aceda ao módulo de contabilidade do Kubata.",
                "ENTRAR NA CONTABILIDADE",
                "KUBATA Contabilidade • v1.0.0",
                "ao.allon.kubata.contabilidade.login",
                Feather.BOOK_OPEN,
                Copy.defaults(),
                Features.defaults()
        );
    }

    public static LoginViewConfig financeiro() {
        return new LoginViewConfig(
                "FINANCEIRO",
                "KUBATA Financeiro",
                "Tesouraria & Finanças",
                "Caixas, contas bancárias, fluxos financeiros e conciliações.",
                "Aceda ao módulo financeiro do Kubata.",
                "ENTRAR NO FINANCEIRO",
                "KUBATA Financeiro • v1.0.0",
                "ao.allon.kubata.financeiro.login",
                Feather.DOLLAR_SIGN,
                Copy.defaults(),
                Features.defaults()
        );
    }

    public static LoginViewConfig fiscal() {
        return new LoginViewConfig(
                "FISCAL",
                "KUBATA Fiscal",
                "Conformidade Fiscal",
                "Parâmetros fiscais, SAF-T (AO) e conformidade regulatória AGT.",
                "Aceda ao módulo fiscal do Kubata.",
                "ENTRAR NO FISCAL",
                "KUBATA Fiscal • v1.0.0",
                "ao.allon.kubata.fiscal.login",
                Feather.CHECK_SQUARE,
                Copy.defaults(),
                Features.defaults()
        );
    }

    public static LoginViewConfig forModule(String applicationCode) {
        if (applicationCode == null || applicationCode.isBlank()) {
            return administrator();
        }
        return switch (applicationCode.trim().toUpperCase(Locale.ROOT)) {
            case "ADMINISTRATOR", "ADMIN" -> administrator();
            case "FATURACAO" -> faturacao();
            case "RH" -> rh();
            case "VENDAS" -> vendas();
            case "COMPRAS" -> compras();
            case "INVENTARIO" -> inventario();
            case "CONTABILIDADE" -> contabilidade();
            case "FINANCEIRO" -> financeiro();
            case "FISCAL" -> fiscal();
            default -> builder()
                    .applicationCode(applicationCode.trim().toUpperCase(Locale.ROOT))
                    .windowTitle("KUBATA " + applicationCode.trim())
                    .productSubtitle(applicationCode.trim())
                    .preferenceNode("ao.allon.kubata." + applicationCode.trim().toLowerCase(Locale.ROOT) + ".login")
                    .build();
        };
    }
}
