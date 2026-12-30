package ao.allon.kubata.faturacao.view;

import ao.allon.kubata.core.domain.Empresa;
import ao.allon.kubata.faturacao.service.DatabaseBackupService;
import ao.allon.kubata.faturacao.service.EmailSettingsService;
import ao.allon.kubata.faturacao.service.EmpresaService;
import ao.allon.kubata.faturacao.ui.util.AlertUtils;
import ao.allon.kubata.faturacao.ui.util.IconUtils;
import ao.allon.kubata.faturacao.ui.util.TileFactory;
import atlantafx.base.theme.Styles;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Screen;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.prefs.Preferences;

public class ConfiguracoesView extends VBox {

    private static final DateTimeFormatter BACKUP_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    private final EmpresaService empresaService;
    private final DatabaseBackupService backupService;
    private final ao.allon.kubata.faturacao.pdv.service.CustomerDisplayService customerDisplayService;
    private final EmailSettingsService emailSettingsService;

    private TextField txtNome;
    private TextField txtNif;
    private TextField txtEndereco;
    private TextField txtCidade;
    private TextField txtEmail;
    private TextField txtTelefone;
    private TextField txtWebsite;
    private TextField txtConservatoria;
    private TextField txtCapitalSocial;

    // Dados Bancários
    private TextField txtBanco1;
    private TextField txtIban1;

    private ComboBox<String> cbRegime;

    private ImageView logoPreview;
    private Label logoPlaceholder;
    private byte[] currentLogoBytes;

    public ConfiguracoesView(EmpresaService empresaService,
                             DatabaseBackupService backupService,
                             ao.allon.kubata.faturacao.pdv.service.CustomerDisplayService customerDisplayService,
                             EmailSettingsService emailSettingsService) {
        this.empresaService = empresaService;
        this.backupService = backupService;
        this.customerDisplayService = customerDisplayService;
        this.emailSettingsService = emailSettingsService;

        setSpacing(0);
        setPadding(new Insets(0));
        getStyleClass().add("configuracoes-view");

        // Cabeçalho global
        VBox header = new VBox(4);
        header.setPadding(new Insets(20, 24, 14, 24));
        header.setStyle(
                "-fx-background-color: -color-bg-default;"
                        + "-fx-border-color: -color-border-muted;"
                        + "-fx-border-width: 0 0 1 0;"
        );

        HBox titleRow = new HBox(10);
        titleRow.setAlignment(Pos.CENTER_LEFT);
        FontIcon hdrIcon = new FontIcon(Feather.SETTINGS);
        hdrIcon.setIconSize(22);
        hdrIcon.getStyleClass().add(Styles.ACCENT);

        Label title = new Label("Configurações do Sistema");
        title.getStyleClass().add(Styles.TITLE_2);
        titleRow.getChildren().addAll(hdrIcon, title);

        Label subtitle = new Label("Gerencie os dados da empresa, email, visor do PDV, cópias de segurança e informações da aplicação.");
        subtitle.getStyleClass().add(Styles.TEXT_MUTED);
        subtitle.setWrapText(true);

        header.getChildren().addAll(titleRow, subtitle);

        // Tabs com ícones
        TabPane tabs = new TabPane();
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.getStyleClass().add(Styles.DENSE);

        tabs.getTabs().addAll(
                createEmpresaTab(),
                createEmailTab(),
                createPdvDisplayTab(),
                createBackupTab(),
                createSobreTab()
        );
        VBox.setVgrow(tabs, Priority.ALWAYS);

        getChildren().addAll(header, tabs);
    }

    private Tab createTabWithIcon(String title, Feather icon, Node content) {
        Tab tab = new Tab(title, content);
        FontIcon fi = new FontIcon(icon);
        fi.setIconSize(14);
        tab.setGraphic(fi);
        return tab;
    }

