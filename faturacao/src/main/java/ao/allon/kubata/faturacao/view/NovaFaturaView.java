package ao.allon.kubata.faturacao.view;

import ao.allon.kubata.core.ui.table.AdvancedTableView;
import ao.allon.kubata.core.ui.table.TableUtils;
import ao.allon.kubata.faturacao.domain.Cliente;
import ao.allon.kubata.faturacao.domain.CondicaoPagamento;
import ao.allon.kubata.faturacao.domain.Fatura;
import ao.allon.kubata.faturacao.domain.ItemFatura;
import ao.allon.kubata.faturacao.domain.Produto;
import ao.allon.kubata.faturacao.service.ClienteService;
import ao.allon.kubata.faturacao.service.FaturaService;
import ao.allon.kubata.faturacao.service.ProdutoService;
import ao.allon.kubata.faturacao.service.CondicaoPagamentoService;
import ao.allon.kubata.faturacao.service.RegraDescontoService;
import ao.allon.kubata.faturacao.ui.modal.ModalService;
import ao.allon.kubata.faturacao.domain.enums.TipoDocumento;
import ao.allon.kubata.faturacao.domain.enums.MetodoPagamento;
import atlantafx.base.theme.Styles;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.FlowPane;
import javafx.scene.control.ScrollPane;
import javafx.util.StringConverter;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.util.Locale;

public class NovaFaturaView extends BorderPane {

    private final FaturaService faturaService;
    private final ClienteService clienteService;
    private final ProdutoService produtoService;
    private final ModalService modalService;
    private RegraDescontoService regraDescontoService;
    private CondicaoPagamentoService condicaoPagamentoService;
    private Runnable onSalvo;
    private boolean condicaoListenersConfigurados;

    public void setRegraDescontoService(RegraDescontoService regraDescontoService) {
        this.regraDescontoService = regraDescontoService;
    }

    public void setCondicaoPagamentoService(CondicaoPagamentoService condicaoPagamentoService) {
        this.condicaoPagamentoService = condicaoPagamentoService;
        if (condicaoPagamentoService == null) {
            cbCondicao.setDisable(true);
            cbCondicao.setPromptText("Indisponível");
            return;
        }

        // O serviço é injectado depois do construtor em alguns pontos de entrada
        // (FaturasView/MainController). Actualiza o controlo já criado para que
        // a condição de pagamento não fique permanentemente desactivada.
        cbCondicao.setItems(FXCollections.observableArrayList(condicaoPagamentoService.findAtivas()));
        if (cbCondicao.getValue() == null) {
            cbCondicao.setValue(condicaoPagamentoService.padrao());
        }
        cbCondicao.setDisable(false);
        cbCondicao.setPromptText("Seleccione a condição");

        if (!condicaoListenersConfigurados) {
            cbCondicao.valueProperty().addListener((obs, anterior, actual) -> recalcularVencimento());
            dpEmissao.valueProperty().addListener((obs, anterior, actual) -> recalcularVencimento());
            condicaoListenersConfigurados = true;
        }
    }

    /**
     * Regista um callback a invocar sempre que um documento for gravado com sucesso
     * (rascunho ou emissão), para que o ecrã de listagem que abriu este formulário
     * possa actualizar a tabela imediatamente, sem depender de um clique manual em
     * "Atualizar".
     */
    public void setOnSalvo(Runnable onSalvo) {
        this.onSalvo = onSalvo;
    }

    private void notificarSalvo() {
        if (onSalvo != null) {
            onSalvo.run();
        }
    }

    private final ComboBox<Cliente> cbCliente = new ComboBox<>();
    private final ComboBox<CondicaoPagamento> cbCondicao = new ComboBox<>();
    private final ComboBox<MetodoPagamento> cbMetodoPagamento = new ComboBox<>();
    private final DatePicker dpEmissao = new DatePicker();
    private final DatePicker dpVencimento = new DatePicker();

    private final ComboBox<Produto> cbProduto = new ComboBox<>();
    private final TextField txtQuantidade = new TextField("1");
    private final TextField txtCodigoIsencao = new TextField();
    private final TextField txtMotivoIsencao = new TextField();
    private final Button btnAdicionar = new Button("Adicionar");
    private final CheckBox chkModoFormacao = new CheckBox("Modo de Formação (treinamento)");

