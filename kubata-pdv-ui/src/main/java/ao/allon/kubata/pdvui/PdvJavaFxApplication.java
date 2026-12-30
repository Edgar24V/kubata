package ao.allon.kubata.pdvui;

import ao.allon.kubata.core.domain.User;
import ao.allon.kubata.core.license.AntiRollbackRelogio;
import ao.allon.kubata.core.license.ModuloLicencaService;
import ao.allon.kubata.core.service.AuthService;
import ao.allon.kubata.core.service.MaintenanceModeService;
import ao.allon.kubata.core.service.PasswordChangeService;
import ao.allon.kubata.core.ui.login.KubataLoginView;
import ao.allon.kubata.core.ui.login.LoginViewConfig;
import ao.allon.kubata.faturacao.service.SessionManager;
import ao.allon.kubata.pdvui.controller.PdvFrenteCaixaController;
import ao.allon.kubata.pdvui.ui.modal.PdvModalManager;
import ao.allon.kubata.pdvui.ui.util.PdvThemeManager;
import ao.allon.kubata.pdvui.view.PdvFrenteCaixaView;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Dimension2D;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.stage.Screen;
import javafx.stage.Stage;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Aplicação JavaFX do terminal PDV: janela sem bordas com o mesmo estilo visual
 * (login, barra de título, modais e tema verde) do Kubata Administrator.
 */
public class PdvJavaFxApplication extends Application {

    private ConfigurableApplicationContext context;
    private Stage stage;
    private User loggedUser;

    @Override
    public void init() {
        context = new SpringApplicationBuilder(KubataPdvApplication.class)
                .headless(false)
                .run(getParameters().getRaw().toArray(new String[0]));
    }

    @Override
    public void start(Stage primaryStage) {
        this.stage = primaryStage;
        ao.allon.kubata.core.ui.util.KubataBrand.applyWindowIcons(stage);
        PdvThemeManager.setupCustomTitleBar(stage);
        stage.setTitle("Kubata PDV");
        switchToLogin();
        stage.show();
    }

    public void switchToLogin() {
        stage.setResizable(true);
        stage.setMaximized(false);
        stage.setMinWidth(420);
        stage.setMinHeight(380);

        KubataLoginView loginView = new KubataLoginView(
                LoginViewConfig.forModule("vendas")
                        .withCopy(LoginViewConfig.Copy.defaults())
                        .withEnvironment("PDV"),
                context.getBean(AuthService.class),
                context.getBean(PasswordChangeService.class),
                context.getBean(MaintenanceModeService.class),
                this::handleLoginSuccess);

        Dimension2D size = KubataLoginView.recommendedSceneSize();
        Scene scene = new Scene(loginView.createView(stage), size.getWidth(), size.getHeight());
        scene.setFill(Color.TRANSPARENT);
        PdvThemeManager.applyLoginTheme(scene);

        stage.setScene(scene);
        stage.setTitle("Kubata PDV — Acesso");
        stage.centerOnScreen();
    }

    private void handleLoginSuccess(User user) {
        SessionManager sessionManager = context.getBean(SessionManager.class);
        sessionManager.login(user);

        boolean admin = user != null && user.getRole() == ao.allon.kubata.core.domain.Role.ADMIN;
        if (!admin && !sessionManager.hasAccess("PDV", "Abrir")) {
            new Alert(Alert.AlertType.WARNING,
                    "O utilizador não tem permissão para abrir o PDV (PDV_ABRIR_CAIXA).")
                    .showAndWait();
            switchToLogin();
            return;
        }

        AntiRollbackRelogio antiRollback = context.getBean(AntiRollbackRelogio.class);
        AntiRollbackRelogio.Resultado relogio = antiRollback.verificarERegistar(java.time.LocalDate.now());
        if (relogio.relogioRecuado()) {
            new Alert(Alert.AlertType.WARNING,
                    relogio.mensagem() + "\nVerifique a data e hora do sistema para continuar.")
                    .showAndWait();
            sessionManager.logout();
            switchToLogin();
            return;
        }

        ModuloLicencaService licencaService = context.getBean(ModuloLicencaService.class);
        if (!licencaService.isAtivo("POS") || !licencaService.isAtivo("VENDAS")) {
            new Alert(Alert.AlertType.WARNING,
                    "Esta instalação não está licenciada para o módulo PDV / Vendas.\n"
                            + "Solicite ao fornecedor do Kubata a activação da edição POS ou Professional.")
                    .showAndWait();
            sessionManager.logout();
            switchToLogin();
            return;
        }

        this.loggedUser = user;
        switchToMain();
    }

    private void switchToMain() {
        PdvFrenteCaixaController controller = context.getBean(PdvFrenteCaixaController.class);
        PdvModalManager modalManager = context.getBean(PdvModalManager.class);

        PdvFrenteCaixaView view = new PdvFrenteCaixaView(
                controller,
                modalManager,
                stage,
                this::logoutToLogin,
                this::closeApplication
        );

        StackPane root = new StackPane(view.createView());
        modalManager.setRoot(root);

        Rectangle2D bounds = Screen.getPrimary().getVisualBounds();
        Scene scene = new Scene(root, Math.min(1360, bounds.getWidth()), Math.min(820, bounds.getHeight()));
        scene.setFill(Color.WHITE);
        PdvThemeManager.applyTheme(scene);

        String edicaoNome = "Não licenciada";
        try {
            ModuloLicencaService licencaService = context.getBean(ModuloLicencaService.class);
            edicaoNome = ao.allon.kubata.core.license.LicencaEdicaoService.nomeAmigavelEdicao(
                    licencaService.edicaoAtiva().orElse(null));
        } catch (Exception ignore) {
            // Não bloquear abertura caso o bean não esteja disponível
        }
        stage.setScene(scene);
        stage.setTitle("Kubata PDV — Frente de Loja (" + edicaoNome + ")");
        stage.setMinWidth(800);
        stage.setMinHeight(480);
        stage.centerOnScreen();
        Platform.runLater(view::inicializar);
    }

    private void logoutToLogin() {
        try {
            if (loggedUser != null) {
                context.getBean(AuthService.class).logout(loggedUser, "127.0.0.1");
                context.getBean(SessionManager.class).logout();
                loggedUser = null;
            }
        } catch (Exception ignore) {
            // Não bloquear saída para o ecrã de login
        }
        switchToLogin();
    }

    private void closeApplication() {
        try {
            if (loggedUser != null) {
                context.getBean(AuthService.class).logout(loggedUser, "127.0.0.1");
                context.getBean(SessionManager.class).logout();
            }
        } catch (Exception ignore) {
            // Não bloquear fecho da janela
        }
        stage.close();
    }

    @Override
    public void stop() {
        if (context != null) {
            context.close();
        }
        Platform.exit();
    }
}
