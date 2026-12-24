package ao.allon.kubata.admin.view;

import ao.allon.kubata.admin.service.PostoPdvAdminService;
import ao.allon.kubata.admin.service.PostoPdvAdminService.DiagnosticoItem;
import ao.allon.kubata.admin.service.PostoPdvAdminService.LookupItem;
import ao.allon.kubata.admin.service.PostoPdvAdminService.PostoPdvDto;
import ao.allon.kubata.admin.service.SessionManager;
import ao.allon.kubata.admin.ui.modal.ModalManager;
import ao.allon.kubata.admin.ui.util.IconUtils;
import ao.allon.kubata.core.domain.AuditLog;
import ao.allon.kubata.core.service.AuditService;
import ao.allon.kubata.core.ui.table.AdvancedTableView;
import ao.allon.kubata.core.ui.table.TableUtils;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import org.kordamp.ikonli.feather.Feather;
import org.springframework.stereotype.Component;

import javax.print.PrintService;
import javax.print.PrintServiceLookup;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Gestão administrativa de Postos/Terminais de PDV ({@code postos_pdv}),
 * alinhada com o fluxo do PRIMAVERA V10:
 * Assistente de 5 passos (Empresa → Documento/Série → Cliente Padrão →
 * Caixa/Tesouraria &amp; Pagamentos → Posto/Armazém/Impressora) e diagnóstico de prontidão.
 */
@Component
public class PostosPdvView extends VBox {

    private final PostoPdvAdminService postoService;
    private final ModalManager modalManager;
    private final AuditService auditService;
    private final SessionManager sessionManager;

    private final TextField searchField = new TextField();
    private final ComboBox<String> estadoFilter = new ComboBox<>();
    private final ObservableList<PostoPdvDto> allPostos = FXCollections.observableArrayList();
    private final ObservableList<PostoPdvDto> filteredPostos = FXCollections.observableArrayList();

    private final AdvancedTableView<PostoPdvDto> table = AdvancedTableView
            .<PostoPdvDto>builder()
            .data(filteredPostos)
            .entityName("Posto PDV")
            .onEdit(this::showPostoDialog)
            .onDelete(this::toggleActiveSelected)
            .onRefresh(this::reload)
            .build();

    private final Label totalLabel = new Label("0 postos");
    private final Label ativosLabel = new Label("0 activos");
    private final Label stockNegLabel = new Label("0 com ruptura ignorada");
    private boolean dataLoaded;

    public PostosPdvView(PostoPdvAdminService postoService,
                         ModalManager modalManager,
                         AuditService auditService,
                         SessionManager sessionManager) {
        this.postoService = postoService;
        this.modalManager = modalManager;
        this.auditService = auditService;
        this.sessionManager = sessionManager;

        setSpacing(0);
        getStyleClass().add("application-view");
        buildUi();
    }

    @Override
    protected void layoutChildren() {
        super.layoutChildren();
        if (!dataLoaded && getScene() != null) {
            dataLoaded = true;
            reload();
        }
    }