    private VBox createCard() {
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

    private HBox createFooterBar(Node... children) {
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox bar = new HBox(10);
        bar.getChildren().add(spacer);
        bar.getChildren().addAll(children);
        bar.setPadding(new Insets(12, 24, 14, 24));
        bar.setAlignment(Pos.CENTER_RIGHT);
        bar.setStyle(
                "-fx-background-color: -color-bg-default;"
                        + "-fx-border-color: -color-border-muted;"
                        + "-fx-border-width: 1 0 0 0;"
        );
        return bar;
    }

    private ScrollPane wrapScroll(Node content) {
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background-color: transparent; -fx-border-width: 0;");
        VBox.setVgrow(scroll, Priority.ALWAYS);
        return scroll;
    }

    private GridPane createTwoColumnGrid() {
        GridPane grid = new GridPane();
        grid.setHgap(18);
        grid.setVgap(14);
        ColumnConstraints c1 = new ColumnConstraints();
        c1.setPercentWidth(50);
        c1.setHgrow(Priority.ALWAYS);
        ColumnConstraints c2 = new ColumnConstraints();
        c2.setPercentWidth(50);
        c2.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().addAll(c1, c2);
        return grid;
    }

    // ── Tab 1: Dados da Empresa ────────────────────────────────────────────

    private Tab createEmpresaTab() {
        VBox container = new VBox(18);
        container.setPadding(new Insets(20, 24, 24, 24));
        container.setMaxWidth(980);

        // Card 1: Identidade & Logotipo
        VBox identityCard = createCard();
        HBox brandingBox = new HBox(22);
        brandingBox.setAlignment(Pos.CENTER_LEFT);

        VBox logoSection = createLogoSection();

        VBox nameSection = new VBox(10);
        txtNome = new TextField();
        txtNome.setPromptText("Ex.: Kubata Comercial, Lda.");
        Label logoTip = new Label("Formatos aceites: PNG ou JPG (máx. 2 MB). O logotipo será impresso em faturas, recibos e relatórios.");
        logoTip.getStyleClass().add(Styles.TEXT_MUTED);
        logoTip.setWrapText(true);
        logoTip.setStyle("-fx-font-size: 11.5px;");
        nameSection.getChildren().addAll(
                TileFactory.createFormField("Nome da Empresa", "Razão social ou nome comercial", txtNome),
                logoTip
        );
        HBox.setHgrow(nameSection, Priority.ALWAYS);

        brandingBox.getChildren().addAll(logoSection, nameSection);
        identityCard.getChildren().addAll(
                TileFactory.createSectionHeader("Identidade Visual", "Nome e logotipo exibidos nos documentos", Feather.IMAGE),
                new Separator(),
                brandingBox
        );

        // Card 2: Fiscal e Legal
        VBox fiscalCard = createCard();
        txtNif = new TextField();
        txtNif.setPromptText("Ex.: 5412345678");
        txtConservatoria = new TextField();
        txtConservatoria.setPromptText("Ex.: Conservatória de Luanda");
        txtCapitalSocial = new TextField();
        txtCapitalSocial.setPromptText("Ex.: 100000.00");
        cbRegime = new ComboBox<>();
        cbRegime.getItems().addAll("Regime Geral", "Regime Simplificado", "Regime de Exclusão");
        cbRegime.setPromptText("Selecione o regime fiscal");
        cbRegime.setMaxWidth(Double.MAX_VALUE);

        GridPane fiscalGrid = createTwoColumnGrid();
        fiscalGrid.add(TileFactory.createFormField("NIF", "Número de Identificação Fiscal", txtNif), 0, 0);
        fiscalGrid.add(TileFactory.createFormField("Regime Fiscal", "Enquadramento tributário AGT", cbRegime), 1, 0);
        fiscalGrid.add(TileFactory.createFormField("Conservatória", "Dados de registo comercial", txtConservatoria), 0, 1);
        fiscalGrid.add(TileFactory.createFormField("Capital Social (Kz)", "Valor numérico do capital social", txtCapitalSocial), 1, 1);

        fiscalCard.getChildren().addAll(
                TileFactory.createSectionHeader("Fiscal e Legal", "Dados jurídicos e tributários", Feather.FILE_TEXT),
                new Separator(),
                fiscalGrid
        );

        // Card 3: Localização e Contactos
        VBox contactCard = createCard();
        txtEndereco = new TextField();
        txtEndereco.setPromptText("Rua, Bairro, Nº");
        txtCidade = new TextField();
        txtCidade.setPromptText("Cidade / Província");
        txtEmail = new TextField();
        txtEmail.setPromptText("geral@empresa.ao");
        txtTelefone = new TextField();
        txtTelefone.setPromptText("+244 9XX XXX XXX");
        txtWebsite = new TextField();
        txtWebsite.setPromptText("https://www.empresa.ao");

        GridPane contactGrid = createTwoColumnGrid();
        contactGrid.add(TileFactory.createFormField("Endereço", "Morada fiscal completa", txtEndereco), 0, 0);
        contactGrid.add(TileFactory.createFormField("Cidade / Província", "Localidade da sede", txtCidade), 1, 0);
        contactGrid.add(TileFactory.createFormField("Email", "Correio eletrónico principal", txtEmail), 0, 1);
        contactGrid.add(TileFactory.createFormField("Telefone", "Contacto telefónico", txtTelefone), 1, 1);
        Node websiteField = TileFactory.createFormField("Website", "Página web oficial (opcional)", txtWebsite);
        GridPane.setColumnSpan(websiteField, 2);
        contactGrid.add(websiteField, 0, 2);

        contactCard.getChildren().addAll(
                TileFactory.createSectionHeader("Localização e Contactos", "Endereço e canais de comunicação", Feather.MAP_PIN),
                new Separator(),
                contactGrid
        );

        // Card 4: Dados Bancários
        VBox bankCard = createCard();
        txtBanco1 = new TextField();
        txtBanco1.setPromptText("Ex.: BAI, BFA, BIC...");
        txtIban1 = new TextField();
        txtIban1.setPromptText("AO06 0000 0000 0000 0000 0000 0");

        GridPane bankGrid = createTwoColumnGrid();
        bankGrid.add(TileFactory.createFormField("Banco", "Nome da instituição bancária", txtBanco1), 0, 0);
        bankGrid.add(TileFactory.createFormField("IBAN", "Conta exibida nos documentos fiscais", txtIban1), 1, 0);

        bankCard.getChildren().addAll(
                TileFactory.createSectionHeader("Dados Bancários", "Informações para pagamento em faturas", Feather.CREDIT_CARD),
                new Separator(),
                bankGrid
        );

        container.getChildren().addAll(identityCard, fiscalCard, contactCard, bankCard);

        Button btnRecarregar = new Button("Recarregar", IconUtils.icon(Feather.ROTATE_CCW, IconUtils.SIZE_SMALL));
        btnRecarregar.getStyleClass().add(Styles.BUTTON_OUTLINED);
        btnRecarregar.setOnAction(e -> loadEmpresaData());

        Button btnSalvar = new Button("Guardar Alterações", IconUtils.icon(Feather.SAVE, IconUtils.SIZE_SMALL));
        btnSalvar.getStyleClass().add(Styles.SUCCESS);
        btnSalvar.setOnAction(e -> salvarEmpresa());

        VBox layout = new VBox(wrapScroll(container), createFooterBar(btnRecarregar, btnSalvar));

        loadEmpresaData();
        return createTabWithIcon("Dados da Empresa", Feather.BRIEFCASE, layout);
    }

    private VBox createLogoSection() {
        VBox box = new VBox(8);
        box.setAlignment(Pos.CENTER);

        logoPreview = new ImageView();
        logoPreview.setFitWidth(104);
        logoPreview.setFitHeight(104);
        logoPreview.setPreserveRatio(true);

        logoPlaceholder = new Label("Sem\nLogo");
        logoPlaceholder.setAlignment(Pos.CENTER);
        logoPlaceholder.setStyle("-fx-text-fill: -color-fg-muted; -fx-font-size: 11px; -fx-text-alignment: center;");

        StackPane frame = new StackPane(logoPlaceholder, logoPreview);
        frame.setMinSize(116, 116);
        frame.setPrefSize(116, 116);
        frame.setMaxSize(116, 116);
        frame.setStyle(
                "-fx-background-color: -color-bg-subtle;"
                        + "-fx-border-color: -color-border-default;"
                        + "-fx-border-style: dashed;"
                        + "-fx-border-width: 1.5;"
                        + "-fx-border-radius: 10;"
                        + "-fx-background-radius: 10;"
        );

        Button btnUpload = new Button("Carregar", new FontIcon(Feather.UPLOAD));
        btnUpload.getStyleClass().addAll(Styles.BUTTON_OUTLINED, Styles.SMALL);
        btnUpload.setOnAction(e -> selectLogo());

        Button btnRemove = new Button("", new FontIcon(Feather.TRASH_2));
        btnRemove.setTooltip(new Tooltip("Remover logotipo"));
        btnRemove.getStyleClass().addAll(Styles.BUTTON_OUTLINED, Styles.DANGER, Styles.SMALL);
        btnRemove.setOnAction(e -> clearLogo());

        HBox buttons = new HBox(6, btnUpload, btnRemove);
        buttons.setAlignment(Pos.CENTER);

        box.getChildren().addAll(frame, buttons);
        return box;
    }

    private void selectLogo() {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Selecionar Logotipo");
        fileChooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Imagens (*.png, *.jpg, *.jpeg)", "*.png", "*.jpg", "*.jpeg")
        );
        File file = fileChooser.showOpenDialog(getScene() != null ? getScene().getWindow() : null);
        if (file != null) {
            try {
                byte[] bytes = Files.readAllBytes(file.toPath());
                if (bytes.length > 2 * 1024 * 1024) {
                    AlertUtils.showErrorAlert("Erro", "A imagem é demasiado grande. O tamanho máximo permitido é 2 MB.");
                    return;
                }
                this.currentLogoBytes = bytes;
                updateLogoPreview();
            } catch (IOException e) {
                AlertUtils.showErrorAlert("Erro", "Falha ao ler o ficheiro: " + e.getMessage());
            }
        }
    }

