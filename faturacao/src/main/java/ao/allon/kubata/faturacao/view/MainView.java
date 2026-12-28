package ao.allon.kubata.faturacao.view;

import ao.allon.kubata.faturacao.controller.MainController;
import ao.allon.kubata.faturacao.service.EmpresaService;
import ao.allon.kubata.faturacao.service.SessionManager;
import ao.allon.kubata.faturacao.ui.component.CustomTitleBar;
import ao.allon.kubata.faturacao.ui.fxribbon.Ribbon;
import ao.allon.kubata.faturacao.ui.fxribbon.RibbonButton;
import ao.allon.kubata.faturacao.ui.fxribbon.RibbonButtonSize;
import ao.allon.kubata.faturacao.ui.fxribbon.RibbonGroup;
import ao.allon.kubata.faturacao.ui.fxribbon.RibbonTab;
import ao.allon.kubata.faturacao.ui.util.AlertUtils;
import ao.allon.kubata.faturacao.ui.util.IconUtils;
import javafx.animation.FadeTransition;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.collections.ListChangeListener;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.Duration;
import org.kordamp.ikonli.feather.Feather;

import java.text.Normalizer;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Shell principal do Kubata Faturação — idêntico à estrutura, Ribbon e estilos
 * do Kubata Administrator (barra de título personalizada + Ribbon Office 365 +
 * TabPane central + barra de estado inferior).
 *
 * <p>O antigo menu lateral deslizante ({@code SideNav}) e cabeçalho
 * ({@code NavigationHeader}) foram completamente removidos.</p>
 */
public class MainView extends StackPane {

    private static final DateTimeFormatter CLOCK_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final BorderPane layout = new BorderPane();
    private final TabPane pageTabs = new TabPane();
    private final Map<String, Tab> openTabs = new HashMap<>();
    private final Deque<TabInfo> recentlyClosed = new ArrayDeque<>();

    private MainController controllerRef;
    private SessionManager sessionRef;
    private final EmpresaService empresaService;
    private Stage stage;

    private CustomTitleBar titleBar;
    private Ribbon ribbon;
    private VBox topArea;

    private Label sessionUserLabel;
    private Label empresaLabel;
    private Label activePageLabel;
    private Label openTabsLabel;
    private Label footerCaixa;
    private Label footerClock;
    private Timeline footerTimeline;
    private Timeline caixaTimeline;

    public MainView(MainController controller, SessionManager sessionManager, EmpresaService empresaService) {
        this(controller, sessionManager, empresaService, null);
    }

    public MainView(MainController controller,
                    SessionManager sessionManager,
                    EmpresaService empresaService,
                    Stage stage) {
        this.controllerRef = controller;
        this.sessionRef = sessionManager;
        this.empresaService = empresaService;
        this.stage = stage;

        controller.setMainView(this);
        buildUI();
        buildRibbon(sessionManager);
        updateStatusBar();
    }

    /** Permite associar o {@link Stage} após a construção do shell. */
    public void attachStage(Stage stage) {
        if (stage == null || this.stage == stage) {
            return;
        }
        this.stage = stage;
        buildTopArea();
    }

    /** Reconstrói o Ribbon dinamicamente (ex.: após alteração de permissões ou licença). */
    public void rebuildNavigation(SessionManager sessionManager) {
        this.sessionRef = sessionManager;
        if (titleBar != null) {
            titleBar.setUserName(currentUserName());
        }
        if (topArea != null) {
            buildRibbon(sessionManager);
            Tab activeTab = pageTabs.getSelectionModel().getSelectedItem();
            if (activeTab != null && ribbon != null) {
                ribbon.highlightButton(activeTab.getId());
            }
        }
        updateStatusBar();
    }