    private void buildUi() {
        VBox toolbar = new VBox(10);
        toolbar.setPadding(new Insets(12, 16, 12, 16));
        toolbar.getStyleClass().add("header-box");

        HBox top = new HBox(10);
        top.setAlignment(Pos.CENTER_LEFT);

        Label title = new Label("Postos de Trabalho PDV", IconUtils.icon(Feather.MONITOR, 18));
        title.getStyleClass().add("h3");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button btnWizard = new Button("Assistente POS", IconUtils.icon(Feather.COMPASS, IconUtils.SIZE_SMALL));
        btnWizard.getStyleClass().add("button-primary");
        btnWizard.setOnAction(e -> showAssistentePos());

        Button btnDiagnostico = new Button("Diagnóstico", IconUtils.icon(Feather.CHECK_SQUARE, IconUtils.SIZE_SMALL));
        btnDiagnostico.getStyleClass().add("button-outlined");
        btnDiagnostico.setOnAction(e -> showDiagnosticoPos());

        Button btnNovo = new Button("Novo Posto", IconUtils.icon(Feather.PLUS, IconUtils.SIZE_SMALL));
        btnNovo.getStyleClass().add("button-success");
        btnNovo.setOnAction(e -> showPostoDialog(null));

        Button btnEditar = new Button("Editar", IconUtils.icon(Feather.EDIT, IconUtils.SIZE_SMALL));
        btnEditar.getStyleClass().add("button-outlined");
        btnEditar.setOnAction(e -> {
            PostoPdvDto sel = table.getSelectionModel().getSelectedItem();
            if (sel == null) {
                modalManager.warning("Seleccione um posto", "Seleccione um posto PDV na tabela para editar.");
                return;
            }
            showPostoDialog(sel);
        });

        Button btnToggle = new Button("Activar / Desactivar", IconUtils.icon(Feather.POWER, IconUtils.SIZE_SMALL));
        btnToggle.getStyleClass().add("button-outlined");
        btnToggle.setOnAction(e -> {
            PostoPdvDto sel = table.getSelectionModel().getSelectedItem();
            if (sel == null) {
                modalManager.warning("Seleccione um posto", "Seleccione um posto PDV na tabela.");
                return;
            }
            toggleActiveSelected(sel);
        });

        Button btnRefresh = new Button("Actualizar", IconUtils.icon(Feather.REFRESH_CW, IconUtils.SIZE_SMALL));
        btnRefresh.getStyleClass().add("button-outlined");
        btnRefresh.setOnAction(e -> reload());

        top.getChildren().addAll(title, spacer, btnWizard, btnDiagnostico, btnNovo, btnEditar, btnToggle, btnRefresh);

        HBox filters = new HBox(10);
        filters.setAlignment(Pos.CENTER_LEFT);

        searchField.setPromptText("Pesquisar por código, nome, localização, empresa ou impressora...");
        searchField.setPrefWidth(360);
        searchField.textProperty().addListener((obs, o, n) -> applyFilters());

        estadoFilter.getItems().setAll("Todos", "Activos", "Inactivos");
        estadoFilter.getSelectionModel().select("Todos");
        estadoFilter.setPrefWidth(150);
        estadoFilter.setOnAction(e -> applyFilters());

        filters.getChildren().addAll(new Label("Pesquisar:"), searchField, new Label("Estado:"), estadoFilter);

        HBox counters = new HBox(18);
        counters.setAlignment(Pos.CENTER_LEFT);
        totalLabel.getStyleClass().add("text-muted");
        ativosLabel.getStyleClass().add("text-muted");
        stockNegLabel.getStyleClass().add("text-muted");
        counters.getChildren().addAll(totalLabel, ativosLabel, stockNegLabel);

        toolbar.getChildren().addAll(top, filters, counters);

        TableUtils.standardize(table);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        table.getColumns().addAll(
                col("Código", PostoPdvDto::codigo, 90),
                col("Nome", PostoPdvDto::nome, 150),
                col("Empresa", d -> nz(d.empresaNome()), 140),
                col("Doc.", d -> nz(d.tipoDocumento()), 55),
                col("Armazém", d -> nz(d.armazemNome()), 130),
                col("Série", d -> nz(d.serieNome()), 130),
                col("Cliente Padrão", d -> nz(d.clientePadraoNome()), 140),
                col("Moeda", d -> nz(d.moeda()), 60),
                col("Caixa POS", d -> nz(d.caixaTesourariaNome()), 120),
                col("Ruptura", d -> nz(d.rupturaStockModo()), 85),
                col("Estado", d -> d.active() ? "Activo" : "Inactivo", 75)
        );

        VBox.setVgrow(table, Priority.ALWAYS);
        getChildren().addAll(toolbar, table);
    }

    private TableColumn<PostoPdvDto, String> col(String title,
                                                 java.util.function.Function<PostoPdvDto, String> mapper,
                                                 double prefWidth) {
        TableColumn<PostoPdvDto, String> c = new TableColumn<>(title);
        c.setCellValueFactory(data -> new SimpleStringProperty(mapper.apply(data.getValue())));
        c.setPrefWidth(prefWidth);
        return c;
    }

    public void reload() {
        Thread worker = new Thread(() -> {
            try {
                List<PostoPdvDto> list = postoService.findAll();
                Platform.runLater(() -> {
                    allPostos.setAll(list);
                    applyFilters();
                });
            } catch (Exception ex) {
                Platform.runLater(() -> modalManager.showErrorModal(
                        "Erro ao carregar postos PDV",
                        "Não foi possível consultar a tabela postos_pdv.",
                        ex
                ));
            }
        }, "kubata-admin-postos-pdv");
        worker.setDaemon(true);
        worker.start();
    }