    private final AdvancedTableView<ItemFatura> tabelaItens = new AdvancedTableView<>();
    private final Label lblSubtotal = new Label();
    private final Label lblTotalIva = new Label();
    private final Label lblTotalGeral = new Label();

    private final Button btnSalvar = new Button("Emitir");
    private final Button btnRascunho = new Button("Salvar Rascunho");
    private final Button btnNovoCliente = new Button("", new FontIcon(Feather.USER_PLUS));

    private Fatura faturaAtual = new Fatura();
    private final ObservableList<ItemFatura> itensObservable = FXCollections.observableArrayList();
    private static final NumberFormat CURRENCY_FORMAT = NumberFormat.getCurrencyInstance(new Locale("pt", "AO"));

    private TipoDocumento tipoDocumento = TipoDocumento.FATURA;

    public NovaFaturaView(FaturaService faturaService, ClienteService clienteService, ProdutoService produtoService, ModalService modalService) {
        this.faturaService = faturaService;
        this.clienteService = clienteService;
        this.produtoService = produtoService;
        this.modalService = modalService;
        initialize();
    }

    public NovaFaturaView(FaturaService faturaService, ClienteService clienteService, ProdutoService produtoService, ModalService modalService, TipoDocumento tipoDocumento) {
        this.faturaService = faturaService;
        this.clienteService = clienteService;
        this.produtoService = produtoService;
        this.modalService = modalService;
        this.tipoDocumento = tipoDocumento != null ? tipoDocumento : TipoDocumento.FATURA;
        initialize();
    }

    public NovaFaturaView(FaturaService faturaService, ClienteService clienteService, ProdutoService produtoService, ModalService modalService, TipoDocumento tipoDocumento, Fatura existente) {
        this.faturaService = faturaService;
        this.clienteService = clienteService;
        this.produtoService = produtoService;
        this.modalService = modalService;
        this.tipoDocumento = tipoDocumento != null ? tipoDocumento : TipoDocumento.FATURA;
        initialize();
        if (existente != null) carregarFaturaExistente(existente);
    }

    private void initialize() {
        faturaAtual.setTipoDocumento(tipoDocumento);
        faturaAtual.setDataEmissao(LocalDate.now());
        faturaAtual.setDataVencimento(LocalDate.now().plusDays(30));
        setPadding(new Insets(18));
        setTop(buildDocumentHeader());

        ScrollPane scrollBody = new ScrollPane(buildBody());
        scrollBody.setFitToWidth(true);
        scrollBody.setFitToHeight(false);
        scrollBody.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollBody.setStyle("-fx-background-color: transparent; -fx-background: transparent;");
        BorderPane.setMargin(scrollBody, new Insets(2, 0, 2, 0));
        setCenter(scrollBody);
        setBottom(buildFooter());
        setPrefSize(980, 720);
        setMinHeight(560);
        atualizarTotais();
    }

    private VBox buildDocumentHeader() {
        String codigo = tipoDocumento != null ? tipoDocumento.getCodigo() : "FT";
        String titulo = tipoDocumento != null ? tipoDocumento.getDescricao() : "Fatura";

        Label badge = new Label(codigo);
        badge.setStyle("-fx-background-color: #217346; -fx-text-fill: white; -fx-font-weight: bold; "
                + "-fx-font-size: 13px; -fx-padding: 5 11 5 11; -fx-background-radius: 6;");

        Label lblTitulo = new Label("Emissão de " + titulo);
        lblTitulo.setStyle("-fx-font-size: 18px; -fx-font-weight: bold; -fx-text-fill: #1E293B;");

        boolean informativo = tipoDocumento != null && tipoDocumento.isDocumentoInformativo();
        Label lblSub = new Label(informativo
                ? "⚠ " + tipoDocumento.getLegendaAgt() + " (Documento informativo — pode ser convertido em FT/FR.)"
                : "Documento fiscal conforme normas da AGT / SAF-T-AO.");
        lblSub.setStyle(informativo
                ? "-fx-font-size: 12px; -fx-text-fill: #B45309; -fx-font-weight: bold;"
                : "-fx-font-size: 12px; -fx-text-fill: #64748B;");
        lblSub.setWrapText(true);

        VBox text = new VBox(2, lblTitulo, lblSub);
        HBox row = new HBox(12, badge, text);
        row.setAlignment(Pos.CENTER_LEFT);

        VBox header = new VBox(row);
        header.setPadding(new Insets(12, 16, 12, 16));
        header.setStyle("-fx-background-color: " + (informativo ? "#FFFBEB" : "#F4F9F6")
                + "; -fx-border-color: " + (informativo ? "#FCD34D" : "#CBE2D3")
                + "; -fx-border-radius: 8; -fx-background-radius: 8;");
        BorderPane.setMargin(header, new Insets(0, 0, 12, 0));
        return header;
    }

