package ao.allon.kubata.faturacao.view;

import ao.allon.kubata.faturacao.domain.*;
import ao.allon.kubata.faturacao.domain.enums.StatusFatura;
import ao.allon.kubata.faturacao.domain.enums.TipoDocumento;
import ao.allon.kubata.faturacao.service.ClienteService;
import ao.allon.kubata.faturacao.service.DevolucaoService;
import ao.allon.kubata.faturacao.service.FaturaService;
import ao.allon.kubata.faturacao.service.ProdutoService;
import ao.allon.kubata.faturacao.ui.modal.ModalService;
import ao.allon.kubata.faturacao.ui.util.AlertUtils;
import ao.allon.kubata.faturacao.ui.util.IconUtils;
import atlantafx.base.theme.Styles;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import org.kordamp.ikonli.feather.Feather;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class NovaDevolucaoView extends BorderPane {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final DevolucaoService devolucaoService;
    private final FaturaService faturaService;
    private final ClienteService clienteService;
    private final ProdutoService produtoService;
    private final ModalService modalService;
    private final Runnable onSuccess;

    private ComboBox<Cliente> cbCliente;
    private ComboBox<Fatura> cbFaturaOrigem;
    private Label lblFaturaStatus;
    private TextArea txtMotivo;

    private ComboBox<Produto> cbProduto;
    private Label lblQtdMax;
    private TextField txtQuantidade;
    private TextArea txtMotivoItem;
    private TableView<ItemDevolucao> tabelaItens;

    /** Mapeamento produtoId -> item da fatura seleccionada (preço e quantidade reais). */
    private final Map<Long, ItemFatura> itensDaFaturaPorProduto = new HashMap<>();

    private final Devolucao devolucaoAtual = new Devolucao();
    private final ObservableList<ItemDevolucao> itensObservable = FXCollections.observableArrayList();

    public NovaDevolucaoView(DevolucaoService devolucaoService, FaturaService faturaService,
                             ClienteService clienteService, ProdutoService produtoService,
                             ModalService modalService) {
        this(devolucaoService, faturaService, clienteService, produtoService, modalService, null);
    }

    public NovaDevolucaoView(DevolucaoService devolucaoService, FaturaService faturaService,
                             ClienteService clienteService, ProdutoService produtoService,
                             ModalService modalService, Runnable onSuccess) {
        this.devolucaoService = devolucaoService;
        this.faturaService = faturaService;
        this.clienteService = clienteService;
        this.produtoService = produtoService;
        this.modalService = modalService;
        this.onSuccess = onSuccess;

        initialize();
    }

    private void initialize() {
        setPadding(new Insets(16));
        setCenter(buildForm());
        setBottom(buildFooter());
    }

    private VBox buildForm() {
        VBox root = new VBox(14);

        // Cabeçalho
        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        ColumnConstraints cLabel = new ColumnConstraints();
        cLabel.setMinWidth(110);
        ColumnConstraints cField = new ColumnConstraints();
        cField.setHgrow(Priority.ALWAYS);
        cField.setFillWidth(true);
        grid.getColumnConstraints().addAll(cLabel, cField);

        cbCliente = new ComboBox<>();
        cbCliente.setMaxWidth(Double.MAX_VALUE);
        cbCliente.setPromptText("Selecione o cliente");
        cbCliente.setItems(FXCollections.observableArrayList(clienteService.findAll()));
        cbCliente.setConverter(new StringConverter<>() {
            @Override public String toString(Cliente c) {
                if (c == null) return "";
                String nif = c.getNif() != null && !c.getNif().isBlank() ? " (" + c.getNif() + ")" : "";
                return c.getNome() + nif;
            }
            @Override public Cliente fromString(String s) { return null; }
        });
        cbCliente.valueProperty().addListener((obs, oldVal, newVal) -> carregarFaturasDoCliente());

        cbFaturaOrigem = new ComboBox<>();
        cbFaturaOrigem.setMaxWidth(Double.MAX_VALUE);
        cbFaturaOrigem.setDisable(true);
        cbFaturaOrigem.setPromptText("Selecione primeiro o cliente");
        cbFaturaOrigem.setConverter(new StringConverter<>() {
            @Override public String toString(Fatura f) {
                if (f == null) return "";
                String data = f.getDataEmissao() != null ? f.getDataEmissao().format(DATE_FMT) : "-";
                String total = f.getTotal() != null ? String.format("%,.2f Kz", f.getTotal()) : "-";
                String status = f.getStatus() != null ? f.getStatus().name() : "-";
                return f.getNumero() + " · " + data + " · " + status + " · " + total;
            }
            @Override public Fatura fromString(String s) { return null; }
        });
        cbFaturaOrigem.valueProperty().addListener((obs, oldVal, newVal) -> carregarItensDaFatura());

        lblFaturaStatus = new Label();
        lblFaturaStatus.getStyleClass().add(Styles.TEXT_MUTED);
        lblFaturaStatus.setStyle("-fx-font-size: 11.5px;");
        lblFaturaStatus.setWrapText(true);
        lblFaturaStatus.setVisible(false);
        lblFaturaStatus.setManaged(false);

        VBox faturaBox = new VBox(4, cbFaturaOrigem, lblFaturaStatus);

        txtMotivo = new TextArea();
        txtMotivo.setPromptText("Descreva o motivo geral da devolução...");
        txtMotivo.setPrefRowCount(2);

        grid.addRow(0, new Label("Cliente:"), cbCliente);
        grid.addRow(1, new Label("Fatura Origem:"), faturaBox);
        grid.addRow(2, new Label("Motivo Geral:"), txtMotivo);

        // Adição de Itens
        VBox itemBox = new VBox(10);
        itemBox.setStyle("-fx-border-color: -color-border-default; -fx-border-width: 1; -fx-border-radius: 6; -fx-padding: 12;");
        Label lblSecaoItens = new Label("Adicionar Itens da Fatura");
        lblSecaoItens.setStyle("-fx-font-weight: bold;");
        itemBox.getChildren().add(lblSecaoItens);

        HBox inputLine = new HBox(10);
        inputLine.setAlignment(Pos.CENTER_LEFT);

        cbProduto = new ComboBox<>();
        cbProduto.setPromptText("Selecione a fatura origem");
        cbProduto.setPrefWidth(280);
        cbProduto.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(cbProduto, Priority.ALWAYS);
        cbProduto.setDisable(true);
        cbProduto.setConverter(new StringConverter<>() {
            @Override public String toString(Produto p) {
                if (p == null) return "";
                ItemFatura it = p.getId() != null ? itensDaFaturaPorProduto.get(p.getId()) : null;
                if (it != null) {
                    int maxQtd = resolverQuantidadeItem(it);
                    String preco = it.getPrecoUnitario() != null ? String.format("%,.2f Kz", it.getPrecoUnitario()) : "-";
                    return p.getNome() + " (Qtd: " + maxQtd + " · " + preco + ")";
                }
                return p.getNome();
            }
            @Override public Produto fromString(String s) { return null; }
        });
        cbProduto.valueProperty().addListener((obs, oldP, newP) -> atualizarHintQuantidade(newP));

        lblQtdMax = new Label();
        lblQtdMax.getStyleClass().add(Styles.TEXT_MUTED);
        lblQtdMax.setStyle("-fx-font-size: 11px;");

        txtQuantidade = new TextField("1");
        txtQuantidade.setPrefWidth(65);

        Button btnAdd = new Button("Adicionar", IconUtils.icon(Feather.PLUS, IconUtils.SIZE_SMALL));
        btnAdd.getStyleClass().add(Styles.ACCENT);
        btnAdd.setOnAction(e -> adicionarItem());

        inputLine.getChildren().addAll(new Label("Produto:"), cbProduto, new Label("Qtd:"), txtQuantidade, btnAdd);

        txtMotivoItem = new TextArea();
        txtMotivoItem.setPromptText("Motivo específico do item (opcional)");
        txtMotivoItem.setPrefRowCount(1);

        itemBox.getChildren().addAll(inputLine, lblQtdMax, txtMotivoItem);

        // Tabela
        tabelaItens = new TableView<>();
        tabelaItens.setItems(itensObservable);
        tabelaItens.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        tabelaItens.setPrefHeight(200);
        tabelaItens.setPlaceholder(new Label("Nenhum item adicionado à devolução."));

        TableColumn<ItemDevolucao, String> colProd = new TableColumn<>("Produto");
        colProd.setCellValueFactory(c -> new javafx.beans.property.SimpleStringProperty(
                c.getValue().getProduto() != null ? c.getValue().getProduto().getNome() : "-"));

        TableColumn<ItemDevolucao, Integer> colQtd = new TableColumn<>("Qtd");
        colQtd.setCellValueFactory(new PropertyValueFactory<>("quantidade"));
        colQtd.setMaxWidth(80);

        TableColumn<ItemDevolucao, String> colValor = new TableColumn<>("Valor Unit.");
        colValor.setCellValueFactory(c -> new javafx.beans.property.SimpleStringProperty(
                c.getValue().getValorUnitario() != null
                        ? String.format("%,.2f Kz", c.getValue().getValorUnitario())
                        : "-"));

        TableColumn<ItemDevolucao, String> colMotivo = new TableColumn<>("Motivo");
        colMotivo.setCellValueFactory(new PropertyValueFactory<>("motivoItem"));

        TableColumn<ItemDevolucao, Void> colAcao = new TableColumn<>("Ação");
        colAcao.setMaxWidth(70);
        colAcao.setCellFactory(param -> new TableCell<>() {
            private final Button btnRemover = new Button("", IconUtils.icon(Feather.TRASH, IconUtils.SIZE_SMALL));
            {
                btnRemover.getStyleClass().addAll(Styles.BUTTON_ICON, Styles.DANGER);
                btnRemover.setOnAction(e -> {
                    ItemDevolucao item = getTableRow() != null ? getTableRow().getItem() : null;
                    if (item == null) return;
                    devolucaoAtual.removeItem(item);
                    itensObservable.remove(item);
                });
            }
            @Override protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : btnRemover);
            }
        });

        tabelaItens.getColumns().addAll(colProd, colQtd, colValor, colMotivo, colAcao);

        root.getChildren().addAll(grid, new Separator(), itemBox, tabelaItens);
        return root;
    }

    private HBox buildFooter() {
        HBox box = new HBox(10);
        box.setAlignment(Pos.CENTER_RIGHT);
        box.setPadding(new Insets(12, 0, 0, 0));

        Button btnSalvar = new Button("Salvar Solicitação", IconUtils.icon(Feather.CHECK, IconUtils.SIZE_SMALL));
        btnSalvar.getStyleClass().add(Styles.SUCCESS);
        btnSalvar.setOnAction(e -> salvar());

        box.getChildren().add(btnSalvar);
        return box;
    }

    private void carregarFaturasDoCliente() {
        cbFaturaOrigem.getSelectionModel().clearSelection();
        cbFaturaOrigem.getItems().clear();
        limparItensSelecionados();

        Cliente c = cbCliente.getValue();
        if (c == null || c.getId() == null) {
            cbFaturaOrigem.setDisable(true);
            cbFaturaOrigem.setPromptText("Selecione primeiro o cliente");
            mostrarStatusFatura(null);
            return;
        }

        try {
            List<Fatura> faturas = faturaService.findByCliente(c.getId()).stream()
                    .filter(this::isFaturaElegivelParaDevolucao)
                    .sorted(Comparator.comparing(
                            Fatura::getDataEmissao,
                            Comparator.nullsLast(Comparator.reverseOrder())))
                    .toList();

            if (faturas.isEmpty()) {
                cbFaturaOrigem.setDisable(true);
                cbFaturaOrigem.setPromptText("Sem faturas elegíveis para este cliente");
                mostrarStatusFatura("Este cliente não possui faturas EMITIDAS ou PAGAS elegíveis para devolução.");
            } else {
                cbFaturaOrigem.setItems(FXCollections.observableArrayList(faturas));
                cbFaturaOrigem.setDisable(false);
                cbFaturaOrigem.setPromptText("Selecione uma fatura (" + faturas.size() + " encontrada"
                        + (faturas.size() == 1 ? "" : "s") + ")");
                mostrarStatusFatura(faturas.size() + " fatura(s) disponível(eis) para devolução.");
            }
        } catch (Exception ex) {
            cbFaturaOrigem.setDisable(true);
            mostrarStatusFatura("Não foi possível carregar as faturas deste cliente.");
            AlertUtils.showExceptionAlert("Erro", "Falha ao listar faturas do cliente.", ex);
        }
    }

    private boolean isFaturaElegivelParaDevolucao(Fatura f) {
        if (f == null || f.getStatus() == null) {
            return false;
        }
        boolean statusOk = f.getStatus() == StatusFatura.EMITIDA || f.getStatus() == StatusFatura.PAGA;
        if (!statusOk) {
            return false;
        }
        if (f.getSerie() != null && f.getSerie().getTipoDocumento() != null) {
            TipoDocumento tipo = f.getSerie().getTipoDocumento();
            return tipo == TipoDocumento.FATURA
                    || tipo == TipoDocumento.FATURA_RECIBO
                    || tipo == TipoDocumento.VENDA_A_DINHEIRO;
        }
        return true;
    }

    private void carregarItensDaFatura() {
        limparItensSelecionados();

        Fatura selecionada = cbFaturaOrigem.getValue();
        if (selecionada == null || selecionada.getId() == null) {
            cbProduto.setDisable(true);
            cbProduto.setPromptText("Selecione a fatura origem");
            return;
        }

        try {
            Fatura completa = faturaService.findByIdWithItens(selecionada.getId()).orElse(selecionada);
            List<ItemFatura> itensFatura = completa.getItens() != null ? completa.getItens() : List.of();

            List<Produto> produtos = new java.util.ArrayList<>();
            for (ItemFatura it : itensFatura) {
                if (it.getProduto() != null && it.getProduto().getId() != null) {
                    itensDaFaturaPorProduto.put(it.getProduto().getId(), it);
                    produtos.add(it.getProduto());
                }
            }

            if (produtos.isEmpty()) {
                cbProduto.setItems(FXCollections.observableArrayList(produtoService.findAll()));
                cbProduto.setPromptText("Selecione o produto");
                lblQtdMax.setText("Aviso: esta fatura não contém itens associados a produtos.");
            } else {
                cbProduto.setItems(FXCollections.observableArrayList(produtos));
                cbProduto.setPromptText("Selecione o produto da fatura");
                lblQtdMax.setText("");
            }
            cbProduto.setDisable(false);
        } catch (Exception ex) {
            cbProduto.setDisable(true);
            AlertUtils.showExceptionAlert("Erro", "Falha ao carregar itens da fatura seleccionada.", ex);
        }
    }

    private void limparItensSelecionados() {
        itensDaFaturaPorProduto.clear();
        cbProduto.getSelectionModel().clearSelection();
        cbProduto.getItems().clear();
        cbProduto.setDisable(true);
        lblQtdMax.setText("");
        devolucaoAtual.getItens().clear();
        itensObservable.clear();
    }

    private void atualizarHintQuantidade(Produto p) {
        if (p == null || p.getId() == null) {
            lblQtdMax.setText("");
            return;
        }
        ItemFatura it = itensDaFaturaPorProduto.get(p.getId());
        if (it != null) {
            int max = resolverQuantidadeItem(it);
            lblQtdMax.setText("Quantidade faturada disponível para devolução: " + max);
        } else {
            lblQtdMax.setText("");
        }
    }

    private int resolverQuantidadeItem(ItemFatura it) {
        if (it == null) return 0;
        if (it.getQuantidadeDecimal() != null && it.getQuantidadeDecimal().compareTo(BigDecimal.ZERO) > 0) {
            return it.getQuantidadeDecimal().intValue();
        }
        return it.getQuantidade() != null ? it.getQuantidade() : 0;
    }

    private void mostrarStatusFatura(String msg) {
        boolean show = msg != null && !msg.isBlank();
        lblFaturaStatus.setText(show ? msg : "");
        lblFaturaStatus.setVisible(show);
        lblFaturaStatus.setManaged(show);
    }

    private void adicionarItem() {
        Produto p = cbProduto.getValue();
        if (p == null) {
            AlertUtils.showWarningAlert("Produto", "Selecione um produto para adicionar.");
            return;
        }

        int qtd;
        try {
            qtd = Integer.parseInt(txtQuantidade.getText().trim());
            if (qtd <= 0) throw new NumberFormatException();
        } catch (Exception e) {
            AlertUtils.showWarningAlert("Quantidade", "Informe uma quantidade inteira válida maior que zero.");
            return;
        }

        int qtdJaAdicionada = itensObservable.stream()
                .filter(i -> i.getProduto() != null && p.getId() != null && p.getId().equals(i.getProduto().getId()))
                .mapToInt(ItemDevolucao::getQuantidade)
                .sum();

        ItemFatura itemFatura = p.getId() != null ? itensDaFaturaPorProduto.get(p.getId()) : null;
        if (itemFatura != null) {
            int max = resolverQuantidadeItem(itemFatura);
            if (max > 0 && (qtdJaAdicionada + qtd) > max) {
                AlertUtils.showWarningAlert(
                        "Quantidade excedida",
                        "A quantidade total a devolver (" + (qtdJaAdicionada + qtd)
                                + ") excede a quantidade faturada (" + max + ") para \"" + p.getNome() + "\".");
                return;
            }
        }

        ItemDevolucao existente = itensObservable.stream()
                .filter(i -> i.getProduto() != null && p.getId() != null && p.getId().equals(i.getProduto().getId()))
                .findFirst()
                .orElse(null);

        if (existente != null) {
            existente.setQuantidade(existente.getQuantidade() + qtd);
            if (txtMotivoItem.getText() != null && !txtMotivoItem.getText().isBlank()) {
                existente.setMotivoItem(txtMotivoItem.getText().trim());
            }
            existente.calculateTotal();
            tabelaItens.refresh();
        } else {
            ItemDevolucao item = new ItemDevolucao();
            item.setProduto(p);
            item.setQuantidade(qtd);
            item.setMotivoItem(txtMotivoItem.getText());
            BigDecimal valorUnitario = (itemFatura != null && itemFatura.getPrecoUnitario() != null)
                    ? itemFatura.getPrecoUnitario()
                    : p.getPrecoUnitario();
            item.setValorUnitario(valorUnitario);
            item.calculateTotal();

            devolucaoAtual.addItem(item);
            itensObservable.add(item);
        }

        cbProduto.setValue(null);
        txtQuantidade.setText("1");
        txtMotivoItem.clear();
        lblQtdMax.setText("");
    }

    private void salvar() {
        if (cbCliente.getValue() == null) {
            AlertUtils.showWarningAlert("Validação", "Selecione o cliente.");
            return;
        }
        if (cbFaturaOrigem.getValue() == null) {
            AlertUtils.showWarningAlert("Validação", "Selecione a fatura de origem para permitir a geração da Nota de Crédito.");
            return;
        }
        if (itensObservable.isEmpty()) {
            AlertUtils.showWarningAlert("Validação", "Adicione pelo menos um item à devolução.");
            return;
        }

        devolucaoAtual.setCliente(cbCliente.getValue());
        devolucaoAtual.setFaturaOrigem(cbFaturaOrigem.getValue());
        devolucaoAtual.setMotivoSolicitacao(txtMotivo.getText());

        try {
            devolucaoService.criarSolicitacao(devolucaoAtual);
            if (onSuccess != null) {
                onSuccess.run();
            }
            AlertUtils.showInfoAlert("Sucesso", "Solicitação de devolução criada com sucesso.");
        } catch (Exception e) {
            AlertUtils.showExceptionAlert("Erro", "Falha ao criar solicitação de devolução.", e);
        }
    }
}
