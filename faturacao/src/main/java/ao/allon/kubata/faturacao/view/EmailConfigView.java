package ao.allon.kubata.faturacao.view;

import ao.allon.kubata.faturacao.domain.EmailSettings;
import ao.allon.kubata.faturacao.service.EmailSettingsService;
import ao.allon.kubata.faturacao.ui.util.AlertUtils;
import ao.allon.kubata.faturacao.ui.util.IconUtils;
import ao.allon.kubata.faturacao.ui.util.TileFactory;
import atlantafx.base.theme.Styles;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;

public class EmailConfigView extends VBox {

    private final EmailSettingsService emailSettingsService;
    private EmailSettings currentSettings;

    private TextField txtHost;
    private TextField txtPort;
    private TextField txtUsername;
    private PasswordField txtPassword;
    private TextField txtPasswordVisible;
    private CheckBox chkAuth;
    private CheckBox chkStarttls;

    public EmailConfigView(EmailSettingsService emailSettingsService) {
        this.emailSettingsService = emailSettingsService;

        setSpacing(0);
        setPadding(new Insets(0));
        buildUI();
        loadData();
    }

    private void buildUI() {
        VBox content = new VBox(18);
        content.setPadding(new Insets(20, 24, 24, 24));
        content.setMaxWidth(900);

        // Cabeçalho da secção
        HBox header = new HBox(12);
        header.setAlignment(Pos.CENTER_LEFT);
        VBox headerText = new VBox(2);
        Label title = new Label("Configuração de Email (SMTP)");
        title.getStyleClass().add(Styles.TITLE_3);
        Label subtitle = new Label("Servidor utilizado para enviar faturas, recibos e notificações aos clientes.");
        subtitle.getStyleClass().add(Styles.TEXT_MUTED);
        subtitle.setWrapText(true);
        headerText.getChildren().addAll(title, subtitle);
        HBox.setHgrow(headerText, Priority.ALWAYS);

        header.getChildren().addAll(IconUtils.icon(Feather.MAIL, IconUtils.SIZE_LARGE), headerText);

        // Card 1: Servidor SMTP
        VBox serverCard = createSectionCard();
        txtHost = new TextField();
        txtHost.setPromptText("ex: smtp.gmail.com");

        txtPort = new TextField();
        txtPort.setPromptText("587");
        txtPort.setMaxWidth(140);

        txtUsername = new TextField();
        txtUsername.setPromptText("faturacao@empresa.ao");

        txtPassword = new PasswordField();
        txtPassword.setPromptText("Palavra-passe ou senha de aplicação");
        txtPasswordVisible = new TextField();
        txtPasswordVisible.setPromptText("Palavra-passe ou senha de aplicação");
        txtPasswordVisible.setVisible(false);
        txtPasswordVisible.setManaged(false);
        txtPasswordVisible.textProperty().bindBidirectional(txtPassword.textProperty());

        ToggleButton btnTogglePwd = new ToggleButton("", new FontIcon(Feather.EYE));
        btnTogglePwd.getStyleClass().addAll(Styles.BUTTON_ICON, Styles.BUTTON_OUTLINED);
        btnTogglePwd.setTooltip(new Tooltip("Mostrar/ocultar palavra-passe"));
        btnTogglePwd.selectedProperty().addListener((obs, was, show) -> {
            btnTogglePwd.setGraphic(new FontIcon(show ? Feather.EYE_OFF : Feather.EYE));
            txtPassword.setVisible(!show);
            txtPassword.setManaged(!show);
            txtPasswordVisible.setVisible(show);
            txtPasswordVisible.setManaged(show);
        });

        HBox pwdRow = new HBox(8, txtPassword, txtPasswordVisible, btnTogglePwd);
        pwdRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(txtPassword, Priority.ALWAYS);
        HBox.setHgrow(txtPasswordVisible, Priority.ALWAYS);

        GridPane grid = new GridPane();
        grid.setHgap(16);
        grid.setVgap(14);
        ColumnConstraints col1 = new ColumnConstraints();
        col1.setPercentWidth(68);
        col1.setHgrow(Priority.ALWAYS);
        ColumnConstraints col2 = new ColumnConstraints();
        col2.setPercentWidth(32);
        col2.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().addAll(col1, col2);

        grid.add(TileFactory.createFormField("Host SMTP", "Endereço do servidor de saída", txtHost), 0, 0);
        grid.add(TileFactory.createFormField("Porta", "Ex.: 587 (TLS) ou 465 (SSL)", txtPort), 1, 0);
        grid.add(TileFactory.createFormField("Utilizador / Email", "Conta remetente autenticada", txtUsername), 0, 1);
        grid.add(TileFactory.createFormField("Palavra-passe", "Senha SMTP ou App Password", pwdRow), 1, 1);

        // Atalhos rápidos de provedor
        Button btnGmail = new Button("Gmail");
        btnGmail.getStyleClass().addAll(Styles.BUTTON_OUTLINED, Styles.SMALL);
        btnGmail.setOnAction(e -> aplicarPreset("smtp.gmail.com", "587", true, true));

        Button btnOutlook = new Button("Outlook / 365");
        btnOutlook.getStyleClass().addAll(Styles.BUTTON_OUTLINED, Styles.SMALL);
        btnOutlook.setOnAction(e -> aplicarPreset("smtp.office365.com", "587", true, true));

        Button btnResetPort = new Button("SMTP Padrão (587)");
        btnResetPort.getStyleClass().addAll(Styles.BUTTON_OUTLINED, Styles.SMALL);
        btnResetPort.setOnAction(e -> {
            txtPort.setText("587");
            chkAuth.setSelected(true);
            chkStarttls.setSelected(true);
        });

        Label lblPresets = new Label("Preenchimento rápido:");
        lblPresets.getStyleClass().add(Styles.TEXT_MUTED);
        HBox presetsRow = new HBox(8, lblPresets, btnGmail, btnOutlook, btnResetPort);
        presetsRow.setAlignment(Pos.CENTER_LEFT);

        serverCard.getChildren().addAll(
                TileFactory.createSectionHeader("Servidor SMTP", "Credenciais e porta de saída", Feather.SERVER),
                new Separator(),
                grid,
                presetsRow
        );

        // Card 2: Segurança
        VBox secCard = createSectionCard();
        chkAuth = new CheckBox("Requer autenticação SMTP (recomendado)");
        chkStarttls = new CheckBox("Usar encriptação STARTTLS");

        Label lblTip = new Label(
                "Dica: em contas Gmail ou Microsoft 365 com verificação em 2 passos ativa, "
                        + "utilize uma Palavra-passe de Aplicação em vez da sua senha normal.");
        lblTip.getStyleClass().add(Styles.TEXT_MUTED);
        lblTip.setWrapText(true);
        lblTip.setStyle(
                "-fx-background-color: -color-bg-subtle;"
                        + "-fx-border-color: -color-border-muted;"
                        + "-fx-border-radius: 6;"
                        + "-fx-background-radius: 6;"
                        + "-fx-padding: 10 12 10 12;"
                        + "-fx-font-size: 12px;"
        );

        secCard.getChildren().addAll(
                TileFactory.createSectionHeader("Segurança", "Protocolo de ligação e autenticação", Feather.SHIELD),
                new Separator(),
                chkAuth,
                chkStarttls,
                lblTip
        );

        content.getChildren().addAll(header, serverCard, secCard);

        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background-color: transparent; -fx-border-width: 0;");
        VBox.setVgrow(scroll, Priority.ALWAYS);

        // Barra inferior fixa de ações
        Button btnLimpar = new Button("Repor Campos", IconUtils.icon(Feather.ROTATE_CCW, IconUtils.SIZE_SMALL));
        btnLimpar.getStyleClass().add(Styles.BUTTON_OUTLINED);
        btnLimpar.setOnAction(e -> loadData());

        Button btnSalvar = new Button("Guardar Configurações", IconUtils.icon(Feather.SAVE, IconUtils.SIZE_SMALL));
        btnSalvar.getStyleClass().add(Styles.SUCCESS);
        btnSalvar.setOnAction(e -> salvar());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox footer = new HBox(10, spacer, btnLimpar, btnSalvar);
        footer.setPadding(new Insets(12, 24, 14, 24));
        footer.setAlignment(Pos.CENTER_RIGHT);
        footer.setStyle(
                "-fx-background-color: -color-bg-default;"
                        + "-fx-border-color: -color-border-muted;"
                        + "-fx-border-width: 1 0 0 0;"
        );

        getChildren().addAll(scroll, footer);
    }