    private void clearLogo() {
        this.currentLogoBytes = null;
        updateLogoPreview();
    }

    private void updateLogoPreview() {
        boolean hasLogo = currentLogoBytes != null && currentLogoBytes.length > 0;
        if (hasLogo) {
            logoPreview.setImage(new Image(new ByteArrayInputStream(currentLogoBytes)));
        } else {
            logoPreview.setImage(null);
        }
        if (logoPlaceholder != null) {
            logoPlaceholder.setVisible(!hasLogo);
            logoPlaceholder.setManaged(!hasLogo);
        }
    }

    private void loadEmpresaData() {
        try {
            Empresa emp = empresaService.getDadosEmpresa();
            if (emp != null) {
                txtNome.setText(emp.getNome() != null ? emp.getNome() : "");
                txtNif.setText(emp.getNif() != null ? emp.getNif() : "");
                txtEndereco.setText(emp.getMorada() != null ? emp.getMorada() : "");
                txtCidade.setText(emp.getLocalidade() != null ? emp.getLocalidade() : "");
                txtEmail.setText(emp.getEmail() != null ? emp.getEmail() : "");
                txtTelefone.setText(emp.getTelefone() != null ? emp.getTelefone() : "");
                txtWebsite.setText(emp.getWebsite() != null ? emp.getWebsite() : "");
                txtConservatoria.setText(emp.getConservatoria() != null ? emp.getConservatoria() : "");
                txtCapitalSocial.setText(emp.getCapitalSocial() != null
                        ? emp.getCapitalSocial().stripTrailingZeros().toPlainString() : "");

                txtBanco1.setText(emp.getBanco() != null ? emp.getBanco() : "");
                txtIban1.setText(emp.getIban() != null ? emp.getIban() : "");

                cbRegime.setValue(emp.getRegimeFiscal());

                this.currentLogoBytes = emp.getLogotipo();
                updateLogoPreview();
            }
        } catch (Exception e) {
            AlertUtils.showErrorAlert("Erro", "Falha ao carregar dados da empresa: " + e.getMessage());
        }
    }

