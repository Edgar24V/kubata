package ao.allon.kubata.admin.view;

import ao.allon.kubata.admin.service.NotificationService;
import ao.allon.kubata.admin.service.ModuleInstallationService;
import ao.allon.kubata.admin.service.PersistenceService;
import ao.allon.kubata.admin.ui.modal.ModalManager;
import ao.allon.kubata.admin.ui.util.IconUtils;
import ao.allon.kubata.core.domain.ModuloSistema;
import ao.allon.kubata.core.domain.ParametroSistema;
import ao.allon.kubata.core.license.LicencaChaveV2;
import ao.allon.kubata.core.license.LicencaEdicaoService;
import ao.allon.kubata.core.license.LicencaLimitesService;
import ao.allon.kubata.core.module.ModuleRegistry;
import ao.allon.kubata.core.repository.BackupRecordRepository;
import ao.allon.kubata.core.repository.ModuloSistemaRepository;
import ao.allon.kubata.core.repository.ParametroSistemaRepository;
import ao.allon.kubata.core.ui.table.AdvancedTableView;
import ao.allon.kubata.core.ui.table.TableUtils;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.kordamp.ikonli.feather.Feather;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Gestão da Aplicação - Inspirada no Primavera ERP V10.
 * Centraliza a gestão de módulos, base de dados, licenciamento e integrações API.
 */
@Component
public class ApplicationView extends VBox {

    private final ModuloSistemaRepository moduloRepository;
    private final BackupRecordRepository backupRecordRepository;
    private final ModalManager modalManager;
    private final PersistenceService persistenceService;
    private final NotificationService notificationService;
    private final ParametroSistemaRepository parametroRepository;
    private final ObjectProvider<Flyway> flywayProvider;
    private final ModuleRegistry moduleRegistry;
    private final ModuleInstallationService moduleInstallationService;
    private final DataSource dataSource;
    private final ObjectProvider<JrxmlStudioView> jrxmlStudioProvider;
    private final LicencaEdicaoService licencaEdicaoService;
    private final LicencaLimitesService licencaLimitesService;

    private final TabPane tabPane = new TabPane();

    // Dados
    private final ObservableList<ModuloSistema> modulos = FXCollections.observableArrayList();
    private final ObservableList<DatabaseUpdate> updates = FXCollections.observableArrayList();
    private final ObservableList<DatabaseTable> dbTables = FXCollections.observableArrayList();
    private Map<String, Boolean> modulosNaEdicaoAtiva = new LinkedHashMap<>();

    // Toolbar
    private Label toolbarEditionBadge;
    private Label toolbarStateBadge;

    // Módulos tab
    private AdvancedTableView<ModuloSistema> modulesTable;
    private TextField modulesSearchField;
    private ComboBox<String> modulesFilterBox;
    private Label modKpiTotal;
    private Label modKpiEdition;
    private Label modKpiRuntime;
    private Label modKpiInstalled;

    // Base de Dados tab
    private Label databaseNameValue;
    private Label schemaVersionValue;
    private Label lastBackupValue;
    private Label migrationStatusLabel;
    private Button btnApplyMigrations;

    // Licenciamento sub-tab
    private HBox licBannerBox;
    private Label licEditionTitle;
    private Label licStateBadge;
    private Label licTitularValue;
    private Label licValidadeValue;
    private Label licFormatoValue;
    private Label licFingerprintValue;
    private Label licEmpresasLabel;
    private ProgressBar licEmpresasBar;
    private Label licUsersLabel;
    private ProgressBar licUsersBar;
    private FlowPane licModulesFlow;
    private Label licClockWarning;

    public ApplicationView(ModuloSistemaRepository moduloRepository,
                           BackupRecordRepository backupRecordRepository,
                           ModalManager modalManager,
                           PersistenceService persistenceService,
                           NotificationService notificationService,
                           ParametroSistemaRepository parametroRepository,
                           ObjectProvider<Flyway> flywayProvider,
                           ModuleRegistry moduleRegistry,
                           ModuleInstallationService moduleInstallationService,
                           DataSource dataSource,
                           ObjectProvider<JrxmlStudioView> jrxmlStudioProvider,
                           LicencaEdicaoService licencaEdicaoService,
                           LicencaLimitesService licencaLimitesService) {
        this.moduloRepository = moduloRepository;
        this.backupRecordRepository = backupRecordRepository;
        this.modalManager = modalManager;
        this.persistenceService = persistenceService;
        this.notificationService = notificationService;
        this.parametroRepository = parametroRepository;
        this.flywayProvider = flywayProvider;
        this.moduleRegistry = moduleRegistry;
        this.moduleInstallationService = moduleInstallationService;
        this.dataSource = dataSource;
        this.jrxmlStudioProvider = jrxmlStudioProvider;
        this.licencaEdicaoService = licencaEdicaoService;
        this.licencaLimitesService = licencaLimitesService;

        buildUI();

        // Carregamento assíncrono para evitar erros no construtor
        Platform.runLater(this::refreshAll);
    }

    private void buildUI() {
        setSpacing(0);
        getStyleClass().add("application-view");

        // Toolbar de Engenharia
        HBox toolbar = buildToolbar();
        
        tabPane.getStyleClass().add("office365-tabs");
        tabPane.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

        Tab tabModules = new Tab("Módulos & Instalação", buildModulesTab());
        tabModules.setGraphic(IconUtils.icon(Feather.PACKAGE, 14));

        Tab tabDB = new Tab("Manutenção BD", buildDatabaseTab());
        tabDB.setGraphic(IconUtils.icon(Feather.DATABASE, 14));

        Tab tabAPI = new Tab("Web API & Integração", buildApiTab());
        tabAPI.setGraphic(IconUtils.icon(Feather.SHARE_2, 14));

        Tab tabLicense = new Tab("Licenciamento", buildLicenseTab());
        tabLicense.setGraphic(IconUtils.icon(Feather.KEY, 14));

        Tab tabJrxml = new Tab("JRXML & Relatórios", jrxmlStudioProvider.getObject());
        tabJrxml.setGraphic(IconUtils.icon(Feather.FILE_TEXT, 14));

        tabPane.getTabs().addAll(tabModules, tabDB, tabAPI, tabLicense, tabJrxml);

        getChildren().addAll(toolbar, tabPane);
        VBox.setVgrow(tabPane, Priority.ALWAYS);
    }

    private HBox buildToolbar() {
        HBox box = new HBox(12);
        box.getStyleClass().add("header-box");
        box.setAlignment(Pos.CENTER_LEFT);
        box.setPadding(new Insets(12, 20, 12, 20));

        Label icon = new Label("", IconUtils.icon(Feather.CPU, 20));
        icon.setStyle("-fx-text-fill: -kubata-green-dark;");

        VBox titleBox = new VBox(2);
        Label title = new Label("Gestão da Aplicação & Infraestrutura");
        title.getStyleClass().add("h3");
        title.setStyle("-fx-text-fill: -kubata-green-dark;");
        Label subtitle = new Label("Módulos por edição, manutenção da base de dados, Web API, licenciamento e relatórios.");
        subtitle.getStyleClass().add("text-muted");
        titleBox.getChildren().addAll(title, subtitle);

        Pane spacer = new Pane();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        toolbarEditionBadge = new Label("—");
        toolbarEditionBadge.getStyleClass().addAll("kubata-license-badge", "kubata-license-badge-neutral");

        toolbarStateBadge = new Label("A CARREGAR");
        toolbarStateBadge.getStyleClass().addAll("kubata-license-badge", "kubata-license-badge-neutral");

        Button btnRefresh = new Button("Atualizar", IconUtils.icon(Feather.REFRESH_CW, IconUtils.SIZE_SMALL));
        btnRefresh.getStyleClass().add("button-outlined");
        btnRefresh.setOnAction(e -> refreshAll());

        Button btnUpdate = new Button("Procurar Atualizações", IconUtils.icon(Feather.DOWNLOAD_CLOUD, IconUtils.SIZE_SMALL));
        btnUpdate.getStyleClass().add("button-success");
        btnUpdate.setOnAction(e -> checkForUpdates());

        box.getChildren().addAll(icon, titleBox, spacer, toolbarEditionBadge, toolbarStateBadge, btnRefresh, btnUpdate);
        return box;
    }