    private void applyFilters() {
        String term = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase(Locale.ROOT);
        String estado = estadoFilter.getValue();

        List<PostoPdvDto> filtered = allPostos.stream()
                .filter(p -> {
                    if ("Activos".equals(estado) && !p.active()) return false;
                    if ("Inactivos".equals(estado) && p.active()) return false;
                    if (term.isEmpty()) return true;
                    return contains(p.codigo(), term)
                            || contains(p.nome(), term)
                            || contains(p.localizacao(), term)
                            || contains(p.empresaNome(), term)
                            || contains(p.impressora(), term)
                            || contains(p.armazemNome(), term);
                })
                .toList();

        filteredPostos.setAll(filtered);
        long ativos = allPostos.stream().filter(PostoPdvDto::active).count();
        long rupturaIgnorada = allPostos.stream()
                .filter(p -> p.permitirStockNegativo() || "IGNORAR".equalsIgnoreCase(p.rupturaStockModo()))
                .count();
        totalLabel.setText(allPostos.size() + " posto(s)");
        ativosLabel.setText(ativos + " activo(s)");
        stockNegLabel.setText(rupturaIgnorada + " com ruptura ignorada");
    }

    // ── Diagnóstico de Prontidão (estilo PRIMAVERA V10) ───────────────────────

    private void showDiagnosticoPos() {
        List<DiagnosticoItem> items = postoService.executarDiagnosticoPos();
        VBox content = new VBox(10);
        for (DiagnosticoItem item : items) {
            HBox row = new HBox(10);
            row.setAlignment(Pos.CENTER_LEFT);
            row.setPadding(new Insets(8, 10, 8, 10));
            row.getStyleClass().add("card-container");

            Label icon = new Label("", IconUtils.icon(
                    item.ok() ? Feather.CHECK_CIRCLE : Feather.ALERT_TRIANGLE, 16));
            Label title = new Label(item.etapa() + " — " + item.titulo());
            title.setStyle("-fx-font-weight: bold;");
            Label detail = new Label(item.detalhe());
            detail.getStyleClass().add("text-muted");
            detail.setWrapText(true);

            VBox texts = new VBox(2, title, detail);
            HBox.setHgrow(texts, Priority.ALWAYS);
            row.getChildren().addAll(icon, texts);
            content.getChildren().add(row);
        }

        boolean allOk = items.stream().allMatch(DiagnosticoItem::ok);
        modalManager.showModal(content, new ModalManager.ModalConfig()
                .title("Diagnóstico de Prontidão do POS")
                .subtitle(allOk
                        ? "Todos os pré-requisitos estão cumpridos. O PDV está pronto para abrir."
                        : "Existem etapas pendentes. Use o Assistente POS para concluir a configuração.")
                .icon(allOk ? Feather.CHECK_CIRCLE : Feather.ALERT_TRIANGLE)
                .tone(allOk ? ModalManager.ModalTone.SUCCESS : ModalManager.ModalTone.WARNING)
                .size(560, 440)
                .scrollable(true)
                .singleButton("Fechar"));
    }

    // ── Assistente POS (5 etapas Primavera V10) ───────────────────────────────

    public void showAssistentePos() {
        showPostoModal(null, true);
    }

    public void showPostoDialog(PostoPdvDto existing) {
        showPostoModal(existing, false);
    }