    private void salvarEmpresa() {
        String nif = txtNif.getText();
        if (nif != null && !nif.isBlank()) {
            String msg = ao.allon.kubata.faturacao.util.AngolaValidationUtils.validateNifMessage(nif);
            if (msg != null) {
                AlertUtils.showErrorAlert("Validação", msg);
                txtNif.requestFocus();
                return;
            }
        }

        BigDecimal capitalSocial;
        try {
            String capRaw = txtCapitalSocial.getText() == null ? "" : txtCapitalSocial.getText().trim().replace(",", ".");
            capitalSocial = capRaw.isEmpty() ? null : new BigDecimal(capRaw);
        } catch (NumberFormatException invalido) {
            AlertUtils.showWarningAlert("Capital Social", "Introduza um valor numérico válido.");
            txtCapitalSocial.requestFocus();
            return;
        }

        try {
            Empresa emp = empresaService.getDadosEmpresa();
            if (emp == null) {
                emp = new Empresa();
            }

            emp.setNome(txtNome.getText() != null ? txtNome.getText().trim() : "");
            emp.setNif(ao.allon.kubata.faturacao.util.AngolaValidationUtils.normalizeNif(txtNif.getText()));
            emp.setMorada(txtEndereco.getText());
            emp.setLocalidade(txtCidade.getText());
            emp.setEmail(txtEmail.getText());
            emp.setTelefone(txtTelefone.getText());
            emp.setWebsite(txtWebsite.getText());
            emp.setConservatoria(txtConservatoria.getText());
            emp.setCapitalSocial(capitalSocial);

            emp.setBanco(txtBanco1.getText());
            emp.setIban(txtIban1.getText());

            emp.setRegimeFiscal(cbRegime.getValue());
            emp.setLogotipo(currentLogoBytes);

            empresaService.salvarDadosEmpresa(emp);
            AlertUtils.showInfoAlert("Sucesso", "Dados da empresa atualizados com sucesso.");
        } catch (Exception ex) {
            AlertUtils.showErrorAlert("Erro", "Falha ao guardar dados: " + ex.getMessage());
        }
    }