    private VBox createSectionCard() {
        VBox card = new VBox(14);
        card.setPadding(new Insets(18, 20, 18, 20));
        card.setStyle(
                "-fx-background-color: -color-bg-default;"
                        + "-fx-border-color: -color-border-default;"
                        + "-fx-border-width: 1;"
                        + "-fx-border-radius: 10;"
                        + "-fx-background-radius: 10;"
        );
        return card;
    }

    private void aplicarPreset(String host, String port, boolean auth, boolean starttls) {
        txtHost.setText(host);
        txtPort.setText(port);
        chkAuth.setSelected(auth);
        chkStarttls.setSelected(starttls);
    }

    private void loadData() {
        try {
            EmailSettings settings = emailSettingsService.getEmailSettings();
            this.currentSettings = settings != null ? settings : new EmailSettings();
            txtHost.setText(currentSettings.getHost() != null ? currentSettings.getHost() : "");
            txtPort.setText(currentSettings.getPort() > 0 ? String.valueOf(currentSettings.getPort()) : "587");
            txtUsername.setText(currentSettings.getUsername() != null ? currentSettings.getUsername() : "");
            txtPassword.setText(currentSettings.getPassword() != null ? currentSettings.getPassword() : "");
            chkAuth.setSelected(currentSettings.isAuth());
            chkStarttls.setSelected(currentSettings.isStarttls());
        } catch (Exception ex) {
            AlertUtils.showExceptionAlert("Erro", "Não foi possível carregar as configurações de email.", ex);
        }
    }