    private void showPostoModal(PostoPdvDto existing, boolean wizardMode) {
        boolean isNew = existing == null;
        List<LookupItem> empresas = postoService.listEmpresas();
        List<LookupItem> armazens = postoService.listArmazens();
        List<LookupItem> series = postoService.listSeries();
        List<LookupItem> clientes = postoService.listClientes();

        // 1. Empresa
        ComboBox<LookupItem> empresaCombo = new ComboBox<>();
        empresaCombo.setMaxWidth(Double.MAX_VALUE);
        empresaCombo.setPromptText("Seleccionar empresa");
        empresaCombo.getItems().addAll(empresas);
        if (existing != null && existing.empresaId() != null) {
            selectById(empresaCombo, empresas, existing.empresaId());
        } else if (!empresas.isEmpty()) {
            empresaCombo.getSelectionModel().select(0);
        }

        // 2. Documento & Série
        ComboBox<String> tipoDocCombo = new ComboBox<>();
        tipoDocCombo.getItems().setAll("FR", "FT", "VD", "PF");
        tipoDocCombo.setValue(existing != null ? existing.tipoDocumento() : "FR");
        tipoDocCombo.setMaxWidth(Double.MAX_VALUE);

        ComboBox<LookupItem> serieCombo = new ComboBox<>();
        serieCombo.setMaxWidth(Double.MAX_VALUE);
        serieCombo.setPromptText("(Usar série padrão do documento)");
        serieCombo.getItems().add(null);
        serieCombo.getItems().addAll(series);
        if (existing != null && existing.serieId() != null) {
            selectById(serieCombo, series, existing.serieId());
        } else if (!series.isEmpty()) {
            serieCombo.getSelectionModel().select(1);
        }

        // 3. Cliente Padrão (Consumidor Final)
        ComboBox<LookupItem> clienteCombo = new ComboBox<>();
        clienteCombo.setMaxWidth(Double.MAX_VALUE);
        clienteCombo.setPromptText("(Consumidor Final automático)");
        clienteCombo.getItems().add(null);
        clienteCombo.getItems().addAll(clientes);
        if (existing != null && existing.clientePadraoId() != null) {
            selectById(clienteCombo, clientes, existing.clientePadraoId());
        } else {
            clientes.stream()
                    .filter(c -> c.label() != null && c.label().toLowerCase(Locale.ROOT).contains("consumidor"))
                    .findFirst().ifPresent(clienteCombo::setValue);
        }
        Button criarConsumidorBtn = new Button("Criar Consumidor Final", IconUtils.icon(Feather.USER_PLUS, 12));
        criarConsumidorBtn.getStyleClass().add("button-outlined");
        criarConsumidorBtn.setOnAction(e -> {
            LookupItem criado = postoService.garantirClienteConsumidorFinal();
            if (criado != null) {
                clienteCombo.getItems().setAll(postoService.listClientes());
                clienteCombo.getItems().add(0, null);
                clienteCombo.setValue(criado);
            } else {
                modalManager.warning("Aviso", "Não foi possível criar o cliente Consumidor Final directamente (verifique se o módulo Faturação já inicializou a tabela clientes).");
            }
        });
        HBox clienteBox = new HBox(8, clienteCombo, criarConsumidorBtn);
        HBox.setHgrow(clienteCombo, Priority.ALWAYS);

        // 4. Bancos/Caixas & Formas de Pagamento
        TextField caixaNome = field("Ex.: Caixa 01 — Posto de Venda",
                existing != null && existing.caixaTesourariaNome() != null ? existing.caixaTesourariaNome() : "Caixa POS Principal");
        ComboBox<String> moedaCombo = new ComboBox<>();
        moedaCombo.getItems().setAll("AOA", "USD", "EUR");
        moedaCombo.setValue(existing != null ? existing.moeda() : "AOA");
        moedaCombo.setMaxWidth(Double.MAX_VALUE);

        String fpRaw = existing != null ? existing.formasPagamento() : "DINHEIRO,CARTAO_POS,TRANSFERENCIA_BANCARIA";
        CheckBox fpDin = new CheckBox("Numerário"); fpDin.setSelected(fpRaw.contains("DINHEIRO"));
        CheckBox fpTpa = new CheckBox("TPA / Multicaixa"); fpTpa.setSelected(fpRaw.contains("CARTAO_POS"));
        CheckBox fpTrf = new CheckBox("Transferência"); fpTrf.setSelected(fpRaw.contains("TRANSFERENCIA_BANCARIA"));
        CheckBox fpMob = new CheckBox("Mobile Money"); fpMob.setSelected(fpRaw.contains("MOBILE_MONEY"));
        CheckBox fpChe = new CheckBox("Cheque"); fpChe.setSelected(fpRaw.contains("CHEQUE"));
        FlowPane fpPane = new FlowPane(12, 6, fpDin, fpTpa, fpTrf, fpMob, fpChe);

        // 5. Posto de Venda, Armazém, Ruptura & Periféricos
        TextField codigo = field("Ex.: PDV-01", existing == null ? "PDV-01" : existing.codigo());
        TextField nome = field("Ex.: Caixa 01", existing == null ? "Caixa 01" : existing.nome());
        TextField localizacao = field("Ex.: Loja Principal · Balcão 1", existing == null ? "" : existing.localizacao());

        ComboBox<LookupItem> armazemCombo = new ComboBox<>();
        armazemCombo.setMaxWidth(Double.MAX_VALUE);
        armazemCombo.setPromptText("(Usar armazém principal)");
        armazemCombo.getItems().add(null);
        armazemCombo.getItems().addAll(armazens);
        if (existing != null && existing.armazemId() != null) {
            selectById(armazemCombo, armazens, existing.armazemId());
        } else if (!armazens.isEmpty()) {
            armazemCombo.getSelectionModel().select(1);
        }

        ComboBox<String> rupturaCombo = new ComboBox<>();
        rupturaCombo.getItems().setAll("BLOQUEAR", "AVISAR", "IGNORAR");
        rupturaCombo.setValue(existing != null ? existing.rupturaStockModo() : "BLOQUEAR");
        rupturaCombo.setMaxWidth(Double.MAX_VALUE);

        ComboBox<String> impressoraCombo = new ComboBox<>();
        impressoraCombo.setEditable(true);
        impressoraCombo.setMaxWidth(Double.MAX_VALUE);
        impressoraCombo.setPromptText("Impressora térmica 80mm (opcional)");
        impressoraCombo.getItems().addAll(listPrinters());
        if (existing != null && existing.impressora() != null) {
            impressoraCombo.setValue(existing.impressora());
        }

        // --- Periféricos: TPA (terminal de cartão / PIN pad) ---
        ComboBox<String> tpaModoCombo = new ComboBox<>();
        tpaModoCombo.getItems().setAll("SIMULADO", "SERIAL", "TCP", "MANUAL");
        tpaModoCombo.setValue(existing != null && existing.tpaModo() != null ? existing.tpaModo() : "SIMULADO");
        tpaModoCombo.setMaxWidth(Double.MAX_VALUE);
        TextField tpaPortaField = field("Ex.: COM3", existing != null ? existing.tpaPorta() : null);
        TextField tpaBaudField = field("9600", existing != null && existing.tpaBaud() != null
                ? String.valueOf(existing.tpaBaud()) : "9600");
        TextField tpaHostField = field("Ex.: 192.168.0.50", existing != null ? existing.tpaHost() : null);
        TextField tpaPortaTcpField = field("9100", existing != null && existing.tpaPortaTcp() != null
                ? String.valueOf(existing.tpaPortaTcp()) : "9100");
        TextField tpaTimeoutField = field("15000", existing != null && existing.tpaTimeoutMs() != null
                ? String.valueOf(existing.tpaTimeoutMs()) : "15000");

        // --- Periféricos: balança ---
        ComboBox<String> balancaModoCombo = new ComboBox<>();
        balancaModoCombo.getItems().setAll("OFF", "SERIAL");
        balancaModoCombo.setValue(existing != null && existing.balancaModo() != null ? existing.balancaModo() : "OFF");
        balancaModoCombo.setMaxWidth(Double.MAX_VALUE);
        TextField balancaPortaField = field("Ex.: COM4", existing != null ? existing.balancaPorta() : null);
        TextField balancaBaudField = field("9600", existing != null && existing.balancaBaud() != null
                ? String.valueOf(existing.balancaBaud()) : "9600");

        TextField descontoMax = field("Ex.: 10.00 (vazio = padrão)",
                existing != null && existing.descontoMaxPercentual() != null
                        ? existing.descontoMaxPercentual().toPlainString() : "10.00");

        CheckBox ativo = new CheckBox("Posto activo para abertura no PDV");
        ativo.setSelected(existing == null || existing.active());

        TextArea observacoes = new TextArea(existing == null || existing.observacoes() == null ? "" : existing.observacoes());
        observacoes.setPrefRowCount(2);
        observacoes.setWrapText(true);

        // Separadores ao estilo Primavera V10
        TabPane tabs = new TabPane();
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

        tabs.getTabs().addAll(
                new Tab("1. Geral & Empresa", gridOf(
                        new Row("Empresa *:", empresaCombo),
                        new Row("Código do Posto *:", codigo),
                        new Row("Nome do Posto *:", nome),
                        new Row("Localização:", localizacao),
                        new Row("Estado:", ativo)
                )),
                new Tab("2. Doc. & Cliente", gridOf(
                        new Row("Documento Padrão:", tipoDocCombo),
                        new Row("Série Documental:", serieCombo),
                        new Row("Cliente Padrão:", clienteBox)
                )),
                new Tab("3. Tesouraria", gridOf(
                        new Row("Caixa POS:", caixaNome),
                        new Row("Moeda Padrão:", moedaCombo),
                        new Row("Formas de Pagamento:", fpPane),
                        new Row("Desconto Máx. (%):", descontoMax)
                )),
                new Tab("4. Logística & Perif.", gridOf(
                        new Row("Armazém de Saída:", armazemCombo),
                        new Row("Ruptura de Stock:", rupturaCombo),
                        new Row("Impressora (80mm):", impressoraCombo),
                        new Row("Observações:", observacoes)
                )),
                new Tab("5. Periféricos", gridOf(
                        new Row("TPA — Modo:", tpaModoCombo),
                        new Row("TPA — Porta série:", tpaPortaField),
                        new Row("TPA — Baud:", tpaBaudField),
                        new Row("TPA — Host (TCP):", tpaHostField),
                        new Row("TPA — Porta TCP:", tpaPortaTcpField),
                        new Row("TPA — Timeout (ms):", tpaTimeoutField),
                        new Row("Balança — Modo:", balancaModoCombo),
                        new Row("Balança — Porta série:", balancaPortaField),
                        new Row("Balança — Baud:", balancaBaudField)
                ))
        );

        modalManager.showModal(tabs, new ModalManager.ModalConfig()
                .title(wizardMode
                        ? "Assistente de Configuração POS (Modelo Primavera V10)"
                        : (isNew ? "Novo Posto PDV" : "Editar Posto PDV — " + existing.codigo()))
                .subtitle("Configure Empresa, Documento/Série, Cliente Padrão, Tesouraria/Pagamentos, Armazém e Impressora.")
                .icon(wizardMode ? Feather.COMPASS : Feather.MONITOR)
                .size(640, 460)
                .withConfirmButtons(isNew ? "Guardar Posto PDV" : "Guardar Alterações", "Cancelar")
                .onConfirm(() -> {
                    List<String> fps = new ArrayList<>();
                    if (fpDin.isSelected()) fps.add("DINHEIRO");
                    if (fpTpa.isSelected()) fps.add("CARTAO_POS");
                    if (fpTrf.isSelected()) fps.add("TRANSFERENCIA_BANCARIA");
                    if (fpMob.isSelected()) fps.add("MOBILE_MONEY");
                    if (fpChe.isSelected()) fps.add("CHEQUE");
                    String formasStr = fps.isEmpty() ? "DINHEIRO" : String.join(",", fps);

                    savePosto(
                            existing == null ? null : existing.id(),
                            codigo.getText(), nome.getText(), localizacao.getText(),
                            empresaCombo.getValue(), tipoDocCombo.getValue(),
                            armazemCombo.getValue(), serieCombo.getValue(),
                            clienteCombo.getValue(), moedaCombo.getValue(),
                            caixaNome.getText(), formasStr, rupturaCombo.getValue(),
                            impressoraCombo.getEditor().getText(),
                            tpaModoCombo.getValue(), tpaPortaField.getText(), tpaBaudField.getText(),
                            tpaHostField.getText(), tpaPortaTcpField.getText(), tpaTimeoutField.getText(),
                            balancaModoCombo.getValue(), balancaPortaField.getText(), balancaBaudField.getText(),
                            descontoMax.getText(),
                            "IGNORAR".equalsIgnoreCase(rupturaCombo.getValue()),
                            observacoes.getText(),
                            ativo.isSelected()
                    );
                }));
    }