    // ── Tab 2: Email ───────────────────────────────────────────────────────

    private Tab createEmailTab() {
        EmailConfigView emailConfigView = new EmailConfigView(emailSettingsService);
        return createTabWithIcon("Email", Feather.MAIL, emailConfigView);
    }

    // ── Tab 3: PDV & Display ───────────────────────────────────────────────

    private Tab createPdvDisplayTab() {
        VBox container = new VBox(18);
        container.setPadding(new Insets(20, 24, 24, 24));
        container.setMaxWidth(900);

        Preferences prefs = Preferences.userRoot().node("ao/allon/kubata/pdv");

        VBox card = createCard();

        CheckBox chkEnable = new CheckBox("Ativar Visor do Cliente (segunda tela)");
        chkEnable.setSelected(prefs.getBoolean("customerDisplay.enabled", true));

        ComboBox<String> cbMonitor = new ComboBox<>();
        cbMonitor.setMaxWidth(Double.MAX_VALUE);
        var screens = Screen.getScreens();
        var primary = Screen.getPrimary();
        for (int i = 0; i < screens.size(); i++) {
            var s = screens.get(i);
            var b = s.getVisualBounds();
            String label = "Monitor " + (i + 1) + " — " + (int) b.getWidth() + "×" + (int) b.getHeight();
            if (s.equals(primary)) label += " (Principal)";
            cbMonitor.getItems().add(label);
        }
        int selIdx = prefs.getInt("customerDisplay.monitorIndex", screens.size() > 1 ? 1 : 0);
        if (selIdx < 0 || selIdx >= screens.size()) selIdx = 0;
        if (!cbMonitor.getItems().isEmpty()) {
            cbMonitor.getSelectionModel().select(selIdx);
        }
        cbMonitor.disableProperty().bind(chkEnable.selectedProperty().not());

        Label lblMonitorsInfo = new Label(
                screens.size() == 1
                        ? "Detetado 1 monitor ligado. Conecte um segundo ecrã para exibir o visor virado para o cliente."
                        : "Detetados " + screens.size() + " monitores disponíveis neste computador."
        );
        lblMonitorsInfo.getStyleClass().add(Styles.TEXT_MUTED);
        lblMonitorsInfo.setWrapText(true);
        lblMonitorsInfo.setStyle(
                "-fx-background-color: -color-bg-subtle;"
                        + "-fx-border-color: -color-border-muted;"
                        + "-fx-border-radius: 6;"
                        + "-fx-background-radius: 6;"
                        + "-fx-padding: 10 12 10 12;"
                        + "-fx-font-size: 12px;"
        );

        Button btnTest = new Button("Testar Visor", IconUtils.icon(Feather.PLAY, IconUtils.SIZE_SMALL));
        btnTest.getStyleClass().add(Styles.ACCENT);
        btnTest.setOnAction(e -> {
            try {
                customerDisplayService.start();
            } catch (Exception ex) {
                AlertUtils.showExceptionAlert("Visor do Cliente", "Não foi possível abrir o visor do cliente.", ex);
            }
        });

        Button btnStop = new Button("Fechar Visor", IconUtils.icon(Feather.X_CIRCLE, IconUtils.SIZE_SMALL));
        btnStop.getStyleClass().addAll(Styles.BUTTON_OUTLINED, Styles.DANGER);
        btnStop.setOnAction(e -> {
            try {
                customerDisplayService.stop();
            } catch (Exception ex) {
                AlertUtils.showExceptionAlert("Visor do Cliente", "Não foi possível fechar o visor do cliente.", ex);
            }
        });

        HBox testActions = new HBox(10, btnTest, btnStop);
        testActions.setAlignment(Pos.CENTER_LEFT);

        card.getChildren().addAll(
                TileFactory.createSectionHeader("Visor do Cliente", "Configuração de dupla tela para o Ponto de Venda", Feather.MONITOR),
                new Separator(),
                chkEnable,
                TileFactory.createFormField("Monitor de destino", "Ecrã onde os preços e o total serão exibidos ao cliente", cbMonitor),
                lblMonitorsInfo,
                testActions
        );

        container.getChildren().add(card);

        Button btnSalvar = new Button("Guardar Configurações", IconUtils.icon(Feather.SAVE, IconUtils.SIZE_SMALL));
        btnSalvar.getStyleClass().add(Styles.SUCCESS);
        btnSalvar.setOnAction(e -> {
            prefs.putBoolean("customerDisplay.enabled", chkEnable.isSelected());
            prefs.putInt("customerDisplay.monitorIndex", Math.max(0, cbMonitor.getSelectionModel().getSelectedIndex()));
            AlertUtils.showInfoAlert("Configurações", "Preferências do visor do cliente atualizadas.");
        });

        VBox layout = new VBox(wrapScroll(container), createFooterBar(btnSalvar));
        return createTabWithIcon("PDV & Display", Feather.MONITOR, layout);
    }