    private Node buildModulesTab() {
        VBox content = new VBox(12);
        content.setPadding(new Insets(16, 18, 14, 18));

        // KPIs rápidos
        modKpiTotal = new Label("0");
        modKpiEdition = new Label("0");
        modKpiRuntime = new Label("0");
        modKpiInstalled = new Label("0");
        HBox kpis = new HBox(10,
                createMiniKpi("MÓDULOS NO CATÁLOGO", Feather.PACKAGE, modKpiTotal),
                createMiniKpi("INCLUÍDOS NA EDIÇÃO", Feather.KEY, modKpiEdition),
                createMiniKpi("NO RUNTIME", Feather.CPU, modKpiRuntime),
                createMiniKpi("ACTIVOS / INSTALADOS", Feather.CHECK_CIRCLE, modKpiInstalled)
        );

        // Barra de pesquisa, filtros e acções
        HBox filterBar = new HBox(10);
        filterBar.setAlignment(Pos.CENTER_LEFT);

        modulesSearchField = new TextField();
        modulesSearchField.setPromptText("Pesquisar módulo, código ou versão...");
        modulesSearchField.setPrefWidth(290);
        modulesSearchField.textProperty().addListener((obs, old, val) -> applyModulesFilter());

        modulesFilterBox = new ComboBox<>(FXCollections.observableArrayList(
                "Todos", "Incluídos na edição", "Bloqueados pela edição", "Activos", "Inactivos", "No Runtime"
        ));
        modulesFilterBox.setValue("Todos");
        modulesFilterBox.setPrefWidth(185);
        modulesFilterBox.valueProperty().addListener((obs, old, val) -> applyModulesFilter());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button btnSyncEdition = new Button(
                "Sincronizar com Edição",
                IconUtils.icon(Feather.KEY, 13)
        );
        btnSyncEdition.getStyleClass().add("button-primary");
        btnSyncEdition.setOnAction(e -> sincronizarModulosComEdicao());

        Button btnSync = new Button(
                "Sincronizar Runtime",
                IconUtils.icon(Feather.REFRESH_CW, 13)
        );
        btnSync.getStyleClass().add("button-outlined");
        btnSync.setOnAction(e -> synchronizeModules());

        filterBar.getChildren().addAll(modulesSearchField, modulesFilterBox, spacer, btnSyncEdition, btnSync);

        modulesTable = new AdvancedTableView<>(modulos);
        modulesTable.setEntityName("Módulo");
        modulesTable.setPlaceholder(new Label("Nenhum módulo corresponde aos filtros selecionados."));
        TableUtils.standardize(modulesTable);
        modulesTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        TableColumn<ModuloSistema, String> colModule = TableUtils.createTextColumn(
                "Módulo",
                m -> new SimpleStringProperty(m.getValue().getNome())
        );
        colModule.setPrefWidth(185);

        TableColumn<ModuloSistema, String> colCode = TableUtils.createTextColumn(
                "Código",
                m -> new SimpleStringProperty(m.getValue().getCodigo())
        );
        colCode.setPrefWidth(95);

        TableColumn<ModuloSistema, String> colVersion = TableUtils.createTextColumn(
                "Versão",
                m -> new SimpleStringProperty(m.getValue().getVersao())
        );
        colVersion.setPrefWidth(75);

        TableColumn<ModuloSistema, String> colEdition = new TableColumn<>("Na Edição");
        colEdition.setCellValueFactory(cell -> new SimpleStringProperty(
                isModuloNaEdicaoAtiva(cell.getValue()) ? "Incluído" : "Bloqueado"
        ));
        colEdition.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    return;
                }
                Label badge = new Label(item);
                badge.getStyleClass().addAll(
                        "kubata-license-badge",
                        "Incluído".equals(item) ? "kubata-license-badge-success" : "kubata-license-badge-neutral"
                );
                setGraphic(badge);
                setAlignment(Pos.CENTER);
            }
        });
        colEdition.setPrefWidth(100);

        TableColumn<ModuloSistema, String> colViews = new TableColumn<>("Views");
        colViews.setCellValueFactory(cell -> {
            ModuloSistema modulo = cell.getValue();
            int count = moduleRegistry.getModule(modulo.getCodigo())
                    .map(m -> m.getModuleViews().size())
                    .orElse(0);
            return new SimpleStringProperty(String.valueOf(count));
        });
        colViews.setPrefWidth(65);

        TableColumn<ModuloSistema, String> colRuntime = new TableColumn<>("Runtime");
        colRuntime.setCellValueFactory(cell -> {
            ModuloSistema modulo = cell.getValue();
            boolean registered = moduleRegistry.isModuleRegistered(modulo.getCodigo());
            return new SimpleStringProperty(registered ? "Registado" : "Ausente");
        });
        colRuntime.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    return;
                }
                Label badge = new Label(item);
                badge.getStyleClass().addAll(
                        "kubata-license-badge",
                        "Registado".equals(item) ? "kubata-license-badge-success" : "kubata-license-badge-neutral"
                );
                setGraphic(badge);
                setAlignment(Pos.CENTER);
            }
        });
        colRuntime.setPrefWidth(95);

        TableColumn<ModuloSistema, String> colStatus = new TableColumn<>("Estado");
        colStatus.setCellValueFactory(cell ->
                new SimpleStringProperty(
                        cell.getValue().getEstado() == null
                                ? "Desconhecido"
                                : cell.getValue().getEstado().toString()
                )
        );
        colStatus.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    return;
                }

                Label badge = new Label(item);
                badge.getStyleClass().add("kubata-license-badge");
                if (item.equalsIgnoreCase("Activo")) {
                    badge.getStyleClass().add("kubata-license-badge-success");
                } else if (item.equalsIgnoreCase("Disponível")
                        || item.equalsIgnoreCase("Actualização Pendente")) {
                    badge.getStyleClass().add("kubata-license-badge-warning");
                } else if (item.equalsIgnoreCase("Erro") || item.equalsIgnoreCase("Inactivo")) {
                    badge.getStyleClass().add("kubata-license-badge-danger");
                } else {
                    badge.getStyleClass().add("kubata-license-badge-neutral");
                }
                setGraphic(badge);
                setAlignment(Pos.CENTER);
            }
        });
        colStatus.setPrefWidth(110);

        TableColumn<ModuloSistema, String> colValidity = new TableColumn<>("Validade Licença");
        colValidity.setCellValueFactory(cell -> {
            LocalDateTime val = cell.getValue().getLicencaValidade();
            if (val != null) {
                return new SimpleStringProperty(val.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")));
            }
            boolean hasKey = cell.getValue().getLicencaChave() != null && !cell.getValue().getLicencaChave().isBlank();
            return new SimpleStringProperty(hasKey ? "Perpétua" : "—");
        });
        colValidity.setPrefWidth(110);

        TableColumn<ModuloSistema, Void> colActions = new TableColumn<>("Ações");
        colActions.setCellFactory(column -> new TableCell<>() {
            private final Button actionButton = new Button();

            {
                actionButton.getStyleClass().add("button-outlined");
                actionButton.setOnAction(e -> {
                    ModuloSistema selected = getTableView().getItems().get(getIndex());
                    if (selected == null) {
                        return;
                    }
                    boolean installed = selected.getEstado() == ModuloSistema.EstadoModulo.ACTIVO
                            && selected.getInstaladoEm() != null;
                    openModuleInstallation(selected, installed);
                });
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || getIndex() < 0 || getIndex() >= getTableView().getItems().size()) {
                    setGraphic(null);
                    return;
                }
                ModuloSistema modulo = getTableView().getItems().get(getIndex());
                boolean installed = modulo.getEstado() == ModuloSistema.EstadoModulo.ACTIVO
                        && modulo.getInstaladoEm() != null;
                boolean licensed = isModuloNaEdicaoAtiva(modulo);
                actionButton.setText(installed ? "Reinicializar" : (licensed ? "Instalar" : "Sem licença"));
                actionButton.setDisable(!installed && !licensed);
                actionButton.setGraphic(IconUtils.icon(
                        installed ? Feather.REFRESH_CW : (licensed ? Feather.PLAY_CIRCLE : Feather.LOCK), 12));
                setGraphic(actionButton);
                setAlignment(Pos.CENTER);
            }
        });
        colActions.setPrefWidth(125);

        modulesTable.getColumns().addAll(
                colModule, colCode, colVersion, colEdition, colViews,
                colRuntime, colStatus, colValidity, colActions
        );

        Label footer = new Label(
                "Os módulos são componentes reais do Kubata. A disponibilidade é controlada pela edição activa "
                        + "(Starter / POS / Professional) e sincronizada com adm_modulo_sistema."
        );
        footer.getStyleClass().add("text-muted");
        footer.setWrapText(true);

        content.getChildren().addAll(kpis, filterBar, modulesTable, footer);
        VBox.setVgrow(modulesTable, Priority.ALWAYS);
        return content;
    }

    private VBox createMiniKpi(String title, Feather icon, Label value) {
        VBox card = new VBox(2);
        card.getStyleClass().add("kubata-licenses-kpi");
        card.setPadding(new Insets(10, 14, 10, 14));
        card.setMinWidth(155);
        HBox.setHgrow(card, Priority.ALWAYS);

        HBox line = new HBox(6, new Label("", IconUtils.icon(icon, 13)), new Label(title));
        line.setAlignment(Pos.CENTER_LEFT);
        line.getChildren().get(0).getStyleClass().add("kubata-licenses-kpi-icon");
        line.getChildren().get(1).getStyleClass().add("kubata-licenses-kpi-title");

        value.getStyleClass().add("kubata-licenses-kpi-value");
        card.getChildren().addAll(line, value);
        return card;
    }

    private boolean isModuloNaEdicaoAtiva(ModuloSistema modulo) {
        if (modulo == null || modulo.getCodigo() == null) {
            return false;
        }
        String canonico = LicencaEdicaoService.normalizarCodigoModulo(modulo.getCodigo());
        return Boolean.TRUE.equals(modulosNaEdicaoAtiva.get(canonico));
    }

    private void applyModulesFilter() {
        if (modulesTable == null) {
            return;
        }
        String q = modulesSearchField == null ? "" : modulesSearchField.getText().trim().toLowerCase(Locale.ROOT);
        String filter = modulesFilterBox == null ? "Todos" : modulesFilterBox.getValue();

        modulesTable.setFilter(m -> {
            if (m == null) {
                return false;
            }
            boolean textOk = q.isBlank()
                    || (m.getNome() != null && m.getNome().toLowerCase(Locale.ROOT).contains(q))
                    || (m.getCodigo() != null && m.getCodigo().toLowerCase(Locale.ROOT).contains(q))
                    || (m.getVersao() != null && m.getVersao().toLowerCase(Locale.ROOT).contains(q));

            boolean stateOk = switch (filter) {
                case "Incluídos na edição" -> isModuloNaEdicaoAtiva(m);
                case "Bloqueados pela edição" -> !isModuloNaEdicaoAtiva(m);
                case "Activos" -> m.getEstado() == ModuloSistema.EstadoModulo.ACTIVO;
                case "Inactivos" -> m.getEstado() == ModuloSistema.EstadoModulo.INACTIVO;
                case "No Runtime" -> moduleRegistry.isModuleRegistered(m.getCodigo());
                default -> true;
            };
            return textOk && stateOk;
        });
    }

    private void sincronizarModulosComEdicao() {
        int[] alterados = {0};
        persistenceService.executeAsync(
                () -> alterados[0] = licencaEdicaoService.sincronizarModulosSistemaComEdicaoAtiva(),
                "MODULE_SYNC_EDITION",
                "LICENCAS",
                "Sincronização de módulos com a edição activa",
                () -> Platform.runLater(() -> {
                    refreshAll();
                    notificationService.showSuccess(
                            "Módulos sincronizados",
                            "Edição " + LicencaEdicaoService.nomeAmigavelEdicao(licencaEdicaoService.edicaoAtiva())
                                    + " aplicada. Registos actualizados: " + alterados[0] + "."
                    );
                })
        );
    }

    private void synchronizeModules() {
        persistenceService.executeAsync(
                () -> moduleInstallationService.synchronizeCatalog(),
                "MODULE_SYNC",
                "MODULE",
                "Sincronização do catálogo de módulos Kubata com o ModuleRegistry",
                this::refreshAll
        );
    }

    private void openModuleInstallation(ModuloSistema modulo, boolean installed) {
        if (modulo == null) {
            return;
        }

        String action = installed ? "reinicializar" : "instalar e inicializar";
        String details =
                "Módulo: " + modulo.getNome() + "\n"
                        + "Código: " + modulo.getCodigo() + "\n"
                        + "Versão: " + modulo.getVersao() + "\n\n"
                        + "A operação será executada contra o módulo real registado no ModuleRegistry. "
                        + "Depois da inicialização, o estado será persistido em adm_modulo_sistema.";

        modalManager.showConfirmModal(
                new Label(details),
                "Confirmar " + action.substring(0, 1).toUpperCase() + action.substring(1),
                () -> persistenceService.executeAsync(
                        () -> {
                            if (installed) {
                                moduleInstallationService.initializeInstalledModule(modulo.getCodigo());
                            } else {
                                moduleInstallationService.installAndInitialize(modulo.getCodigo());
                            }
                        },
                        installed ? "MODULE_REINIT" : "MODULE_INSTALL",
                        "MODULE",
                        (installed ? "Reinicialização" : "Instalação")
                                + " do módulo " + modulo.getCodigo(),
                        this::refreshAll
                ),
                null
        );
    }

    private Node buildDatabaseTab() {
        VBox content = new VBox(16);
        content.setPadding(new Insets(20));

        HBox heading = new HBox(10);
        heading.setAlignment(Pos.CENTER_LEFT);

        VBox headingText = new VBox(2);
        Label title = new Label(
                "Manutenção da Base de Dados",
                IconUtils.icon(Feather.DATABASE, 16)
        );
        title.getStyleClass().add("h4");

        Label subtitle = new Label(
                "Monitorização da ligação, versão do schema, migrações Flyway e histórico da estrutura de dados."
        );
        subtitle.getStyleClass().add("text-muted");
        subtitle.setWrapText(true);

        headingText.getChildren().addAll(title, subtitle);

        Region headingSpacer = new Region();
        HBox.setHgrow(headingSpacer, Priority.ALWAYS);

        Button btnTestConnection = new Button(
                "Testar Ligação",
                IconUtils.icon(Feather.DISC, 13)
        );
        btnTestConnection.getStyleClass().add("button-outlined");
        btnTestConnection.setOnAction(e -> testDatabaseConnection());

        Button btnRefreshDatabase = new Button(
                "Actualizar",
                IconUtils.icon(Feather.REFRESH_CW, 13)
        );
        btnRefreshDatabase.getStyleClass().add("button-outlined");
        btnRefreshDatabase.setOnAction(e -> refreshAll());

        heading.getChildren().addAll(
                headingText,
                headingSpacer,
                btnTestConnection,
                btnRefreshDatabase
        );

        HBox stats = new HBox(12);
        databaseNameValue = createValueLabel("A carregar...");
        schemaVersionValue = createValueLabel("A carregar...");
        lastBackupValue = createValueLabel("A carregar...");

        stats.getChildren().addAll(
                createStatCard("Base de Dados", databaseNameValue, Feather.DATABASE),
                createStatCard("Schema Version", schemaVersionValue, Feather.HASH),
                createStatCard("Último Backup", lastBackupValue, Feather.ARCHIVE)
        );
        stats.getChildren().forEach(card -> HBox.setHgrow(card, Priority.ALWAYS));

        VBox migrationBox = new VBox(10);
        migrationBox.getStyleClass().add("card");
        migrationBox.setPadding(new Insets(15));

        Label migrationTitle = new Label(
                "Migrações da Base de Dados",
                IconUtils.icon(Feather.GIT_COMMIT, 14)
        );
        migrationTitle.getStyleClass().add("h4");

        HBox migrationAction = new HBox(12);
        migrationAction.setAlignment(Pos.CENTER_LEFT);

        migrationStatusLabel = new Label("A verificar migrações...");
        migrationStatusLabel.getStyleClass().add("text-muted");
        migrationStatusLabel.setWrapText(true);

        Region migrationSpacer = new Region();
        HBox.setHgrow(migrationSpacer, Priority.ALWAYS);

        btnApplyMigrations = new Button(
                "Aplicar Pendentes",
                IconUtils.icon(Feather.DOWNLOAD_CLOUD, 12)
        );
        btnApplyMigrations.getStyleClass().add("button-primary");
        btnApplyMigrations.setOnAction(e -> updateDatabaseSchema());

        migrationAction.getChildren().addAll(
                migrationStatusLabel,
                migrationSpacer,
                btnApplyMigrations
        );

        migrationBox.getChildren().addAll(
                migrationTitle,
                new Separator(),
                migrationAction
        );

        AdvancedTableView<DatabaseUpdate> table = new AdvancedTableView<>(updates);
        TableUtils.standardize(table);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.getColumns().add(
                TableUtils.createTextColumn(
                        "Script / Migração",
                        u -> new SimpleStringProperty(u.getValue().getName())
                )
        );
        table.getColumns().add(
                TableUtils.createTextColumn(
                        "Data",
                        u -> new SimpleStringProperty(u.getValue().getDate())
                )
        );
        TableColumn<DatabaseUpdate, String> colMigStatus = new TableColumn<>("Estado");
        colMigStatus.setCellValueFactory(u -> new SimpleStringProperty(u.getValue().getStatus()));
        colMigStatus.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    return;
                }
                String lower = item.toLowerCase(Locale.ROOT);
                String badgeClass = (lower.contains("success") || lower.contains("baseline"))
                        ? "kubata-license-badge-success"
                        : (lower.contains("pending")
                                ? "kubata-license-badge-warning"
                                : (lower.contains("fail") || lower.contains("missing")
                                        ? "kubata-license-badge-danger"
                                        : "kubata-license-badge-neutral"));
                Label badge = new Label(item);
                badge.getStyleClass().addAll("kubata-license-badge", badgeClass);
                setGraphic(badge);
                setAlignment(Pos.CENTER);
            }
        });
        colMigStatus.setPrefWidth(130);
        table.getColumns().add(colMigStatus);
        VBox.setVgrow(table, Priority.ALWAYS);

        HBox schemaActions = new HBox(10);
        schemaActions.setAlignment(Pos.CENTER_LEFT);

        Button btnUpdateSchema = new Button(
                "Actualizar Estrutura da Base de Dados",
                IconUtils.icon(Feather.REFRESH_CW, 14)
        );
        btnUpdateSchema.getStyleClass().add("button-primary");
        btnUpdateSchema.setOnAction(e -> updateDatabaseSchema());

        Button btnCheckUpdates = new Button(
                "Verificar Pendências",
                IconUtils.icon(Feather.SEARCH, 14)
        );
        btnCheckUpdates.getStyleClass().add("button-outlined");
        btnCheckUpdates.setOnAction(e -> checkForUpdates());

        schemaActions.getChildren().addAll(btnUpdateSchema, btnCheckUpdates);

        VBox tableStatsBox = new VBox(10);
        tableStatsBox.getStyleClass().add("card");
        tableStatsBox.setPadding(new Insets(15));

        Label lblTableStats = new Label(
                "Tabelas e Índices",
                IconUtils.icon(Feather.BAR_CHART_2, 14)
        );
        lblTableStats.getStyleClass().add("h4");

        Label tableStatsHint = new Label(
                "Contagem real de registos e índices obtida através dos metadados JDBC."
        );
        tableStatsHint.getStyleClass().add("text-muted");

        AdvancedTableView<DatabaseTable> tableStats = new AdvancedTableView<>(dbTables);
        TableUtils.standardize(tableStats);
        tableStats.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        tableStats.getColumns().add(
                TableUtils.createTextColumn(
                        "Tabela",
                        t -> new SimpleStringProperty(t.getValue().getName())
                )
        );
        tableStats.getColumns().add(
                TableUtils.createTextColumn(
                        "Registos",
                        t -> new SimpleStringProperty(t.getValue().getRows())
                )
        );
        tableStats.getColumns().add(
                TableUtils.createTextColumn(
                        "Tamanho",
                        t -> new SimpleStringProperty(t.getValue().getSize())
                )
        );
        tableStats.getColumns().add(
                TableUtils.createTextColumn(
                        "Índices",
                        t -> new SimpleStringProperty(t.getValue().getIndexes())
                )
        );
        tableStats.setPrefHeight(260);

        tableStatsBox.getChildren().addAll(
                lblTableStats,
                tableStatsHint,
                new Separator(),
                tableStats
        );

        content.getChildren().addAll(
                heading,
                stats,
                migrationBox,
                new Label("Histórico de Migrações"),
                table,
                schemaActions,
                tableStatsBox
        );

        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setFitToHeight(false);
        scroll.setStyle("-fx-background-color: transparent;");
        return scroll;
    }

    private Node buildApiTab() {
        VBox content = new VBox(16);
        content.setPadding(new Insets(20));

        boolean apiEnabled = Boolean.parseBoolean(readGlobalParameter("API_ENABLED", "false"));

        HBox apiHeader = new HBox(10);
        apiHeader.setAlignment(Pos.CENTER_LEFT);
        VBox apiTitleBox = new VBox(2);
        Label apiTitle = new Label("Web API REST & Integrações", IconUtils.icon(Feather.SHARE_2, 16));
        apiTitle.getStyleClass().add("h4");
        Label apiSubtitle = new Label("Configure o endpoint local e a chave de autenticação para integrações externas com o Kubata.");
        apiSubtitle.getStyleClass().add("text-muted");
        apiSubtitle.setWrapText(true);
        apiTitleBox.getChildren().addAll(apiTitle, apiSubtitle);

        Pane apiSpacer = new Pane();
        HBox.setHgrow(apiSpacer, Priority.ALWAYS);

        Label apiBadge = new Label(apiEnabled ? "ACTIVA" : "DESACTIVADA");
        apiBadge.getStyleClass().addAll("kubata-license-badge", apiEnabled ? "kubata-license-badge-success" : "kubata-license-badge-neutral");
        apiHeader.getChildren().addAll(apiTitleBox, apiSpacer, apiBadge);

        GridPane grid = new GridPane();
        grid.setHgap(20);
        grid.setVgap(14);
        grid.getStyleClass().add("card");
        grid.setPadding(new Insets(20));

        CheckBox chkApiEnabled = new CheckBox("Activar Web API (REST)");
        chkApiEnabled.setSelected(apiEnabled);
        chkApiEnabled.selectedProperty().addListener((obs, old, sel) -> {
            apiBadge.setText(sel ? "ACTIVA" : "DESACTIVADA");
            apiBadge.getStyleClass().removeAll("kubata-license-badge-success", "kubata-license-badge-neutral");
            apiBadge.getStyleClass().add(sel ? "kubata-license-badge-success" : "kubata-license-badge-neutral");
        });

        TextField txtPort = new TextField(readGlobalParameter("API_PORT", "8080"));
        txtPort.setPrefWidth(110);

        TextField txtEndpoint = new TextField("/api/v1/kubata");
        txtEndpoint.setEditable(false);
        txtEndpoint.getStyleClass().add("text-muted");

        grid.add(new Label("Conectividade Externa (Kubata REST API)"), 0, 0, 2, 1);
        grid.add(new Separator(), 0, 1, 2, 1);
        grid.add(chkApiEnabled, 0, 2, 2, 1);
        grid.add(new Label("Porta do Serviço:"), 0, 3);
        grid.add(txtPort, 1, 3);
        grid.add(new Label("Endpoint Base:"), 0, 4);
        grid.add(txtEndpoint, 1, 4);

        // Segurança da API
        VBox securityBox = new VBox(12);
        securityBox.getStyleClass().add("card");
        securityBox.setPadding(new Insets(20));

        Label lblSec = new Label("Segurança e Autenticação", IconUtils.icon(Feather.SHIELD, 14));
        lblSec.getStyleClass().add("h4");

        TextField txtApiKey = new TextField(readGlobalParameter("API_KEY", "Não configurada"));
        txtApiKey.setEditable(false);
        txtApiKey.setStyle("-fx-font-family: 'Consolas';");
        HBox.setHgrow(txtApiKey, Priority.ALWAYS);

        Button btnCopyKey = new Button("Copiar", IconUtils.icon(Feather.COPY, 12));
        btnCopyKey.getStyleClass().add("button-outlined");
        btnCopyKey.setOnAction(e -> copiarParaClipboard(txtApiKey.getText(), "API Key copiada para a área de transferência."));

        Button btnRegen = new Button("Regenerar API Key", IconUtils.icon(Feather.REFRESH_CW, 12));
        btnRegen.getStyleClass().add("button-outlined");
        btnRegen.setOnAction(e -> {
            txtApiKey.setText(generateApiKey());
            notificationService.showInfo("API Key Regenerada", "Guarde as alterações e actualize os clientes externos.");
        });

        securityBox.getChildren().addAll(
                lblSec,
                new Label("Chave de Acesso Principal:"),
                new HBox(8, txtApiKey, btnCopyKey, btnRegen)
        );

        Button btnSaveApi = new Button("Guardar Configuração API", IconUtils.icon(Feather.SAVE, 14));
        btnSaveApi.getStyleClass().add("button-primary");
        btnSaveApi.setOnAction(e -> saveApiConfig(chkApiEnabled.isSelected(), txtPort.getText(), txtApiKey.getText()));

        content.getChildren().addAll(apiHeader, grid, securityBox, btnSaveApi);

        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background-color: transparent;");
        return scroll;
    }

    private void saveApiConfig(boolean enabled, String port, String apiKey) {
        int parsedPort;

        try {
            parsedPort = Integer.parseInt(port);
        } catch (NumberFormatException ex) {
            modalManager.alert("Configuração inválida",
                    "A porta da API deve ser numérica.",
                    "warning", null);
            return;
        }

        if (parsedPort < 1 || parsedPort > 65535) {
            modalManager.alert("Configuração inválida",
                    "A porta deve estar entre 1 e 65535.",
                    "warning", null);
            return;
        }

        persistenceService.executeAsync(() -> {
            saveGlobalParameter("API_ENABLED", String.valueOf(enabled), "BOOLEAN",
                    "Estado da Web API", "SISTEMA");
            saveGlobalParameter("API_PORT", String.valueOf(parsedPort), "INTEGER",
                    "Porta de escuta da Web API", "SISTEMA");
            saveGlobalParameter("API_KEY", apiKey == null ? "" : apiKey.trim(), "STRING",
                    "Chave principal da Web API", "SISTEMA");
        }, "API_CONFIG", "APPLICATION",
                "Configuração da Web API na porta " + parsedPort,
                this::refreshAll);
    }

    private Node buildLicenseTab() {
        VBox content = new VBox(16);
        content.setPadding(new Insets(20));

        // Banner da edição activa
        licBannerBox = new HBox(12);
        licBannerBox.setAlignment(Pos.CENTER_LEFT);
        licBannerBox.setPadding(new Insets(14, 18, 14, 18));
        licBannerBox.setStyle("-fx-background-color: #F4F9F6; -fx-background-radius: 6; -fx-border-color: #CBE2D3; -fx-border-radius: 6; -fx-border-width: 1;");

        Label bannerIcon = new Label("", IconUtils.icon(Feather.AWARD, 22));
        bannerIcon.setStyle("-fx-text-fill: -kubata-green-dark;");

        VBox bannerText = new VBox(3);
        licEditionTitle = new Label("A carregar edição...");
        licEditionTitle.setStyle("-fx-font-size: 16px; -fx-font-weight: bold;");
        licClockWarning = new Label("");
        licClockWarning.setStyle("-fx-text-fill: #B45309; -fx-font-size: 12px;");
        licClockWarning.setVisible(false);
        licClockWarning.setManaged(false);
        bannerText.getChildren().addAll(licEditionTitle, licClockWarning);

        Pane bannerSpacer = new Pane();
        HBox.setHgrow(bannerSpacer, Priority.ALWAYS);

        licStateBadge = new Label("—");
        licStateBadge.getStyleClass().addAll("kubata-license-badge", "kubata-license-badge-neutral");

        Button btnImportLic = new Button("Carregar .lic (KB2)", IconUtils.icon(Feather.UPLOAD, 13));
        btnImportLic.getStyleClass().add("button-primary");
        btnImportLic.setOnAction(e -> importLicenseFileFromAppView());

        Button btnSyncLic = new Button("Sincronizar módulos", IconUtils.icon(Feather.REFRESH_CCW, 13));
        btnSyncLic.getStyleClass().add("button-outlined");
        btnSyncLic.setOnAction(e -> sincronizarModulosComEdicao());

        licBannerBox.getChildren().addAll(bannerIcon, bannerText, bannerSpacer, licStateBadge, btnImportLic, btnSyncLic);

        // Cartões de detalhe
        licTitularValue = createValueLabel("—");
        licValidadeValue = createValueLabel("—");
        licFormatoValue = createValueLabel("—");
        licFingerprintValue = createValueLabel("—");
        licFingerprintValue.setStyle("-fx-font-family: 'Consolas'; -fx-font-size: 13px; -fx-font-weight: bold;");

        Button btnCopyFp = new Button("", IconUtils.icon(Feather.COPY, 12));
        btnCopyFp.setTooltip(new Tooltip("Copiar fingerprint da máquina"));
        btnCopyFp.getStyleClass().add("button-outlined");
        btnCopyFp.setOnAction(e -> copiarParaClipboard(licFingerprintValue.getText(), "Fingerprint copiado."));

        HBox fpBox = new HBox(8, licFingerprintValue, btnCopyFp);
        fpBox.setAlignment(Pos.CENTER_LEFT);
        VBox fpCard = new VBox(5, createCardLabel("Fingerprint da Máquina", Feather.CPU), fpBox);
        fpCard.getStyleClass().add("card");
        fpCard.setPadding(new Insets(14));
        HBox.setHgrow(fpCard, Priority.ALWAYS);

        HBox infoRow = new HBox(12,
                createStatCard("Titular", licTitularValue, Feather.USER),
                createStatCard("Validade", licValidadeValue, Feather.CALENDAR),
                createStatCard("Formato", licFormatoValue, Feather.SHIELD),
                fpCard
        );
        infoRow.getChildren().forEach(n -> HBox.setHgrow(n, Priority.ALWAYS));

        // Limites comerciais com barras de progresso
        VBox limitsCard = new VBox(12);
        limitsCard.getStyleClass().add("card");
        limitsCard.setPadding(new Insets(16));
        Label limitsTitle = new Label("Limites Comerciais da Licença", IconUtils.icon(Feather.SLIDERS, 14));
        limitsTitle.getStyleClass().add("h4");

        licEmpresasLabel = new Label("Empresas: —");
        licEmpresasBar = new ProgressBar(0);
        licEmpresasBar.setMaxWidth(Double.MAX_VALUE);
        VBox empBox = new VBox(4, licEmpresasLabel, licEmpresasBar);
        HBox.setHgrow(empBox, Priority.ALWAYS);

        licUsersLabel = new Label("Utilizadores: —");
        licUsersBar = new ProgressBar(0);
        licUsersBar.setMaxWidth(Double.MAX_VALUE);
        VBox usrBox = new VBox(4, licUsersLabel, licUsersBar);
        HBox.setHgrow(usrBox, Priority.ALWAYS);

        HBox barsRow = new HBox(20, empBox, usrBox);
        limitsCard.getChildren().addAll(limitsTitle, new Separator(), barsRow);

        // Matriz de módulos da edição
        VBox matrixCard = new VBox(12);
        matrixCard.getStyleClass().add("card");
        matrixCard.setPadding(new Insets(16));
        Label matrixTitle = new Label("Módulos da Edição Activa", IconUtils.icon(Feather.LAYERS, 14));
        matrixTitle.getStyleClass().add("h4");
        Label matrixHint = new Label("Estado em tempo real de cada módulo do ecossistema Kubata consoante a licença activa (emitida pelo Kubata Licença).");
        matrixHint.getStyleClass().add("text-muted");
        matrixHint.setWrapText(true);

        licModulesFlow = new FlowPane(10, 10);
        matrixCard.getChildren().addAll(matrixTitle, matrixHint, new Separator(), licModulesFlow);

        content.getChildren().addAll(licBannerBox, infoRow, limitsCard, matrixCard);

        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background-color: transparent;");
        return scroll;
    }

    private Label createCardLabel(String title, Feather icon) {
        Label label = new Label(title, IconUtils.icon(icon, 12));
        label.getStyleClass().add("text-muted");
        return label;
    }

    private void importLicenseFileFromAppView() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Carregar ficheiro de licença (.lic) emitido pelo Kubata Licença");
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Ficheiro de licença (*.lic)", "*.lic"),
                new FileChooser.ExtensionFilter("Todos os ficheiros (*.*)", "*.*")
        );
        File file = chooser.showOpenDialog(getScene() != null ? getScene().getWindow() : null);
        if (file == null) {
            return;
        }
        try {
            String chave = Files.readString(file.toPath(), StandardCharsets.UTF_8).trim();
            LicencaChaveV2.ResultadoValidacao res = licencaEdicaoService.validarChaveDetalhada(chave, LocalDate.now());
            if (!res.valida() || res.payload() == null) {
                modalManager.alert("Licença inválida",
                        res.motivo() == null ? "A chave do ficheiro é inválida ou expirou." : res.motivo(),
                        "warning", null);
                return;
            }
            LicencaChaveV2.LicencaPayload p = res.payload();
            List<String> mods = (p.modulos() == null || p.modulos().isEmpty())
                    ? LicencaEdicaoService.modulosPadraoDaEdicao(p.edicao())
                    : p.modulos();
            String msg = "Edição: " + LicencaEdicaoService.nomeAmigavelEdicao(p.edicao())
                    + "\nTitular: " + (isBlank(p.titular()) ? "—" : p.titular())
                    + "\nValidade: " + (p.validade() == null ? "Perpétua" : p.validade().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")))
                    + "\nMódulos: " + String.join(", ", mods)
                    + "\n\nActivar esta licença e sincronizar os módulos agora?";
            modalManager.showConfirm("Activar licença (" + res.formato() + ")", msg, () ->
                    persistenceService.executeAsync(
                            () -> licencaEdicaoService.ativarComChave(chave, LocalDate.now()),
                            "APP_LICENCA_IMPORT",
                            "LICENCAS",
                            "Activação de licença via Gestão da Aplicação (" + p.edicao() + ")",
                            () -> Platform.runLater(() -> {
                                refreshAll();
                                notificationService.showSuccess(
                                        "Licença activada",
                                        LicencaEdicaoService.nomeAmigavelEdicao(p.edicao())
                                                + " activada. Os módulos foram actualizados."
                                );
                            })
                    )
            );
        } catch (Exception ex) {
            modalManager.alert("Erro ao ler ficheiro", ex.getMessage(), "warning", null);
        }
    }

    private void copiarParaClipboard(String texto, String msgOk) {
        if (isBlank(texto) || "—".equals(texto.trim())) {
            return;
        }
        ClipboardContent cc = new ClipboardContent();
        cc.putString(texto.trim());
        Clipboard.getSystemClipboard().setContent(cc);
        notificationService.showSuccess("Copiado", msgOk);
    }

    private void refreshLicenseDashboard(LicencaEdicaoService.ResumoEstado resumo,
                                         LicencaLimitesService.EstadoLimites limites,
                                         Map<String, Boolean> mapaModulos) {
        String nomeEdicao = LicencaEdicaoService.nomeAmigavelEdicao(resumo.edicao());
        String estadoTxt = switch (resumo.estado()) {
            case VALIDA -> "VÁLIDA";
            case A_EXPIRAR -> "A EXPIRAR (" + resumo.diasRestantes() + "D)";
            case EXPIRADA -> "EXPIRADA";
            case INVALIDA -> "INVÁLIDA";
            case SEM_LICENCA -> "SEM LICENÇA";
            default -> resumo.estado().name();
        };
        String badgeClass = switch (resumo.estado()) {
            case VALIDA -> "kubata-license-badge-success";
            case A_EXPIRAR -> "kubata-license-badge-warning";
            case EXPIRADA, INVALIDA -> "kubata-license-badge-danger";
            default -> "kubata-license-badge-neutral";
        };
        String bannerColors = switch (resumo.estado()) {
            case VALIDA -> "-fx-background-color: #F1F8F4; -fx-border-color: #B7DEC5;";
            case A_EXPIRAR -> "-fx-background-color: #FFF9EE; -fx-border-color: #F1D398;";
            case EXPIRADA, INVALIDA -> "-fx-background-color: #FDF2F2; -fx-border-color: #EBC1C1;";
            default -> "-fx-background-color: #F5F6F7; -fx-border-color: #D6DBE0;";
        };

        if (toolbarEditionBadge != null) {
            toolbarEditionBadge.setText(nomeEdicao);
            toolbarEditionBadge.getStyleClass().removeAll("kubata-license-badge-success", "kubata-license-badge-warning",
                    "kubata-license-badge-danger", "kubata-license-badge-neutral");
            toolbarEditionBadge.getStyleClass().add(resumo.configurada() ? "kubata-license-badge-success" : "kubata-license-badge-neutral");
        }
        if (toolbarStateBadge != null) {
            toolbarStateBadge.setText(estadoTxt);
            toolbarStateBadge.getStyleClass().removeAll("kubata-license-badge-success", "kubata-license-badge-warning",
                    "kubata-license-badge-danger", "kubata-license-badge-neutral");
            toolbarStateBadge.getStyleClass().add(badgeClass);
        }

        if (licBannerBox != null) {
            licBannerBox.setStyle(bannerColors + " -fx-background-radius: 6; -fx-border-radius: 6; -fx-border-width: 1;");
        }
        if (licEditionTitle != null) {
            licEditionTitle.setText(nomeEdicao);
        }
        if (licStateBadge != null) {
            licStateBadge.setText(estadoTxt);
            licStateBadge.getStyleClass().removeAll("kubata-license-badge-success", "kubata-license-badge-warning",
                    "kubata-license-badge-danger", "kubata-license-badge-neutral");
            licStateBadge.getStyleClass().add(badgeClass);
        }
        if (licClockWarning != null) {
            boolean showWarn = !limites.relogioValido();
            licClockWarning.setText(showWarn ? "⚠ " + limites.mensagemRelogio() : "");
            licClockWarning.setVisible(showWarn);
            licClockWarning.setManaged(showWarn);
        }
        if (licTitularValue != null) {
            licTitularValue.setText(isBlank(resumo.titular()) ? "—" : resumo.titular());
        }
        if (licValidadeValue != null) {
            licValidadeValue.setText(resumo.validade() == null
                    ? (resumo.configurada() ? "Perpétua" : "—")
                    : resumo.validade().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")));
        }
        if (licFormatoValue != null) {
            licFormatoValue.setText(isBlank(resumo.formato()) ? "—" : resumo.formato());
        }
        if (licFingerprintValue != null) {
            licFingerprintValue.setText(isBlank(resumo.fingerprintLocal()) ? "—" : resumo.fingerprintLocal());
        }

        if (licEmpresasLabel != null && licEmpresasBar != null) {
            String maxE = limites.limiteEmpresas() == null ? "Ilimitadas" : String.valueOf(limites.limiteEmpresas());
            licEmpresasLabel.setText("Empresas: " + limites.empresasAtuais() + " / " + maxE);
            licEmpresasBar.setProgress(limites.limiteEmpresas() == null || limites.limiteEmpresas() <= 0
                    ? 0.0
                    : Math.min(1.0, (double) limites.empresasAtuais() / limites.limiteEmpresas()));
        }
        if (licUsersLabel != null && licUsersBar != null) {
            String maxU = limites.limiteUtilizadores() == null ? "Ilimitados" : String.valueOf(limites.limiteUtilizadores());
            licUsersLabel.setText("Utilizadores: " + limites.utilizadoresAtuais() + " / " + maxU);
            licUsersBar.setProgress(limites.limiteUtilizadores() == null || limites.limiteUtilizadores() <= 0
                    ? 0.0
                    : Math.min(1.0, (double) limites.utilizadoresAtuais() / limites.limiteUtilizadores()));
        }

        if (licModulesFlow != null) {
            licModulesFlow.getChildren().clear();
            for (LicencaEdicaoService.ModuloEdicaoDef def : LicencaEdicaoService.CATALOGO_MODULOS_EDICAO) {
                boolean ativo = resumo.configurada() && Boolean.TRUE.equals(mapaModulos.get(def.codigo()));
                Label chipIcon = new Label("", IconUtils.icon(ativo ? Feather.CHECK_CIRCLE : Feather.LOCK, 12));
                Label chipText = new Label(def.nome() + " (" + def.codigo() + ")");
                chipText.setStyle("-fx-font-weight: bold; -fx-font-size: 12px;");
                HBox chip = new HBox(6, chipIcon, chipText);
                chip.setAlignment(Pos.CENTER_LEFT);
                chip.setPadding(new Insets(7, 12, 7, 12));
                chip.setStyle(ativo
                        ? "-fx-background-color: #EBF6EF; -fx-border-color: #B7DEC5; -fx-border-radius: 16; -fx-background-radius: 16;"
                        : "-fx-background-color: #F3F4F6; -fx-border-color: #D1D5DB; -fx-border-radius: 16; -fx-background-radius: 16; -fx-opacity: 0.78;");
                licModulesFlow.getChildren().add(chip);
            }
        }
    }

    private VBox createStatCard(String title, Label value, Feather icon) {
        VBox box = new VBox(5);
        box.getStyleClass().add("card");
        box.setPrefWidth(220);
        box.setMaxWidth(Double.MAX_VALUE);

        Label titleLabel = new Label(title, IconUtils.icon(icon, 12));
        titleLabel.getStyleClass().add("text-muted");

        box.getChildren().addAll(titleLabel, value);
        return box;
    }

    private Label createValueLabel(String value) {
        Label label = new Label(value);
        label.setStyle("-fx-font-weight: bold; -fx-font-size: 14px;");
        label.setWrapText(true);
        return label;
    }

    private void refreshAll() {
        persistenceService.executeAsync(() -> {
            List<ModuloSistema> mods = moduleInstallationService.synchronizeCatalog();
            List<DatabaseUpdate> migrationRows = loadMigrationHistory();
            List<DatabaseTable> tableRows = loadDatabaseTables();
            DatabaseSummary summary = loadDatabaseSummary();
            LicencaEdicaoService.ResumoEstado resumoLic = licencaEdicaoService.resumoEstado(LocalDate.now());
            LicencaLimitesService.EstadoLimites limitesLic = licencaLimitesService.estadoAtual(LocalDate.now());
            Map<String, Boolean> mapaLic = licencaEdicaoService.mapaModulosDaEdicao(resumoLic.edicao());

            Platform.runLater(() -> {
                modulosNaEdicaoAtiva = mapaLic;
                modulos.setAll(mods);
                if (modulesTable != null) {
                    modulesTable.refresh();
                }
                applyModulesFilter();

                if (modKpiTotal != null) {
                    modKpiTotal.setText(String.valueOf(mods.size()));
                }
                if (modKpiEdition != null) {
                    long inEdition = mods.stream().filter(this::isModuloNaEdicaoAtiva).count();
                    modKpiEdition.setText(String.valueOf(inEdition));
                }
                if (modKpiRuntime != null) {
                    long inRuntime = mods.stream().filter(m -> moduleRegistry.isModuleRegistered(m.getCodigo())).count();
                    modKpiRuntime.setText(String.valueOf(inRuntime));
                }
                if (modKpiInstalled != null) {
                    long activeCount = mods.stream()
                            .filter(m -> m.getEstado() == ModuloSistema.EstadoModulo.ACTIVO)
                            .count();
                    modKpiInstalled.setText(String.valueOf(activeCount));
                }

                updates.setAll(migrationRows);
                dbTables.setAll(tableRows);
                refreshLicenseDashboard(resumoLic, limitesLic, mapaLic);

                if (databaseNameValue != null) {
                    databaseNameValue.setText(summary.databaseName());
                }
                if (schemaVersionValue != null) {
                    schemaVersionValue.setText(summary.schemaVersion());
                }
                if (lastBackupValue != null) {
                    lastBackupValue.setText(summary.lastBackup());
                }
                if (migrationStatusLabel != null) {
                    migrationStatusLabel.setText(summary.pendingMigrations() == 0
                            ? "A base de dados está actualizada. Não existem migrações pendentes."
                            : summary.pendingMigrations() + " migração(ões) pendente(s) disponível(eis) para aplicação.");
                }
                if (btnApplyMigrations != null) {
                    btnApplyMigrations.setDisable(summary.pendingMigrations() == 0);
                }
            });
        }, "APP_REFRESH", "APPLICATION",
                "Atualização de dados de engenharia e infraestrutura", null);
    }

    private void initializeModule(ModuloSistema modulo) {
        if (modulo == null) {
            return;
        }

        boolean installed = modulo.getEstado() == ModuloSistema.EstadoModulo.ACTIVO
                && modulo.getInstaladoEm() != null;

        openModuleInstallation(modulo, installed);
    }

    private DatabaseSummary loadDatabaseSummary() {
        String databaseName = "Indisponível";
        String schemaVersion = "Indisponível";

        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData meta = connection.getMetaData();

            String product = meta.getDatabaseProductName();
            String version = meta.getDatabaseProductVersion();
            String catalog = connection.getCatalog();
            String schema = connection.getSchema();

            String location = !isBlank(catalog)
                    ? catalog
                    : (!isBlank(schema) ? schema : meta.getURL());

            databaseName = product + (isBlank(location) ? "" : " · " + location);
            if (!isBlank(version)) {
                databaseName = databaseName + " (" + version + ")";
            }
        } catch (Exception ex) {
            databaseName = "Erro: " + ex.getClass().getSimpleName();
        }

        Flyway flyway = flywayProvider.getIfAvailable();
        int pendingMigrations = 0;

        if (flyway != null) {
            MigrationInfo current = flyway.info().current();
            MigrationInfo[] pending = flyway.info().pending();

            pendingMigrations = pending == null ? 0 : pending.length;

            if (current != null && current.getVersion() != null) {
                schemaVersion = String.valueOf(current.getVersion());
                if (!isBlank(current.getDescription())) {
                    schemaVersion += " · " + current.getDescription();
                }
            } else {
                schemaVersion = "Nenhuma migração aplicada";
            }
        }

        String lastBackup = "Nunca";
        try {
            lastBackup = backupRecordRepository
                    .findTopByStatusOrderByStartTimeDesc(
                            ao.allon.kubata.core.domain.BackupRecord.BackupStatus.COMPLETED
                    )
                    .map(record -> record.getEndTime() != null
                            ? record.getEndTime().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))
                            : record.getStartTime() != null
                                    ? record.getStartTime().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))
                                    : "Sem data")
                    .orElse("Nunca");
        } catch (Exception ignored) {
            // A manutenção da BD continua disponível mesmo que o histórico de backups não esteja acessível.
        }

        return new DatabaseSummary(databaseName, schemaVersion, lastBackup, pendingMigrations);
    }

    private void testDatabaseConnection() {
        persistenceService.executeAsync(() -> {
            if (dataSource == null) {
                throw new IllegalStateException("DataSource não está disponível.");
            }

            try (Connection connection = dataSource.getConnection();
                 Statement statement = connection.createStatement();
                 ResultSet rs = statement.executeQuery("SELECT 1")) {

                if (!rs.next()) {
                    throw new SQLException("A ligação não devolveu um resultado.");
                }

                DatabaseMetaData meta = connection.getMetaData();
                String message = meta.getDatabaseProductName()
                        + " "
                        + meta.getDatabaseProductVersion();

                Platform.runLater(() -> notificationService.showSuccess(
                        "Ligação à BD OK",
                        "A ligação foi validada com sucesso. Motor: " + message
                ));
            } catch (Exception ex) {
                Platform.runLater(() -> notificationService.showWarning(
                        "Falha na ligação à BD",
                        ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage()
                ));
            }
        }, "DB_CONNECTION_TEST", "APPLICATION",
                "Teste de conectividade da base de dados", null);
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private void updateDatabaseSchema() {
        modalManager.showConfirmModal(
                new Label(
                        "Aplicar agora todas as migrações Flyway pendentes?\n\n"
                                + "A operação será executada em segundo plano e registada no histórico."
                ),
                "Atualizar Estrutura da Base de Dados",
                () -> persistenceService.executeAsync(() -> {
                    Flyway flyway = flywayProvider.getIfAvailable();

                    if (flyway == null) {
                        throw new IllegalStateException(
                                "Flyway não está disponível nesta configuração da aplicação.");
                    }

                    flyway.migrate();
                },
                "DB_MIGRATE",
                "Aplicação manual das migrações Flyway",
                this::refreshAll),
                null
        );
    }

    private void checkForUpdates() {
        persistenceService.executeAsync(() -> {
            Flyway flyway = flywayProvider.getIfAvailable();
            if (flyway == null) {
                throw new IllegalStateException("Flyway não está disponível.");
            }

            MigrationInfo[] pending = flyway.info().pending();

            Platform.runLater(() -> {
                if (pending.length == 0) {
                    notificationService.showSuccess(
                            "Sistema Atualizado",
                            "Não existem migrações pendentes para a base de dados.");
                } else {
                    notificationService.showInfo(
                            "Atualizações Disponíveis",
                            pending.length + " migração(ões) pendente(s). Aceda a «Manutenção BD» para aplicar.");
                }
            });
        }, "DB_UPDATE_CHECK", "APPLICATION",
                "Verificação de migrações pendentes", null);
    }

    // Classes Auxiliares
    public static class DatabaseUpdate {
        private final String name, date, status;
        public DatabaseUpdate(String n, String d, String s) { this.name = n; this.date = d; this.status = s; }
        public String getName() { return name; }
        public String getDate() { return date; }
        public String getStatus() { return status; }
    }

    private record DatabaseSummary(
            String databaseName,
            String schemaVersion,
            String lastBackup,
            int pendingMigrations
    ) {}

    public static class DatabaseTable {
        private final String name, rows, size, indexes;
        public DatabaseTable(String n, String r, String s, String i) {
            this.name = n; this.rows = r; this.size = s; this.indexes = i;
        }
        public String getName() { return name; }
        public String getRows() { return rows; }
        public String getSize() { return size; }
        public String getIndexes() { return indexes; }
    }
    private void saveGlobalParameter(String key,
                                     String value,
                                     String type,
                                     String description,
                                     String group) {
        ParametroSistema parametro = parametroRepository
                .findByChaveAndEmpresaIdIsNull(key)
                .orElseGet(ParametroSistema::new);

        parametro.setEmpresa(null);
        parametro.setChave(key);
        parametro.setValor(value);
        parametro.setTipoValor(type);
        parametro.setDescricao(description);
        parametro.setGrupo(group);
        parametro.setEditavel(true);
        parametro.setAtualizadoEm(LocalDateTime.now());
        parametro.setAtualizadoPor("Kubata Administrator");

        parametroRepository.save(parametro);
    }

    private List<DatabaseUpdate> loadMigrationHistory() {
        Flyway flyway = flywayProvider.getIfAvailable();
        if (flyway == null) {
            return List.of(new DatabaseUpdate(
                    "Flyway",
                    LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE),
                    "Indisponível"
            ));
        }

        return java.util.Arrays.stream(flyway.info().all())
                .filter(info -> info != null && info.getVersion() != null)
                .sorted(java.util.Comparator.comparing(
                        MigrationInfo::getInstalledRank,
                        java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder())
                ))
                .map(info -> new DatabaseUpdate(
                        String.valueOf(info.getVersion()) + " - " + info.getDescription(),
                        info.getInstalledOn() != null
                                ? info.getInstalledOn().toInstant()
                                        .atZone(java.time.ZoneId.systemDefault())
                                        .toLocalDateTime()
                                        .format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))
                                : "—",
                        info.getState() != null ? info.getState().getDisplayName() : "Desconhecido"
                ))
                .collect(Collectors.toList());
    }

    private List<DatabaseTable> loadDatabaseTables() {
        if (dataSource == null) {
            return List.of();
        }

        List<DatabaseTable> rows = new java.util.ArrayList<>();

        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData meta = connection.getMetaData();

            try (ResultSet tables = meta.getTables(null, null, "%", new String[]{"TABLE"})) {
                while (tables.next() && rows.size() < 100) {
                    String name = tables.getString("TABLE_NAME");

                    if (name == null || name.isBlank() || name.startsWith("sqlite_")
                            || name.startsWith("flyway_")) {
                        continue;
                    }

                    long rowCount = countRows(connection, name);
                    int indexCount = countIndexes(meta, name);

                    rows.add(new DatabaseTable(
                            name,
                            String.valueOf(rowCount),
                            "N/D",
                            String.valueOf(indexCount)
                    ));
                }
            }
        } catch (Exception ex) {
            notificationService.showWarning(
                    "Metadados da base de dados",
                    "Não foi possível obter todas as estatísticas: " + ex.getMessage()
            );
        }

        return rows;
    }

    private long countRows(Connection connection, String tableName) {
        String identifier = "\"" + tableName.replace("\"", "\"\"") + "\"";

        try (Statement statement = connection.createStatement();
             var rs = statement.executeQuery(
                     "SELECT COUNT(*) FROM " + identifier)) {

            return rs.next() ? rs.getLong(1) : 0L;
        } catch (SQLException ignored) {
            return 0L;
        }
    }

    private int countIndexes(DatabaseMetaData meta, String tableName) {
        Set<String> names = new LinkedHashSet<>();

        try (ResultSet rs = meta.getIndexInfo(null, null, tableName, false, false)) {
            while (rs.next()) {
                String name = rs.getString("INDEX_NAME");
                if (name != null && !name.isBlank()) {
                    names.add(name);
                }
            }
        } catch (SQLException ignored) {
            // Alguns drivers JDBC não suportam metadata de índices.
        }

        return names.size();
    }

    private String readGlobalParameter(String key, String fallback) {
        try {
            return parametroRepository.findByChaveAndEmpresaIdIsNull(key)
                    .map(ParametroSistema::getValor)
                    .filter(value -> value != null && !value.isBlank())
                    .orElse(fallback);
        } catch (Exception ex) {
            return fallback;
        }
    }

    private String generateApiKey() {
        byte[] bytes = new byte[24];
        new java.security.SecureRandom().nextBytes(bytes);

        StringBuilder sb = new StringBuilder("KBT-");
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.substring(0, Math.min(sb.length(), 35)).toUpperCase();
    }

}