    private record Row(String label, javafx.scene.Node control) {}

    private GridPane gridOf(Row... rows) {
        GridPane grid = new GridPane();
        grid.setPadding(new Insets(16, 12, 12, 12));
        grid.setHgap(12);
        grid.setVgap(12);
        ColumnConstraints c1 = new ColumnConstraints(155);
        ColumnConstraints c2 = new ColumnConstraints();
        c2.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().addAll(c1, c2);
        int r = 0;
        for (Row row : rows) {
            grid.add(new Label(row.label()), 0, r);
            grid.add(row.control(), 1, r++);
        }
        return grid;
    }

    private void savePosto(Long id, String codigo, String nome, String localizacao,
                           LookupItem empresa, String tipoDoc,
                           LookupItem armazem, LookupItem serie,
                           LookupItem cliente, String moeda,
                           String caixaNome, String formasPagamento, String rupturaModo,
                           String impressora,
                           String tpaModo, String tpaPorta, String tpaBaudTxt,
                           String tpaHost, String tpaPortaTcpTxt, String tpaTimeoutTxt,
                           String balancaModo, String balancaPorta, String balancaBaudTxt,
                           String descontoTxt, boolean permitirStockNeg,
                           String obs, boolean active) {
        BigDecimal desconto = null;
        if (descontoTxt != null && !descontoTxt.isBlank()) {
            try {
                desconto = new BigDecimal(descontoTxt.trim().replace(",", "."));
                if (desconto.signum() < 0 || desconto.compareTo(new BigDecimal("100")) > 0) {
                    modalManager.warning("Valor inválido", "O desconto máximo deve estar entre 0% e 100%.");
                    return;
                }
            } catch (NumberFormatException ex) {
                modalManager.warning("Valor inválido", "Informe uma percentagem numérica válida.");
                return;
            }
        }

        PostoPdvDto dto = new PostoPdvDto(
                id, codigo, nome, localizacao,
                empresa != null ? empresa.id() : null,
                empresa != null ? empresa.label() : null,
                tipoDoc,
                armazem != null ? armazem.id() : null,
                armazem != null ? armazem.label() : null,
                serie != null ? serie.id() : null,
                serie != null ? serie.label() : null,
                cliente != null ? cliente.id() : null,
                cliente != null ? cliente.label() : null,
                moeda, caixaNome, formasPagamento, rupturaModo,
                impressora,
                tpaModo, tpaPorta, parseIntOrNull(tpaBaudTxt),
                tpaHost, parseIntOrNull(tpaPortaTcpTxt), parseIntOrNull(tpaTimeoutTxt),
                balancaModo, balancaPorta, parseIntOrNull(balancaBaudTxt),
                desconto, permitirStockNeg, obs, active
        );

        try {
            postoService.save(dto);
            audit(id == null ? "Criação do posto PDV " + codigo : "Actualização do posto PDV " + codigo, id);
            reload();
            modalManager.success("Posto PDV guardado",
                    "O posto " + codigo.toUpperCase(Locale.ROOT) + " foi guardado e está pronto para utilização no Kubata PDV.");
        } catch (Exception ex) {
            modalManager.showErrorModal("Erro ao guardar posto PDV", ex.getMessage(), ex);
        }
    }