    private void buildUI() {
        getStyleClass().add("kubata-admin-shell");

        ribbon = new Ribbon();
        topArea = new VBox(0);
        topArea.getStyleClass().add("kubata-main-top-area");
        buildTopArea();

        configureTabs();

        layout.setTop(topArea);
        layout.setCenter(pageTabs);
        layout.setBottom(buildStatusBar());

        getChildren().setAll(layout);

        sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene != null) {
                newScene.setUserData(controllerRef);
            }
        });

        setOnKeyPressed(e -> {
            if (e.isControlDown() && (e.getCode() == KeyCode.K || e.getCode() == KeyCode.F)) {
                if (titleBar != null) {
                    titleBar.focusSearch();
                }
                e.consume();
            }
        });

        if (controllerRef != null) {
            controllerRef.setNotificationSink(msg -> {
                if (activePageLabel != null && msg != null && !msg.isBlank()) {
                    activePageLabel.setTooltip(new Tooltip(msg));
                }
            });
        }
    }

    private void buildTopArea() {
        topArea.getChildren().clear();
        if (stage != null) {
            String edicaoNome = controllerRef != null ? controllerRef.getNomeEdicaoAtiva() : null;
            String titulo = (edicaoNome == null || edicaoNome.isBlank())
                    ? "Kubata Faturação"
                    : "Kubata Faturação — " + edicaoNome;
            titleBar = new CustomTitleBar(stage, titulo);
            titleBar.setUserName(currentUserName());
            titleBar.setSearchPrompt("Pesquisar páginas e comandos... (Ctrl+K)");
            titleBar.setOnSearchTextChanged(text -> {
                if (text == null || text.isBlank()) {
                    titleBar.hideSearchResults();
                } else {
                    performGlobalSearch(text);
                }
            });
            titleBar.setOnSearch(this::performGlobalSearch);
            titleBar.setOnUserInfo(this::showSessionInfo);
            titleBar.setOnLogout(this::confirmLogout);
            titleBar.setOnWindowClose(this::confirmApplicationClose);
            topArea.getChildren().add(titleBar);
        } else {
            titleBar = null;
        }
        topArea.getChildren().add(ribbon);
    }

    private void configureTabs() {
        pageTabs.setTabClosingPolicy(TabPane.TabClosingPolicy.ALL_TABS);
        pageTabs.getStyleClass().addAll("office365-tabs", "kubata-main-tabpane");
        pageTabs.setMinWidth(0);
        pageTabs.setMinHeight(0);
        pageTabs.setMaxWidth(Double.MAX_VALUE);
        pageTabs.setMaxHeight(Double.MAX_VALUE);

        pageTabs.widthProperty().addListener((obs, oldWidth, newWidth) -> {
            double width = newWidth == null ? 0 : newWidth.doubleValue();
            pageTabs.getStyleClass().removeAll("kubata-tabs-compact", "kubata-tabs-small");
            if (width > 0 && width < 760) {
                pageTabs.getStyleClass().add("kubata-tabs-small");
            } else if (width > 0 && width < 1050) {
                pageTabs.getStyleClass().add("kubata-tabs-compact");
            }
        });

        pageTabs.getSelectionModel().selectedItemProperty().addListener((obs, oldTab, newTab) -> {
            if (newTab != null) {
                if (ribbon != null) {
                    ribbon.highlightButton(newTab.getId());
                }
                if (newTab.getContent() != null) {
                    FadeTransition ft = new FadeTransition(Duration.millis(140), newTab.getContent());
                    ft.setFromValue(0.0);
                    ft.setToValue(1.0);
                    ft.play();
                }
            }
            updateStatusBar();
        });

        pageTabs.getTabs().addListener((ListChangeListener<Tab>) change -> updateStatusBar());
    }

    // ── Construção do Ribbon (padrão Kubata Administrator) ────────────────────

    private void buildRibbon(SessionManager session) {
        Ribbon nextRibbon = new Ribbon();
        this.ribbon = nextRibbon;

        if (topArea != null) {
            if (titleBar != null) {
                topArea.getChildren().setAll(titleBar, nextRibbon);
            } else {
                topArea.getChildren().setAll(nextRibbon);
            }
        }

        addIfNotNull(nextRibbon, buildTabInicio(session));
        addIfNotNull(nextRibbon, buildTabPos(session));
        addIfNotNull(nextRibbon, buildTabStock(session));
        addIfNotNull(nextRibbon, buildTabComercial(session));
        addIfNotNull(nextRibbon, buildTabFinanceiro(session));
        addIfNotNull(nextRibbon, buildTabContabilidade(session));
        addIfNotNull(nextRibbon, buildTabRelatorios(session));
        addIfNotNull(nextRibbon, buildTabFiscal(session));
        addIfNotNull(nextRibbon, buildTabSistema(session));
    }

    private RibbonTab buildTabPos(SessionManager s) {
        if (!licenciado("POS")) {
            return null;
        }
        RibbonTab tab = new RibbonTab("POS & Caixa");

        RibbonGroup operacao = new RibbonGroup("Operação");
        if (allow(s, "PDV", "Abrir")) {
            operacao.addLargeButton(largeBtn("pdv", "Frente Caixa", Feather.CREDIT_CARD,
                    "Abrir ponto de venda tátil (PDV)", () -> guarded(s, "PDV", "Abrir", controllerRef::showPDV)));
            operacao.addLargeButton(largeBtn("caixa", "Gestão Caixa", Feather.DOLLAR_SIGN,
                    "Abertura, reforço, sangria e fecho de caixa", () -> guarded(s, "PDV", "Abrir", controllerRef::showCaixa)));
        }
        addGroupIfNotEmpty(tab, operacao);

        RibbonGroup apoio = new RibbonGroup("Apoio à Venda");
        List<RibbonButton> apoioBtns = new ArrayList<>();
        if (allow(s, "CLIENTES", "Ver")) {
            apoioBtns.add(smallBtn("clientes", "Clientes", Feather.USERS,
                    "Consultar e registar clientes", () -> guarded(s, "CLIENTES", "Ver", controllerRef::showClientes)));
        }
        if (licenciado("VENDAS") && allow(s, "FATURACAO", "Anular")) {
            apoioBtns.add(smallBtn("devolucoes", "Devoluções", Feather.ROTATE_CCW,
                    "Registar e consultar devoluções", () -> guarded(s, "FATURACAO", "Anular", controllerRef::showDevolucoes)));
        }
        if (isAdmin(s)) {
            apoioBtns.add(smallBtn("regras_desconto", "Descontos", Feather.TAG,
                    "Regras de desconto e promoções", controllerRef::showRegrasDesconto));
        }
        addSmallInChunks(apoio, apoioBtns);
        addGroupIfNotEmpty(tab, apoio);

        return hasGroups(tab) ? tab : null;
    }

    private RibbonTab buildTabStock(SessionManager s) {
        if (!licenciado("STOCK")) {
            return null;
        }
        RibbonTab tab = new RibbonTab("Inventário & Stock");

        RibbonGroup produtos = new RibbonGroup("Produtos & Stock");
        if (allow(s, "ESTOQUE", "Ver")) {
            produtos.addLargeButton(largeBtn("inventario", "Inventário", Feather.PACKAGE,
                    "Catálogo de produtos, preços e stock", () -> guarded(s, "ESTOQUE", "Ver", controllerRef::showInventario)));
            produtos.addLargeButton(largeBtn("estoque", "Gestão Stock", Feather.DATABASE,
                    "Entradas, saídas, ajustes e transferências", () -> guarded(s, "ESTOQUE", "Ver", controllerRef::showEstoque)));
            produtos.addLargeButton(largeBtn("estoque_fifo", "Lotes & FIFO", Feather.CLOCK,
                    "Controlo de lotes, validades e custeio FIFO", () -> guarded(s, "ESTOQUE", "Ver", controllerRef::showEstoqueFifo)));
        }
        addGroupIfNotEmpty(tab, produtos);

        RibbonGroup organizacao = new RibbonGroup("Organização");
        List<RibbonButton> orgBtns = new ArrayList<>();
        if (allow(s, "ESTOQUE", "Transferir")) {
            orgBtns.add(smallBtn("armazens", "Armazéns", Feather.LAYERS,
                    "Gerir armazéns e locais de stock", () -> guarded(s, "ESTOQUE", "Transferir", controllerRef::showArmazens)));
        }
        if (allow(s, "PRODUTOS", "Ver") || allow(s, "ESTOQUE", "Ver")) {
            orgBtns.add(smallBtn("categorias", "Categorias", Feather.TAG,
                    "Gerir categorias de produtos", controllerRef::showCategorias));
        }
        addSmallInChunks(organizacao, orgBtns);
        addGroupIfNotEmpty(tab, organizacao);

        RibbonGroup movimentacao = new RibbonGroup("Movimentação & Guias");
        List<RibbonButton> movBtns = new ArrayList<>();
        if (allow(s, "LOGISTICA", "Guias Remessa")) {
            movBtns.add(smallBtn("guias_remessa", "Guias Remessa", Feather.BOX,
                    "Guias de remessa", () -> guarded(s, "LOGISTICA", "Guias Remessa", controllerRef::showGuiasRemessa)));
        }
        if (allow(s, "LOGISTICA", "Guias Transporte")) {
            movBtns.add(smallBtn("guias_transporte", "Guias Transporte", Feather.MAP,
                    "Guias de transporte", () -> guarded(s, "LOGISTICA", "Guias Transporte", controllerRef::showGuiasTransporte)));
        }
        addSmallInChunks(movimentacao, movBtns);
        addGroupIfNotEmpty(tab, movimentacao);

        return hasGroups(tab) ? tab : null;
    }

    private RibbonTab buildTabInicio(SessionManager s) {
        RibbonTab tab = new RibbonTab("Início");

        RibbonGroup principal = new RibbonGroup("Principal");
        if (allow(s, "RELATORIOS", "Vendas")) {
            principal.addLargeButton(largeBtn("dashboard", "Dashboard", Feather.BAR_CHART_2,
                    "Resumo operacional e indicadores", controllerRef::showDashboard));
        }
        if (licenciado("POS") && allow(s, "PDV", "Abrir")) {
            principal.addLargeButton(largeBtn("pdv", "Frente Caixa", Feather.CREDIT_CARD,
                    "Abrir ponto de venda (PDV)", () -> guarded(s, "PDV", "Abrir", controllerRef::showPDV)));
        }
        if (licenciado("VENDAS") && allow(s, "FATURACAO", "Emitir")) {
            principal.addLargeButton(largeBtn("nova-fatura", "Nova Fatura", Feather.FILE_PLUS,
                    "Emitir nova fatura (Ctrl+N)", () -> guarded(s, "FATURACAO", "Emitir", controllerRef::showNovaFatura)));
        }
        addGroupIfNotEmpty(tab, principal);

        RibbonGroup cadastros = new RibbonGroup("Cadastros");
        if (allow(s, "CLIENTES", "Ver")) {
            cadastros.addLargeButton(largeBtn("clientes", "Clientes", Feather.USERS,
                    "Gerir clientes", () -> guarded(s, "CLIENTES", "Ver", controllerRef::showClientes)));
        }
        if (licenciado("STOCK") && allow(s, "ESTOQUE", "Ver")) {
            cadastros.addLargeButton(largeBtn("inventario", "Inventário", Feather.PACKAGE,
                    "Produtos e stock", () -> guarded(s, "ESTOQUE", "Ver", controllerRef::showInventario)));
        }
        List<RibbonButton> opsCadastros = new ArrayList<>();
        if (licenciado("STOCK") && allow(s, "ESTOQUE", "Transferir")) {
            opsCadastros.add(smallBtn("armazens", "Armazéns", Feather.LAYERS,
                    "Gerir armazéns e transferências", () -> guarded(s, "ESTOQUE", "Transferir", controllerRef::showArmazens)));
        }
        if (licenciado("COMPRAS") && allow(s, "FORNECEDORES", "Ver")) {
            opsCadastros.add(smallBtn("fornecedores", "Fornecedores", Feather.TRUCK,
                    "Gerir fornecedores", () -> guarded(s, "FORNECEDORES", "Ver", controllerRef::showFornecedores)));
        }
        if (!opsCadastros.isEmpty()) {
            cadastros.addSmallButtons(opsCadastros);
        }
        addGroupIfNotEmpty(tab, cadastros);

        return hasGroups(tab) ? tab : null;
    }

    private RibbonTab buildTabComercial(SessionManager s) {
        RibbonTab tab = new RibbonTab("Comercial");

        RibbonGroup faturacao = new RibbonGroup("Faturação");
        if (licenciado("VENDAS") && allow(s, "FATURACAO", "Emitir")) {
            faturacao.addLargeButton(largeBtn("nova-fatura", "Nova Fatura", Feather.FILE_PLUS,
                    "Emitir nova fatura (Ctrl+N)", () -> guarded(s, "FATURACAO", "Emitir", controllerRef::showNovaFatura)));
        }
        if (licenciado("VENDAS") && allow(s, "FATURACAO", "Ver")) {
            faturacao.addLargeButton(largeBtn("faturas", "Faturas", Feather.FILE_TEXT,
                    "Consultar faturas emitidas", () -> guarded(s, "FATURACAO", "Ver", controllerRef::showFaturas)));
        }
        if (licenciado("VENDAS") && allow(s, "RECIBOS", "Ver")) {
            faturacao.addLargeButton(largeBtn("recibos", "Recibos", Feather.CHECK_SQUARE,
                    "Gerir recibos e liquidações", () -> guarded(s, "RECIBOS", "Ver", controllerRef::showRecibos)));
        }
        List<RibbonButton> docsSec = new ArrayList<>();
        if (licenciado("VENDAS") && allow(s, "FATURACAO", "Ver")) {
            docsSec.add(smallBtn("pro_formas", "Pró-formas", Feather.FILE,
                    "Faturas pró-forma", () -> guarded(s, "FATURACAO", "Ver", controllerRef::showProFormas)));
            docsSec.add(smallBtn("orcamentos", "Orçamentos", Feather.CLIPBOARD,
                    "Orçamentos e propostas", () -> guarded(s, "FATURACAO", "Ver", controllerRef::showOrcamentos)));
            docsSec.add(smallBtn("notas_credito", "Notas Crédito", Feather.CORNER_DOWN_LEFT,
                    "Notas de crédito", () -> guarded(s, "FATURACAO", "Ver", controllerRef::showNotasCredito)));
        }
        addSmallInChunks(faturacao, docsSec);
        List<RibbonButton> docsTer = new ArrayList<>();
        if (licenciado("VENDAS") && allow(s, "FATURACAO", "Ver")) {
            docsTer.add(smallBtn("notas_debito", "Notas Débito", Feather.CORNER_UP_RIGHT,
                    "Notas de débito", () -> guarded(s, "FATURACAO", "Ver", controllerRef::showNotasDebito)));
        }
        if (licenciado("VENDAS") && allow(s, "FATURACAO", "Anular")) {
            docsTer.add(smallBtn("devolucoes", "Devoluções", Feather.ROTATE_CCW,
                    "Registar e consultar devoluções", () -> guarded(s, "FATURACAO", "Anular", controllerRef::showDevolucoes)));
        }
        addSmallInChunks(faturacao, docsTer);
        addGroupIfNotEmpty(tab, faturacao);

        RibbonGroup logistica = new RibbonGroup("Logística & Compras");
        List<RibbonButton> logButtons = new ArrayList<>();
        if (licenciado("STOCK") && allow(s, "LOGISTICA", "Guias Remessa")) {
            logButtons.add(smallBtn("guias_remessa", "Guias Remessa", Feather.BOX,
                    "Guias de remessa", () -> guarded(s, "LOGISTICA", "Guias Remessa", controllerRef::showGuiasRemessa)));
        }
        if (licenciado("STOCK") && allow(s, "LOGISTICA", "Guias Transporte")) {
            logButtons.add(smallBtn("guias_transporte", "Guias Transporte", Feather.MAP,
                    "Guias de transporte", () -> guarded(s, "LOGISTICA", "Guias Transporte", controllerRef::showGuiasTransporte)));
        }
        if (licenciado("COMPRAS") && allow(s, "COMPRAS", "Ver")) {
            logButtons.add(smallBtn("encomendas", "Encomendas", Feather.SHOPPING_CART,
                    "Encomendas e compras", () -> guarded(s, "COMPRAS", "Ver", controllerRef::showEncomendas)));
        }
        addSmallInChunks(logistica, logButtons);
        addGroupIfNotEmpty(tab, logistica);

        return hasGroups(tab) ? tab : null;
    }

    private RibbonTab buildTabFinanceiro(SessionManager s) {
        if (!licenciado("FINANCEIRO")) {
            return null;
        }
        RibbonTab tab = new RibbonTab("Financeiro");

        RibbonGroup tesouraria = new RibbonGroup("Tesouraria");
        if (allow(s, "RELATORIOS", "Financeiro")) {
            tesouraria.addLargeButton(largeBtn("financeiro", "Resumo", Feather.BAR_CHART_2,
                    "Resumo financeiro", () -> guarded(s, "RELATORIOS", "Financeiro", controllerRef::showFinanceiro)));
        }
        if (allow(s, "PDV", "Abrir")) {
            tesouraria.addLargeButton(largeBtn("caixa", "Caixa", Feather.DOLLAR_SIGN,
                    "Fluxo de caixa", () -> guarded(s, "PDV", "Abrir", controllerRef::showCaixa)));
        }
        List<RibbonButton> bancosBtns = new ArrayList<>();
        if (isAdmin(s)) {
            bancosBtns.add(smallBtn("bancos", "Bancos", Feather.BRIEFCASE,
                    "Contas bancárias", controllerRef::showBancos));
            bancosBtns.add(smallBtn("transferencias", "Transferências", Feather.REPEAT,
                    "Transferências bancárias", controllerRef::showTransferencias));
            bancosBtns.add(smallBtn("despesas_rapidas", "Despesas Rápidas", Feather.MINUS_CIRCLE,
                    "Registo rápido de despesas", controllerRef::showDespesasRapidas));
        }
        addSmallInChunks(tesouraria, bancosBtns);
        addGroupIfNotEmpty(tab, tesouraria);

        RibbonGroup contas = new RibbonGroup("Contas Correntes");
        if (allow(s, "RELATORIOS", "Financeiro")) {
            contas.addLargeButton(largeBtn("contas_receber", "A Receber", Feather.ARROW_DOWN_LEFT,
                    "Contas a receber de clientes", controllerRef::showContasReceber));
            contas.addLargeButton(largeBtn("contas_pagar", "A Pagar", Feather.ARROW_UP_RIGHT,
                    "Contas a pagar a fornecedores", controllerRef::showContasPagar));
            contas.addSmallButtons(List.of(
                    smallBtn("extrato_cliente", "Extrato Cliente", Feather.LIST,
                            "Extrato de conta corrente do cliente", controllerRef::showExtratoCliente)
            ));
        }
        addGroupIfNotEmpty(tab, contas);

        return hasGroups(tab) ? tab : null;
    }

    private RibbonTab buildTabContabilidade(SessionManager s) {
        if (!licenciado("CONTABILIDADE")) {
            return null;
        }
        RibbonTab tab = new RibbonTab("Contabilidade");
        RibbonGroup grupo = new RibbonGroup("PGC & Demonstrações");
        if (allow(s, "RELATORIOS", "Financeiro")) {
            grupo.addLargeButton(largeBtn("plano-contas", "Plano Contas", Feather.LIST,
                    "Plano geral de contas", controllerRef::showPlanoContas));
            grupo.addLargeButton(largeBtn("balancete", "Balancete", Feather.FILE_TEXT,
                    "Balancete geral", controllerRef::showBalancete));
            grupo.addLargeButton(largeBtn("dre", "DRE", Feather.PERCENT,
                    "Demonstração de resultados", controllerRef::showDRE));
        }
        addGroupIfNotEmpty(tab, grupo);
        return hasGroups(tab) ? tab : null;
    }

    private RibbonTab buildTabRelatorios(SessionManager s) {
        RibbonTab tab = new RibbonTab("Relatórios");
        RibbonGroup bi = new RibbonGroup("Análises & BI");
        if (allow(s, "RELATORIOS", "Vendas")) {
            bi.addLargeButton(largeBtn("relatorios", "Relatórios BI", Feather.PIE_CHART,
                    "Relatórios e análises gerenciais", controllerRef::showRelatorios));
        }
        addGroupIfNotEmpty(tab, bi);
        return hasGroups(tab) ? tab : null;
    }

    private RibbonTab buildTabFiscal(SessionManager s) {
        if (!licenciado("FISCAL")) {
            return null;
        }
        RibbonTab tab = new RibbonTab("Fiscal");

        RibbonGroup agt = new RibbonGroup("SAF-T & AGT");
        if (allow(s, "SAFT", "Exportar")) {
            agt.addLargeButton(largeBtn("saft_export", "SAF-T (AO)", Feather.FILE_TEXT,
                    "Exportação SAF-T Angola", controllerRef::showSaftExport));
        }
        if (allow(s, "SERIES", "Gerir")) {
            agt.addLargeButton(largeBtn("series", "Séries", Feather.TYPE,
                    "Séries de faturação", controllerRef::showSeries));
        }
        List<RibbonButton> agtSmall = new ArrayList<>();
        if (isAdmin(s)) {
            agtSmall.add(smallBtn("agt_correcoes", "Correções AGT", Feather.TOOL,
                    "Corrigir documentos pendentes AGT", controllerRef::showAgtCorrecoes));
            agtSmall.add(smallBtn("agt_comm", "Comunicação AGT", Feather.UPLOAD_CLOUD,
                    "Comunicação eletrónica AGT (em breve)",
                    () -> AlertUtils.showInfoAlert("Em Desenvolvimento", "A funcionalidade 'Comunicação AGT' estará disponível em breve.")));
        }
        addSmallInChunks(agt, agtSmall);
        addGroupIfNotEmpty(tab, agt);

        RibbonGroup impostos = new RibbonGroup("Impostos & Regras");
        List<RibbonButton> impSmall = new ArrayList<>();
        if (allow(s, "IMPOSTOS", "Tabelas")) {
            impSmall.add(smallBtn("impostos", "Impostos", Feather.PERCENT,
                    "Configuração de impostos", controllerRef::showImpostos));
        }
        if (allow(s, "IMPOSTOS", "Mapas")) {
            impSmall.add(smallBtn("mapa_impostos", "Mapa Impostos", Feather.BAR_CHART,
                    "Mapa resumo de impostos", controllerRef::showMapaImpostos));
        }
        if (allow(s, "MOTIVOS_ISENCAO", "Gerir")) {
            impSmall.add(smallBtn("motivos_isencao", "Isenções", Feather.INFO,
                    "Motivos de isenção fiscal", controllerRef::showMotivosIsencao));
        }
        if (allow(s, "RETENCAO", "Gerir")) {
            impSmall.add(smallBtn("retencao_fonte", "Retenção Fonte", Feather.SCISSORS,
                    "Retenção na fonte", controllerRef::showRetencaoFonte));
        }
        if (isAdmin(s)) {
            impSmall.add(smallBtn("regras_desconto", "Descontos", Feather.TAG,
                    "Regras de desconto", controllerRef::showRegrasDesconto));
        }
        addSmallInChunks(impostos, impSmall);
        addGroupIfNotEmpty(tab, impostos);

        return hasGroups(tab) ? tab : null;
    }

    private RibbonTab buildTabSistema(SessionManager s) {
        RibbonTab tab = new RibbonTab("Sistema");

        RibbonGroup config = new RibbonGroup("Configuração & Segurança");
        if (allow(s, "CONFIG", "Empresa")) {
            config.addLargeButton(largeBtn("configuracoes", "Configurações", Feather.SETTINGS,
                    "Configurações da empresa e sistema", controllerRef::showConfiguracoes));
        }
        if (isAdmin(s)) {
            config.addLargeButton(largeBtn("perfis", "Acessos", Feather.SHIELD,
                    "Gestão de perfis e acessos", controllerRef::showPerfis));
        }
        config.addSmallButtons(List.of(
                smallBtn("meu-perfil", "Meu Perfil", Feather.USER,
                        "Ver e editar o meu perfil", controllerRef::showPerfilUsuario)
        ));
        addGroupIfNotEmpty(tab, config);

        if (isAdmin(s)) {
            RibbonGroup manut = new RibbonGroup("Manutenção & Auditoria");
            manut.addLargeButton(largeBtn("backup_restore", "Backup", Feather.DATABASE,
                    "Backup e restauração da base de dados", controllerRef::showBackupRestore));
            manut.addSmallButtons(List.of(
                    smallBtn("email_manager", "Emails", Feather.MAIL,
                            "Gestão de emails enviados", controllerRef::showEmailManager),
                    smallBtn("auditoria", "Auditoria", Feather.ACTIVITY,
                            "Logs de auditoria", controllerRef::showAuditoria),
                    smallBtn("logs_sistema", "Logs Sistema", Feather.TERMINAL,
                            "Logs técnicos da aplicação", controllerRef::showLogsSistema)
            ));
            addGroupIfNotEmpty(tab, manut);
        }

        return hasGroups(tab) ? tab : null;
    }

    // ── Pesquisa global (Ctrl+K) ──────────────────────────────────────────────

    private void performGlobalSearch(String query) {
        String normalizedQuery = normalizeSearchText(query);
        if (normalizedQuery.isBlank() || titleBar == null) {
            return;
        }

        List<MenuItem> results = new ArrayList<>();

        for (Tab openTab : pageTabs.getTabs()) {
            if (matchesSearchText(openTab.getText(), normalizedQuery)
                    || matchesSearchText(openTab.getId(), normalizedQuery)) {
                MenuItem item = new MenuItem("Página aberta  ·  " + openTab.getText());
                item.setOnAction(e -> pageTabs.getSelectionModel().select(openTab));
                results.add(item);
            }
        }

        for (RibbonTab ribbonTab : ribbon.getTabs()) {
            if (matchesSearchText(ribbonTab.getTitle(), normalizedQuery)) {
                MenuItem item = new MenuItem("Separador  ·  " + ribbonTab.getTitle());
                item.setOnAction(e -> ribbon.selectTabByTitle(ribbonTab.getTitle()));
                results.add(item);
            }
        }

        commandSearch:
        for (RibbonTab ribbonTab : ribbon.getTabs()) {
            for (RibbonGroup group : ribbonTab.getGroups()) {
                for (Node columnNode : group.getContentBox().getChildren()) {
                    if (!(columnNode instanceof VBox column)) {
                        continue;
                    }
                    for (Node commandNode : column.getChildren()) {
                        if (!(commandNode instanceof RibbonButton button)) {
                            continue;
                        }
                        String label = extractVisibleText(button.getGraphic());
                        if (label.isBlank()) {
                            label = button.getId() == null ? "Comando" : button.getId();
                        }
                        String tooltip = button.getTooltip() == null ? "" : button.getTooltip().getText();
                        if (matchesSearchText(label, normalizedQuery)
                                || matchesSearchText(tooltip, normalizedQuery)
                                || matchesSearchText(button.getId(), normalizedQuery)) {
                            MenuItem item = new MenuItem(label + "  ·  " + ribbonTab.getTitle() + " / " + group.getGroupTitle());
                            item.setOnAction(e -> {
                                ribbon.selectTabByTitle(ribbonTab.getTitle());
                                button.fire();
                            });
                            results.add(item);
                            if (results.size() >= 12) {
                                break commandSearch;
                            }
                        }
                    }
                }
            }
        }

        if (results.isEmpty()) {
            MenuItem empty = new MenuItem("Nenhuma página ou comando encontrado");
            empty.setDisable(true);
            results.add(empty);
        }

        titleBar.showSearchResults(results);
    }

    // ── Gestão de tabs centrais (API compatível com MainController) ───────────

    public void setCenterContent(Node node) {
        openOrFocusTab("single", "Conteúdo", () -> node);
    }

    public void setCenterContent(Node node, boolean scrollable) {
        openOrFocusTab("single", "Conteúdo", () -> node, scrollable);
    }

    public void replaceCurrentContent(Supplier<? extends Node> supplier) {
        Tab current = pageTabs.getSelectionModel().getSelectedItem();
        if (current == null) {
            return;
        }
        Node next = wrapScrollable(supplier.get());
        Node prev = current.getContent();
        current.setContent(next);
        if (next != null) {
            FadeTransition ft = new FadeTransition(Duration.millis(140), unwrapIfWrapped(next));
            ft.setFromValue(0.0);
            ft.setToValue(1.0);
            ft.play();
        }
        if (prev != null) {
            prev.setManaged(false);
        }
    }

    public void openOrFocusTab(String id, String title, Supplier<? extends Node> contentSupplier) {
        openOrFocusTab(id, title, contentSupplier, true);
    }

    public void openOrFocusTab(String id, String title, Supplier<? extends Node> contentSupplier, boolean scrollable) {
        if (openTabs.containsKey(id)) {
            pageTabs.getSelectionModel().select(openTabs.get(id));
            return;
        }
        Node raw = contentSupplier.get();
        Node content = scrollable ? wrapScrollable(raw) : raw;
        Tab tab = new Tab(title, content);
        tab.setId(id);
        tab.setClosable(true);
        tab.setOnClosed(e -> {
            openTabs.remove(id);
            recentlyClosed.push(new TabInfo(id, title, contentSupplier));
        });
        pageTabs.getTabs().add(tab);
        openTabs.put(id, tab);
        pageTabs.getSelectionModel().select(tab);
    }

    public boolean hasRecentlyClosed() {
        return !recentlyClosed.isEmpty();
    }

    public void reopenLastClosed() {
        if (recentlyClosed.isEmpty()) {
            return;
        }
        TabInfo info = recentlyClosed.pop();
        openOrFocusTab(info.id, info.title, info.supplier);
    }

    public void clearRecentlyClosed() {
        recentlyClosed.clear();
    }

    public StackPane getRootPane() {
        return this;
    }

    // ── Barra de estado inferior (idêntica ao Kubata Administrator) ───────────

    private Node buildStatusBar() {
        HBox bar = new HBox(9);
        bar.getStyleClass().add("status-bar");
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(4, 12, 4, 12));
        bar.setMinHeight(32);
        bar.setPrefHeight(32);
        bar.setMaxHeight(32);

        Label sessionDot = new Label("●");
        sessionDot.getStyleClass().add("status-bar-dot");

        sessionUserLabel = new Label();
        sessionUserLabel.getStyleClass().add("status-bar-user");
        sessionUserLabel.setMinWidth(0);
        sessionUserLabel.setMaxWidth(220);
        sessionUserLabel.setTextOverrun(OverrunStyle.ELLIPSIS);

        empresaLabel = new Label();
        empresaLabel.getStyleClass().add("status-bar-meta");
        empresaLabel.setMinWidth(0);
        empresaLabel.setMaxWidth(260);
        empresaLabel.setTextOverrun(OverrunStyle.ELLIPSIS);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        activePageLabel = new Label("Área: —");
        activePageLabel.getStyleClass().add("status-bar-active-page");
        activePageLabel.setMinWidth(0);
        activePageLabel.setMaxWidth(180);
        activePageLabel.setTextOverrun(OverrunStyle.ELLIPSIS);

        openTabsLabel = new Label("Separadores: 0");
        openTabsLabel.getStyleClass().add("status-bar-meta");

        footerCaixa = new Label("Caixa: —");
        footerCaixa.getStyleClass().add("status-bar-meta");
        startCaixaMonitor();

        footerClock = new Label();
        footerClock.getStyleClass().add("status-bar-meta");
        updateClock();
        startClock();

        Button helpButton = new Button("Ajuda", IconUtils.icon(Feather.HELP_CIRCLE, IconUtils.SIZE_SMALL));
        helpButton.getStyleClass().add("status-bar-action");
        helpButton.setOnAction(e -> showHelp());

        Button logoutButton = new Button("Encerrar sessão", IconUtils.icon(Feather.LOG_OUT, IconUtils.SIZE_SMALL));
        logoutButton.getStyleClass().addAll("status-bar-action", "status-bar-logout");
        logoutButton.setOnAction(e -> confirmLogout());

        bar.getChildren().addAll(
                sessionDot,
                sessionUserLabel,
                statusBarDivider(),
                empresaLabel,
                spacer,
                activePageLabel,
                statusBarDivider(),
                openTabsLabel,
                statusBarDivider(),
                footerCaixa,
                statusBarDivider(),
                footerClock,
                helpButton,
                logoutButton
        );

        return bar;
    }

    private Separator statusBarDivider() {
        Separator divider = new Separator(Orientation.VERTICAL);
        divider.setPrefHeight(16);
        divider.setMinHeight(16);
        divider.setMaxHeight(16);
        divider.getStyleClass().add("status-bar-divider");
        return divider;
    }

    private void updateStatusBar() {
        if (sessionUserLabel == null) {
            return;
        }
        String usr = sessionRef != null ? sessionRef.getCurrentUser() : "—";
        String role = (sessionRef != null && sessionRef.getUserObject() != null && sessionRef.getUserObject().getRole() != null)
                ? sessionRef.getUserObject().getRole().name()
                : "";
        sessionUserLabel.setText(usr + (role.isBlank() ? "" : " · " + role));

        try {
            ao.allon.kubata.core.domain.Empresa emp = empresaService.getDadosEmpresa();
            String nome = emp != null && emp.getNome() != null ? emp.getNome() : "Empresa";
            String nif = emp != null && emp.getNif() != null ? emp.getNif() : "";
            empresaLabel.setText(nome + (nif.isBlank() ? "" : " · NIF " + nif));
        } catch (Exception ignored) {
            empresaLabel.setText("Kubata Faturação");
        }

        Tab active = pageTabs.getSelectionModel().getSelectedItem();
        activePageLabel.setText(active == null ? "Área: —" : "Área: " + active.getText());
        openTabsLabel.setText("Separadores: " + pageTabs.getTabs().size());
    }

    private void updateClock() {
        if (footerClock != null) {
            footerClock.setText(CLOCK_FMT.format(LocalDateTime.now()));
        }
    }

    private void startClock() {
        if (footerTimeline != null) {
            footerTimeline.stop();
        }
        footerTimeline = new Timeline(new KeyFrame(Duration.seconds(1), e -> updateClock()));
        footerTimeline.setCycleCount(Timeline.INDEFINITE);
        footerTimeline.play();
    }

    private void updateCaixaStatus() {
        try {
            if (controllerRef != null && footerCaixa != null) {
                footerCaixa.setText("Caixa: " + controllerRef.getCaixaStatusTexto());
            }
        } catch (Exception ignored) {
        }
    }

    private void startCaixaMonitor() {
        if (caixaTimeline != null) {
            caixaTimeline.stop();
        }
        updateCaixaStatus();
        caixaTimeline = new Timeline(new KeyFrame(Duration.seconds(10), e -> updateCaixaStatus()));
        caixaTimeline.setCycleCount(Timeline.INDEFINITE);
        caixaTimeline.play();
    }

    // ── Ações do cabeçalho / rodapé ───────────────────────────────────────────

    private String currentUserName() {
        if (sessionRef == null) {
            return null;
        }
        return sessionRef.getCurrentUser();
    }

    private void showSessionInfo() {
        String usr = currentUserName();
        String role = (sessionRef != null && sessionRef.getUserObject() != null && sessionRef.getUserObject().getRole() != null)
                ? sessionRef.getUserObject().getRole().name()
                : "Não definido";
        AlertUtils.showInfoAlert(
                "Informações da sessão",
                "Aplicação: Kubata Faturação\n"
                        + "Edição: " + (controllerRef != null ? controllerRef.getNomeEdicaoAtiva() : "Não licenciada") + "\n"
                        + "Utilizador: " + (usr == null ? "—" : usr) + "\n"
                        + "Perfil: " + role + "\n"
                        + "Separadores abertos: " + pageTabs.getTabs().size()
        );
    }

    private void showHelp() {
        AlertUtils.showInfoAlert(
                "Ajuda e atalhos — Kubata Faturação",
                "• Ctrl+K / Ctrl+F — Pesquisa rápida de páginas e comandos\n"
                        + "• Ctrl+N — Nova Fatura\n"
                        + "• 1 — Dashboard\n"
                        + "• 2 — Clientes\n"
                        + "• 3 — Inventário\n"
                        + "• 4 — Faturas"
        );
    }

    private void confirmLogout() {
        if (controllerRef != null) {
            controllerRef.performLogoutAndShowLogin();
        }
    }

    private void confirmApplicationClose() {
        if (stage != null) {
            stage.close();
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private RibbonButton largeBtn(String id, String label, Feather icon, String tooltip, Runnable action) {
        return new RibbonButton(id, label, IconUtils.icon(icon, IconUtils.SIZE_XLARGE),
                RibbonButtonSize.LARGE, tooltip, action);
    }

    private RibbonButton smallBtn(String id, String label, Feather icon, String tooltip, Runnable action) {
        return new RibbonButton(id, label, IconUtils.icon(icon, IconUtils.SIZE_MEDIUM),
                RibbonButtonSize.SMALL, tooltip, action);
    }

    private void addSmallInChunks(RibbonGroup group, List<RibbonButton> buttons) {
        for (int i = 0; i < buttons.size(); i += 3) {
            group.addColumn(buttons.subList(i, Math.min(i + 3, buttons.size())));
        }
    }

    private void addGroupIfNotEmpty(RibbonTab tab, RibbonGroup group) {
        if (!group.getContentBox().getChildren().isEmpty()) {
            tab.addGroup(group);
        }
    }

    private void addIfNotNull(Ribbon r, RibbonTab tab) {
        if (tab != null) {
            r.addTab(tab);
        }
    }

    private boolean hasGroups(RibbonTab tab) {
        return tab != null && !tab.getGroups().isEmpty();
    }

    private boolean isAdmin(SessionManager s) {
        if (s == null || s.getUserObject() == null) {
            return false;
        }
        return s.getUserObject().getRole() == ao.allon.kubata.core.domain.Role.ADMIN;
    }

    private boolean licenciado(String modulo) {
        return controllerRef != null && controllerRef.isModuloLicenciado(modulo);
    }

    private boolean allow(SessionManager s, String modulo, String opcao) {
        return isAdmin(s) || (s != null && s.hasAccess(modulo, opcao));
    }

    private void guarded(SessionManager s, String modulo, String opcao, Runnable action) {
        if (allow(s, modulo, opcao)) {
            action.run();
        } else {
            AlertUtils.showWarningAlert("Acesso Negado", "Não tem permissão para aceder: " + modulo + " / " + opcao);
        }
    }

    private Node wrapScrollable(Node node) {
        if (node == null || node instanceof ScrollPane) {
            return node;
        }
        ScrollPane sp = new ScrollPane(node);
        sp.setFitToWidth(true);
        sp.setFitToHeight(false);
        sp.setPannable(true);
        sp.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        return sp;
    }

    private Node unwrapIfWrapped(Node node) {
        if (node instanceof ScrollPane sp && sp.getContent() != null) {
            return sp.getContent();
        }
        return node;
    }

    private boolean matchesSearchText(String text, String normalizedQuery) {
        return text != null && !text.isBlank() && normalizeSearchText(text).contains(normalizedQuery);
    }

    private String normalizeSearchText(String text) {
        if (text == null) {
            return "";
        }
        return Normalizer.normalize(text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .trim();
    }

    private String extractVisibleText(Node node) {
        if (node == null) {
            return "";
        }
        if (node instanceof Label label) {
            return label.getText() == null ? "" : label.getText();
        }
        if (node instanceof Parent parent) {
            StringBuilder text = new StringBuilder();
            for (Node child : parent.getChildrenUnmodifiable()) {
                String childText = extractVisibleText(child);
                if (!childText.isBlank()) {
                    if (text.length() > 0) {
                        text.append(' ');
                    }
                    text.append(childText);
                }
            }
            return text.toString().trim();
        }
        return "";
    }

    private record TabInfo(String id, String title, Supplier<? extends Node> supplier) {
    }
}