    // ── Tab 4: Backup & Restore ────────────────────────────────────────────

    private Tab createBackupTab() {
        VBox container = new VBox(18);
        container.setPadding(new Insets(20, 24, 24, 24));
        container.setMaxWidth(900);

        VBox card = createCard();

        Label desc = new Label(
                "Realize cópias de segurança regulares para proteger faturas, clientes, stock e "
                        + "registos fiscais. O sistema também executa backups automáticos diariamente.");
        desc.getStyleClass().add(Styles.TEXT_MUTED);
        desc.setWrapText(true);

        ProgressIndicator spinner = new ProgressIndicator();
        spinner.setMaxSize(20, 20);
        spinner.setPrefSize(20, 20);
        spinner.setVisible(false);
        spinner.setManaged(false);

        Label lblStatus = new Label("Pronto para gerar uma nova cópia de segurança.");
        lblStatus.getStyleClass().add(Styles.TEXT_MUTED);

        HBox statusRow = new HBox(10, spinner, lblStatus);
        statusRow.setAlignment(Pos.CENTER_LEFT);
        statusRow.setPadding(new Insets(10, 12, 10, 12));
        statusRow.setStyle(
                "-fx-background-color: -color-bg-subtle;"
                        + "-fx-border-color: -color-border-muted;"
                        + "-fx-border-radius: 6;"
                        + "-fx-background-radius: 6;"
        );

        Button btnBackup = new Button("Realizar Backup Agora", IconUtils.icon(Feather.DATABASE, IconUtils.SIZE_SMALL));
        btnBackup.getStyleClass().add(Styles.ACCENT);
        btnBackup.setOnAction(e -> performBackupAsync(btnBackup, spinner, lblStatus));

        HBox actionRow = new HBox(10, btnBackup);
        actionRow.setAlignment(Pos.CENTER_LEFT);

        card.getChildren().addAll(
                TileFactory.createSectionHeader("Cópia de Segurança", "Proteção da base de dados local", Feather.DATABASE),
                new Separator(),
                desc,
                statusRow,
                actionRow
        );

        // Dicas de boas práticas
        VBox tipsCard = createCard();
        Label tipsText = new Label(
                "• Guarde periodicamente uma cópia dos backups numa unidade externa ou nuvem.\n"
                        + "• Antes de atualizar o sistema ou importar grandes volumes de dados, faça sempre um backup manual."
        );
        tipsText.getStyleClass().add(Styles.TEXT_MUTED);
        tipsText.setWrapText(true);
        tipsText.setStyle("-fx-line-spacing: 4px; -fx-font-size: 12.5px;");
        tipsCard.getChildren().addAll(
                TileFactory.createSectionHeader("Boas Práticas", "Recomendações de segurança de dados", Feather.SHIELD),
                new Separator(),
                tipsText
        );

        container.getChildren().addAll(card, tipsCard);
        return createTabWithIcon("Backup & Restore", Feather.DATABASE, wrapScroll(container));
    }