    private void toggleActiveSelected(PostoPdvDto sel) {
        boolean next = !sel.active();
        String action = next ? "activar" : "desactivar";
        modalManager.showConfirm(
                (next ? "Activar" : "Desactivar") + " Posto PDV",
                "Pretende " + action + " o posto " + sel.nome() + " (" + sel.codigo() + ")?",
                () -> {
                    postoService.setActive(sel.id(), next);
                    audit((next ? "Activação" : "Desactivação") + " do posto PDV " + sel.codigo(), sel.id());
                    reload();
                }
        );
    }

    private void selectById(ComboBox<LookupItem> combo, List<LookupItem> items, Long id) {
        items.stream().filter(i -> id.equals(i.id())).findFirst().ifPresent(combo::setValue);
    }

    private void audit(String description, Long entityId) {
        try {
            var user = sessionManager.getUser();
            auditService.logAction(
                    user,
                    user != null && user.getNome() != null ? user.getNome() : "SYSTEM",
                    AuditLog.AuditActionType.CONFIG_CHANGE,
                    "POSTO_PDV",
                    entityId == null ? "NEW" : String.valueOf(entityId),
                    description,
                    null, null,
                    "ADMINISTRATOR",
                    "127.0.0.1",
                    null, null, true,
                    AuditLog.AGTComplianceLevel.HIGH
            );
        } catch (Exception ignored) {
        }
    }

    private List<String> listPrinters() {
        List<String> printers = new ArrayList<>();
        try {
            for (PrintService s : PrintServiceLookup.lookupPrintServices(null, null)) {
                printers.add(s.getName());
            }
        } catch (Exception ignored) {
        }
        return printers;
    }

    private TextField field(String prompt, String value) {
        TextField tf = new TextField(value == null ? "" : value);
        tf.setPromptText(prompt);
        return tf;
    }

    private String nz(String s) {
        return s == null || s.isBlank() ? "—" : s;
    }

    private Integer parseIntOrNull(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            return Integer.valueOf(s.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private boolean contains(String text, String lowerTerm) {
        return text != null && text.toLowerCase(Locale.ROOT).contains(lowerTerm);
    }
}