    private void salvar() {
        String host = txtHost.getText() == null ? "" : txtHost.getText().trim();
        String portText = txtPort.getText() == null ? "" : txtPort.getText().trim();

        if (host.isEmpty()) {
            AlertUtils.showWarningAlert("Validação", "Informe o endereço do Host SMTP.");
            txtHost.requestFocus();
            return;
        }

        int port;
        try {
            port = Integer.parseInt(portText);
            if (port < 1 || port > 65535) throw new NumberFormatException();
        } catch (NumberFormatException ex) {
            AlertUtils.showWarningAlert("Validação", "Informe uma porta SMTP válida (1 a 65535). Ex.: 587.");
            txtPort.requestFocus();
            return;
        }

        try {
            EmailSettings settings = currentSettings != null ? currentSettings : new EmailSettings();
            settings.setHost(host);
            settings.setPort(port);
            settings.setUsername(txtUsername.getText() == null ? "" : txtUsername.getText().trim());
            settings.setPassword(txtPassword.getText() == null ? "" : txtPassword.getText());
            settings.setAuth(chkAuth.isSelected());
            settings.setStarttls(chkStarttls.isSelected());

            emailSettingsService.saveEmailSettings(settings);
            this.currentSettings = settings;
            AlertUtils.showInfoAlert("Sucesso", "Configurações de email guardadas com sucesso.");
        } catch (Exception ex) {
            AlertUtils.showExceptionAlert("Erro", "Falha ao guardar configurações de email.", ex);
        }
    }
}