    private VBox buildBody() {
        VBox root = new VBox(12);
        root.setPadding(new Insets(8));

        GridPane form = new GridPane();
        form.setHgap(14);
        form.setVgap(12);
        ColumnConstraints labelColumn = new ColumnConstraints();
        labelColumn.setMinWidth(165);
        ColumnConstraints inputColumn = new ColumnConstraints();
        inputColumn.setHgrow(Priority.ALWAYS);
        inputColumn.setFillWidth(true);
        form.getColumnConstraints().setAll(labelColumn, inputColumn);

        cbCliente.setItems(FXCollections.observableArrayList(clienteService.findAll()));
        cbCliente.setConverter(new StringConverter<>() {
            @Override
            public String toString(Cliente c) { return c != null ? c.getNome() + " (" + c.getNif() + ")" : ""; }
            @Override
            public Cliente fromString(String s) { return null; }
        });

        dpEmissao.setValue(faturaAtual.getDataEmissao());
        dpVencimento.setValue(faturaAtual.getDataVencimento());

        if (condicaoPagamentoService != null) {
            cbCondicao.setItems(FXCollections.observableArrayList(condicaoPagamentoService.findAtivas()));
            cbCondicao.setValue(faturaAtual.getCondicaoPagamento() != null
                    ? faturaAtual.getCondicaoPagamento() : condicaoPagamentoService.padrao());
            cbCondicao.setDisable(false);
            if (!condicaoListenersConfigurados) {
                cbCondicao.valueProperty().addListener((obs, o, n) -> recalcularVencimento());
                dpEmissao.valueProperty().addListener((obs, o, n) -> recalcularVencimento());
                condicaoListenersConfigurados = true;
            }
        } else {
            cbCondicao.setDisable(true);
            cbCondicao.setPromptText("Indisponível");
        }

        btnNovoCliente.getStyleClass().addAll(Styles.BUTTON_ICON, Styles.ACCENT);
        btnNovoCliente.setTooltip(new Tooltip("Novo Cliente"));
        btnNovoCliente.setOnAction(e -> showNovoClienteModal());

        cbCliente.setMaxWidth(Double.MAX_VALUE);
        dpEmissao.setMaxWidth(Double.MAX_VALUE);
        dpVencimento.setMaxWidth(Double.MAX_VALUE);
        cbCondicao.setMaxWidth(Double.MAX_VALUE);

        HBox clienteBox = new HBox(7, cbCliente, btnNovoCliente);
        HBox.setHgrow(cbCliente, Priority.ALWAYS);
        form.addRow(0, new Label("Cliente / destinatário"), clienteBox);
        form.addRow(1, new Label("Data de emissão"), dpEmissao);
        form.addRow(2, new Label("Data de vencimento"), dpVencimento);
        form.addRow(3, new Label("Condição de pagamento"), cbCondicao);

        boolean pagamentoImediato = tipoDocumento == TipoDocumento.FATURA_RECIBO
                || tipoDocumento == TipoDocumento.VENDA_A_DINHEIRO;
        if (pagamentoImediato) {
            cbMetodoPagamento.setItems(FXCollections.observableArrayList(MetodoPagamento.values()));
            cbMetodoPagamento.setValue(faturaAtual.getMetodoPagamento() != null
                    ? faturaAtual.getMetodoPagamento() : MetodoPagamento.DINHEIRO);
            cbMetodoPagamento.setMaxWidth(Double.MAX_VALUE);
            cbMetodoPagamento.setConverter(new StringConverter<>() {
                @Override
                public String toString(MetodoPagamento value) {
                    return value == null ? "" : value.name().replace('_', ' ');
                }
                @Override
                public MetodoPagamento fromString(String value) {
                    return null;
                }
            });
            form.addRow(4, new Label("Meio de pagamento"), cbMetodoPagamento);
        }
        form.addRow(pagamentoImediato ? 5 : 4, chkModoFormacao);

        FlowPane addBox = new FlowPane();
        addBox.setHgap(8);
        addBox.setVgap(8);
        addBox.setAlignment(Pos.CENTER_LEFT);
        cbProduto.setItems(FXCollections.observableArrayList(produtoService.findAll()));
        cbProduto.setConverter(new StringConverter<>() {
            @Override
            public String toString(Produto p) { return p != null ? p.getNome() + " | Stock: " + p.getStock() : ""; }
            @Override
            public Produto fromString(String s) { return null; }
        });
        cbProduto.valueProperty().addListener((obs, o, n) -> updateIsencaoFieldsState(n));
        txtQuantidade.setPrefWidth(80);

        txtCodigoIsencao.setPromptText("Código Isenção (Mxx)");
        txtCodigoIsencao.setPrefWidth(160);
        txtMotivoIsencao.setPromptText("Motivo Isenção");
        txtMotivoIsencao.setPrefWidth(220);

        updateIsencaoFieldsState(cbProduto.getValue());

        btnAdicionar.getStyleClass().addAll(Styles.BUTTON_OUTLINED);
        btnAdicionar.setOnAction(e -> handleAdicionarItem());
        addBox.getChildren().addAll(
            new Label("Produto"), cbProduto,
            new Label("Qtd"), txtQuantidade,
            txtCodigoIsencao, txtMotivoIsencao,
            btnAdicionar
        );

        TableUtils.standardize(tabelaItens);
        tabelaItens.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        tabelaItens.setMinHeight(200);
        tabelaItens.setMaxHeight(400);
        TableColumn<ItemFatura, String> colItemProduto = new TableColumn<>("Descrição");
        colItemProduto.setCellValueFactory(new PropertyValueFactory<>("descricao"));
        TableColumn<ItemFatura, Integer> colItemQtd = new TableColumn<>("Qtd");
        colItemQtd.setCellValueFactory(new PropertyValueFactory<>("quantidade"));
        TableColumn<ItemFatura, String> colItemPreco = new TableColumn<>("Preço");
        colItemPreco.setCellValueFactory(c -> new javafx.beans.property.SimpleStringProperty(CURRENCY_FORMAT.format(c.getValue().getPrecoUnitario())));
        TableColumn<ItemFatura, String> colItemIva = new TableColumn<>("IVA");
        colItemIva.setCellValueFactory(c -> new javafx.beans.property.SimpleStringProperty(c.getValue().getPercentualIva() + "%"));
        TableColumn<ItemFatura, String> colItemDesconto = new TableColumn<>("Desc.%");
        colItemDesconto.setCellValueFactory(c -> new javafx.beans.property.SimpleStringProperty(
                c.getValue().getDescontoPercentual() != null ? c.getValue().getDescontoPercentual().stripTrailingZeros().toPlainString() : "0"));
        colItemDesconto.setEditable(true);
        colItemDesconto.setCellFactory(col -> new EditingDescontoCell());
        TableColumn<ItemFatura, String> colItemTotal = new TableColumn<>("Total");
        colItemTotal.setCellValueFactory(c -> new javafx.beans.property.SimpleStringProperty(CURRENCY_FORMAT.format(c.getValue().getTotal())));
        TableColumn<ItemFatura, Void> colItemAcao = new TableColumn<>("Ação");
        colItemAcao.setCellFactory(param -> new TableCell<>() {
            private final Button btnRemover = new Button("Remover");
            {
                btnRemover.getStyleClass().addAll(Styles.DANGER);
                btnRemover.setOnAction(e -> {
                    ItemFatura it = getTableView().getItems().get(getIndex());
                    removerItem(it);
                });
            }
            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : btnRemover);
            }
        });
        tabelaItens.setEditable(true);
        colItemProduto.setEditable(false);
        colItemQtd.setEditable(false);
        colItemPreco.setEditable(false);
        colItemIva.setEditable(false);
        colItemTotal.setEditable(false);
        colItemAcao.setEditable(false);
        tabelaItens.getColumns().setAll(colItemProduto, colItemQtd, colItemPreco, colItemIva, colItemDesconto, colItemTotal, colItemAcao);
        tabelaItens.setData(itensObservable);
        VBox.setVgrow(tabelaItens, Priority.ALWAYS);

        lblSubtotal.setStyle("-fx-font-weight: bold; -fx-font-size: 13px; -fx-text-fill: #334155;");
        lblTotalIva.setStyle("-fx-font-weight: bold; -fx-font-size: 13px; -fx-text-fill: #334155;");
        lblTotalGeral.setStyle("-fx-font-weight: bold; -fx-font-size: 18px; -fx-text-fill: #217346;");

        HBox totals = new HBox(20,
                new Label("Subtotal:"), lblSubtotal,
                new Label("IVA:"), lblTotalIva,
                new Label("TOTAL GERAL:"), lblTotalGeral);
        totals.setAlignment(Pos.CENTER_RIGHT);
        totals.setPadding(new Insets(12, 16, 12, 16));
        totals.setStyle("-fx-background-color: #F4F9F6; -fx-border-color: #CBE2D3; -fx-border-radius: 8; -fx-background-radius: 8;");

        VBox formCard = new VBox(8, form);
        formCard.setPadding(new Insets(12, 14, 12, 14));
        formCard.setStyle("-fx-background-color: white; -fx-border-color: #E2E8F0; -fx-border-radius: 8; -fx-background-radius: 8;");

        VBox addCard = new VBox(8, addBox);
        addCard.setPadding(new Insets(10, 14, 10, 14));
        addCard.setStyle("-fx-background-color: #F8FAFC; -fx-border-color: #E2E8F0; -fx-border-radius: 8; -fx-background-radius: 8;");

        root.getChildren().addAll(formCard, addCard, tabelaItens, totals);
        return root;
    }

    private HBox buildFooter() {
        HBox box = new HBox(10);
        box.setAlignment(Pos.CENTER_RIGHT);
        box.setPadding(new Insets(12, 0, 0, 0));

        btnRascunho.getStyleClass().addAll(Styles.BUTTON_OUTLINED);
        btnRascunho.setGraphic(new FontIcon(Feather.SAVE));
        btnRascunho.setOnAction(e -> handleSalvarRascunho());

        btnSalvar.getStyleClass().addAll(Styles.SUCCESS);
        btnSalvar.setGraphic(new FontIcon(Feather.CHECK_CIRCLE));
        String textoEmitir = tipoDocumento == null ? "Emitir" : "Emitir " + tipoDocumento.getDescricao();
        btnSalvar.setText(textoEmitir);
        btnSalvar.setOnAction(e -> handleEmitir());

        box.getChildren().addAll(btnRascunho, btnSalvar);
        return box;
    }

    private void showNovoClienteModal() {
        ClienteFormView form = new ClienteFormView(clienteService, null, (novo) -> {
            cbCliente.setItems(FXCollections.observableArrayList(clienteService.findAll()));
            cbCliente.setValue(novo);
        });
        form.setPrefSize(800, 600);
        modalService.create()
                .title("Novo Cliente (Rápido)")
                .content(form)
                .buildAndShow();
    }

    private void handleAdicionarItem() {
        Produto produto = cbProduto.getValue();
        if (produto == null) {
            modalService.create()
                    .title("Erro")
                    .content(new Label("Selecione um produto."))
                    .autoSize()
                    .withCancelButton("Fechar")
                    .buildAndShow();
            return;
        }

        if (produto.getPercentualIva() != null && produto.getPercentualIva().compareTo(BigDecimal.ZERO) == 0) {
            String codigo = txtCodigoIsencao.getText() != null ? txtCodigoIsencao.getText().trim() : "";
            if (codigo.isBlank()) {
                modalService.create()
                    .title("Conformidade AGT")
                    .content(new Label("O produto selecionado está isento de IVA.\nInforme o Código de Isenção (formato Mxx, ex: M00)."))
                    .autoSize()
                    .withCancelButton("Corrigir")
                    .buildAndShow();
                txtCodigoIsencao.requestFocus();
                return;
            }
            if (!codigo.matches("M\\d{2}")) {
                modalService.create()
                    .title("Conformidade AGT")
                    .content(new Label("Código de Isenção inválido ('" + codigo + "').\nUse o formato Mxx (ex: M00, M02)."))
                    .autoSize()
                    .withCancelButton("Corrigir")
                    .buildAndShow();
                txtCodigoIsencao.requestFocus();
                return;
            }
        }
        int qtd;
        try {
            qtd = Integer.parseInt(txtQuantidade.getText());
            if (qtd <= 0) throw new NumberFormatException();
        } catch (NumberFormatException ex) {
            modalService.create()
                    .title("Erro")
                    .content(new Label("Quantidade inválida."))
                    .autoSize()
                    .withCancelButton("Fechar")
                    .buildAndShow();
            return;
        }
        if (produto.getStock() != null && produto.getStock() < qtd) {
            modalService.create()
                    .title("Erro")
                    .content(new Label("Stock insuficiente. Disponível: " + produto.getStock()))
                    .autoSize()
                    .withCancelButton("Fechar")
                    .buildAndShow();
            return;
        }
        ItemFatura item = new ItemFatura();
        item.setDescricao(produto.getNome());
        item.setQuantidade(qtd);
        item.setPrecoUnitario(produto.getPrecoUnitario());
        item.setPercentualIva(produto.getPercentualIva());
        item.setProduto(produto);

        if (produto.getPercentualIva() != null && produto.getPercentualIva().compareTo(BigDecimal.ZERO) == 0) {
            String codigo = txtCodigoIsencao.getText() != null ? txtCodigoIsencao.getText().trim() : null;
            String motivo = txtMotivoIsencao.getText() != null ? txtMotivoIsencao.getText().trim() : null;
            item.setCodigoIsencao(codigo);
            item.setMotivoIsencao(motivo);
        }

        item.calculateTotals();
        faturaAtual.addItem(item);
        itensObservable.add(item);
        atualizarTotais();
        cbProduto.setValue(null);
        txtQuantidade.setText("1");
        txtCodigoIsencao.clear();
        txtMotivoIsencao.clear();
        cbProduto.requestFocus();
    }

    private void updateIsencaoFieldsState(Produto produto) {
        boolean isIsento = produto != null && produto.getPercentualIva() != null && produto.getPercentualIva().compareTo(BigDecimal.ZERO) == 0;
        txtCodigoIsencao.setDisable(!isIsento);
        txtMotivoIsencao.setDisable(!isIsento);
        if (!isIsento) {
            txtCodigoIsencao.clear();
            txtMotivoIsencao.clear();
        }
    }

    private void removerItem(ItemFatura item) {
        faturaAtual.removeItem(item);
        itensObservable.remove(item);
        atualizarTotais();
    }

    private void atualizarTotais() {
        faturaAtual.recalculateTotals();
        lblSubtotal.setText(CURRENCY_FORMAT.format(faturaAtual.getSubtotal()));
        lblTotalIva.setText(CURRENCY_FORMAT.format(faturaAtual.getIva()));
        lblTotalGeral.setText(CURRENCY_FORMAT.format(faturaAtual.getTotal()));
    }

    private void recalcularVencimento() {
        if (condicaoPagamentoService == null) return;
        LocalDate emissao = dpEmissao.getValue();
        CondicaoPagamento condicao = cbCondicao.getValue();
        if (emissao != null && condicao != null) {
            dpVencimento.setValue(condicaoPagamentoService.calcularVencimento(emissao, condicao, emissao));
        }
    }

    private BigDecimal limiteDesconto(Produto produto) {
        if (regraDescontoService != null) {
            return regraDescontoService.maxPercentFor(produto).orElse(regraDescontoService.fallbackPolicy(produto));
        }
        return new BigDecimal("100");
    }

    private void aplicarDesconto(ItemFatura item, String texto) {
        BigDecimal perc;
        try {
            perc = new BigDecimal((texto == null ? "" : texto.trim()).replace(",", "."));
        } catch (NumberFormatException ex) {
            perc = BigDecimal.ZERO;
        }
        if (perc.compareTo(BigDecimal.ZERO) < 0) perc = BigDecimal.ZERO;
        BigDecimal limite = limiteDesconto(item.getProduto());
        if (perc.compareTo(limite) > 0) {
            modalService.create()
                    .title("Desconto acima do limite")
                    .content(new Label("O desconto máximo permitido para este artigo é "
                            + limite.stripTrailingZeros().toPlainString() + "%."))
                    .autoSize()
                    .withCancelButton("OK")
                    .buildAndShow();
            perc = limite;
        }
        item.setDescontoPercentual(perc);
        item.calculateTotals();
        atualizarTotais();
        tabelaItens.refresh();
    }

    private class EditingDescontoCell extends TableCell<ItemFatura, String> {
        private final TextField field = new TextField();

        {
            field.setOnAction(e -> commit());
            field.focusedProperty().addListener((obs, o, f) -> { if (!f) commit(); });
        }

        private void commit() {
            if (!isEditing()) return;
            ItemFatura item = getTableView().getItems().get(getIndex());
            aplicarDesconto(item, field.getText());
            cancelEdit();
        }

        @Override
        protected void updateItem(String value, boolean empty) {
            super.updateItem(value, empty);
            if (empty) {
                setText(null);
                setGraphic(null);
                return;
            }
            if (isEditing()) {
                setText(null);
                if (field.getText() == null || field.getText().isEmpty()) {
                    field.setText(getItemValue());
                }
                setGraphic(field);
            } else {
                setGraphic(null);
                setText(getItemValue());
            }
        }

        private String getItemValue() {
            ItemFatura item = getTableView().getItems().get(getIndex());
            return item.getDescontoPercentual() != null ? item.getDescontoPercentual().stripTrailingZeros().toPlainString() : "0";
        }

        @Override
        public void startEdit() {
            super.startEdit();
            field.setText(getItemValue());
            setText(null);
            setGraphic(field);
        }

        @Override
        public void cancelEdit() {
            super.cancelEdit();
            setGraphic(null);
            setText(getItemValue());
        }
    }

    private boolean validarFatura() {
        if (cbCliente.getValue() == null) {
            modalService.create()
                    .title("Erro")
                    .content(new Label("Selecione o cliente."))
                    .autoSize()
                    .withCancelButton("Fechar")
                    .buildAndShow();
            return false;
        }
        
        if (dpEmissao.getValue() != null && dpEmissao.getValue().isAfter(LocalDate.now())) {
            modalService.create()
                    .title("Conformidade AGT")
                    .content(new Label("A data de emissão não pode ser futura (Norma AGT)."))
                    .autoSize()
                    .withCancelButton("Corrigir")
                    .buildAndShow();
            return false;
        }

        String nif = cbCliente.getValue().getNif();
        String nifMsg = ao.allon.kubata.faturacao.util.AngolaValidationUtils.validateNifMessage(nif);
        if (nifMsg != null) {
            modalService.create()
                    .title("Erro")
                    .content(new Label(nifMsg))
                    .autoSize()
                    .withCancelButton("Fechar")
                    .buildAndShow();
            return false;
        }
        if (dpEmissao.getValue() == null || dpVencimento.getValue() == null) {
            modalService.create()
                    .title("Erro")
                    .content(new Label("Datas são obrigatórias."))
                    .autoSize()
                    .withCancelButton("Fechar")
                    .buildAndShow();
            return false;
        }
        if (tabelaItens.getItems().stream().anyMatch(it -> it.getPercentualIva() == null)) {
            modalService.create()
                    .title("IVA obrigatório")
                    .content(new Label("Todos os artigos devem ter uma taxa de IVA configurada antes de guardar o documento."))
                    .autoSize()
                    .withCancelButton("Fechar")
                    .buildAndShow();
            return false;
        }
        if (tabelaItens.getItems().stream().anyMatch(it -> it.getDescricao() == null || it.getDescricao().isBlank())) {
            modalService.create()
                    .title("Erro")
                    .content(new Label("Descrição dos itens é obrigatória."))
                    .autoSize()
                    .withCancelButton("Fechar")
                    .buildAndShow();
            return false;
        }
        return true;
    }

    private void prepararFatura() {
        faturaAtual.setTipoDocumento(tipoDocumento);
        faturaAtual.setCliente(cbCliente.getValue());
        faturaAtual.setDataEmissao(dpEmissao.getValue());
        faturaAtual.setDataVencimento(dpVencimento.getValue());
        if (condicaoPagamentoService != null) {
            faturaAtual.setCondicaoPagamento(cbCondicao.getValue());
        }
        if (tipoDocumento == TipoDocumento.FATURA_RECIBO || tipoDocumento == TipoDocumento.VENDA_A_DINHEIRO) {
            faturaAtual.setMetodoPagamento(cbMetodoPagamento.getValue() != null
                    ? cbMetodoPagamento.getValue() : MetodoPagamento.DINHEIRO);
        }
        for (ItemFatura item : faturaAtual.getItens()) {
            item.setFatura(faturaAtual);
        }
        faturaAtual.setModoFormacao(chkModoFormacao.isSelected());
    }

    private void handleSalvarRascunho() {
        if (!validarFatura()) return;
        try {
            prepararFatura();
            faturaAtual = faturaService.salvar(faturaAtual);
            modalService.create()
                    .title("Rascunho gravado")
                    .content(new Label("O rascunho " + faturaAtual.getNumero() + " foi gravado com sucesso."))
                    .autoSize()
                    .withCancelButton("Fechar")
                    .buildAndShow();
            limparFormulario();
            notificarSalvo();
        } catch (Exception e) {
            modalService.create()
                    .title("Erro")
                    .content(new Label("Erro ao salvar: " + e.getMessage()))
                    .autoSize()
                    .withCancelButton("Fechar")
                    .buildAndShow();
        }
    }

    private void handleEmitir() {
        if (!validarFatura()) return;
        if (faturaAtual.getItens().isEmpty()) {
            modalService.create()
                    .title("Erro")
                    .content(new Label("Adicione pelo menos um item para emitir."))
                    .autoSize()
                    .withCancelButton("Fechar")
                    .buildAndShow();
            return;
        }

        // Validação Rigorosa de Motivos de Isenção (Norma AGT)
        for (ItemFatura item : faturaAtual.getItens()) {
            if (item.getPercentualIva() == null) {
                modalService.create()
                        .title("Taxa de IVA em falta")
                        .content(new Label("O artigo '" + item.getDescricao() + "' não tem uma taxa de IVA configurada. Corrija o produto antes de emitir o documento."))
                        .autoSize()
                        .withCancelButton("Fechar")
                        .buildAndShow();
                return;
            }
            if (item.getPercentualIva().compareTo(BigDecimal.ZERO) == 0) {
                if (item.getCodigoIsencao() == null || item.getCodigoIsencao().isBlank()) {
                    modalService.create()
                            .title("Conformidade AGT")
                            .content(new Label("O item '" + item.getDescricao() + "' está isento de IVA.\nÉ obrigatório selecionar um motivo de isenção válido conforme a tabela da AGT."))
                            .autoSize()
                            .withCancelButton("Corrigir")
                            .buildAndShow();
                    return;
                }
            }
        }

        try {
            prepararFatura();
            faturaAtual = faturaService.salvarEEmitir(faturaAtual);
            modalService.create()
                    .title("Documento emitido")
                    .content(new Label(tipoDocumento.getCodigo() + " " + faturaAtual.getNumero() + " emitido e gravado com sucesso."))
                    .autoSize()
                    .withCancelButton("Fechar")
                    .buildAndShow();
            limparFormulario();
            notificarSalvo();
        } catch (Exception e) {
            modalService.create()
                    .title("Erro")
                    .content(new Label("Erro ao emitir: " + e.getMessage()))
                    .autoSize()
                    .withCancelButton("Fechar")
                    .buildAndShow();
        }
    }

    private void limparFormulario() {
        cbCliente.setValue(null);
        dpEmissao.setValue(LocalDate.now());
        dpVencimento.setValue(LocalDate.now().plusDays(30));
        cbProduto.setValue(null);
        txtQuantidade.setText("1");
        txtCodigoIsencao.clear();
        txtMotivoIsencao.clear();
        if (tipoDocumento == TipoDocumento.FATURA_RECIBO || tipoDocumento == TipoDocumento.VENDA_A_DINHEIRO) {
            cbMetodoPagamento.setValue(MetodoPagamento.DINHEIRO);
        }
        itensObservable.clear();
        faturaAtual = new Fatura();
        faturaAtual.setTipoDocumento(tipoDocumento);
        faturaAtual.setDataEmissao(LocalDate.now());
        faturaAtual.setDataVencimento(LocalDate.now().plusDays(30));
        atualizarTotais();
    }

    private void carregarFaturaExistente(Fatura existente) {
        faturaAtual = existente;
        tipoDocumento = existente.getTipoDocumento() != null ? existente.getTipoDocumento() : tipoDocumento;
        cbCliente.setItems(FXCollections.observableArrayList(clienteService.findAll()));
        cbCliente.setValue(existente.getCliente());
        if (condicaoPagamentoService != null) {
            cbCondicao.setValue(existente.getCondicaoPagamento());
        }
        dpEmissao.setValue(existente.getDataEmissao());
        dpVencimento.setValue(existente.getDataVencimento());
        itensObservable.setAll(existente.getItens());
        tabelaItens.setItems(itensObservable);
        atualizarTotais();
    }
}