    private void performBackupAsync(Button btn, ProgressIndicator spinner, Label lblStatus) {
        btn.setDisable(true);
        spinner.setVisible(true);
        spinner.setManaged(true);
        lblStatus.setText("A gerar cópia de segurança da base de dados...");

        Thread t = new Thread(() -> {
            try {
                backupService.performBackup();
                String now = LocalDateTime.now().format(BACKUP_FMT);
                Platform.runLater(() -> {
                    lblStatus.setText("Último backup concluído em " + now + ".");
                    AlertUtils.showInfoAlert("Backup", "Cópia de segurança realizada com sucesso na pasta de backups.");
                });
            } catch (Exception e) {
                Platform.runLater(() -> {
                    lblStatus.setText("Falha ao realizar backup.");
                    AlertUtils.showExceptionAlert("Erro de Backup", "Falha ao criar o backup da base de dados.", e);
                });
            } finally {
                Platform.runLater(() -> {
                    btn.setDisable(false);
                    spinner.setVisible(false);
                    spinner.setManaged(false);
                });
            }
        }, "kubata-manual-backup");
        t.setDaemon(true);
        t.start();
    }

    // ── Tab 5: Sobre ───────────────────────────────────────────────────────

    private Tab createSobreTab() {
        VBox container = new VBox(18);
        container.setPadding(new Insets(28, 24, 24, 24));
        container.setAlignment(Pos.TOP_CENTER);

        VBox brandCard = createCard();
        brandCard.setMaxWidth(640);
        brandCard.setAlignment(Pos.CENTER);

        FontIcon emblemIcon = new FontIcon(Feather.BOX);
        emblemIcon.setIconSize(34);
        emblemIcon.setIconColor(javafx.scene.paint.Color.WHITE);
        StackPane emblem = new StackPane(emblemIcon);
        emblem.setMinSize(68, 68);
        emblem.setMaxSize(68, 68);
        emblem.setStyle(
                "-fx-background-color: linear-gradient(to bottom right, #1f7045, #2f9e63);"
                        + "-fx-background-radius: 18;"
        );

        Label appName = new Label("Kubata ERP");
        appName.getStyleClass().add(Styles.TITLE_1);

        Label version = new Label("Versão 1.0.0  ·  Angola Edition");
        version.getStyleClass().add(Styles.TEXT_MUTED);

        Label compliance = new Label("Faturação Modular  ·  Preparado para SAF-T (AO) / AGT");
        compliance.setStyle(
                "-fx-background-color: -color-bg-subtle;"
                        + "-fx-border-color: -color-border-default;"
                        + "-fx-border-radius: 12;"
                        + "-fx-background-radius: 12;"
                        + "-fx-padding: 5 14 5 14;"
                        + "-fx-font-size: 11.5px;"
        );

        GridPane sysGrid = new GridPane();
        sysGrid.setHgap(18);
        sysGrid.setVgap(8);
        sysGrid.setAlignment(Pos.CENTER);
        sysGrid.setPadding(new Insets(8, 0, 4, 0));

        addSysRow(sysGrid, 0, "Java:", System.getProperty("java.version", "-"));
        addSysRow(sysGrid, 1, "JavaFX:", System.getProperty("javafx.runtime.version", System.getProperty("javafx.version", "-")));
        addSysRow(sysGrid, 2, "Sistema:", System.getProperty("os.name", "-") + " " + System.getProperty("os.version", ""));

        Label copyright = new Label("© 2026 Allon Software. Todos os direitos reservados.");
        copyright.getStyleClass().add(Styles.TEXT_MUTED);
        copyright.setStyle("-fx-font-size: 11.5px;");

        brandCard.getChildren().addAll(
                emblem, appName, version, compliance,
                new Separator(),
                sysGrid,
                new Separator(),
                copyright
        );

        container.getChildren().add(brandCard);
        return createTabWithIcon("Sobre", Feather.INFO, wrapScroll(container));
    }

    private void addSysRow(GridPane grid, int row, String label, String value) {
        Label k = new Label(label);
        k.getStyleClass().add(Styles.TEXT_BOLD);
        Label v = new Label(value);
        v.getStyleClass().add(Styles.TEXT_MUTED);
        grid.addRow(row, k, v);
    }
}
