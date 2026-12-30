package ao.allon.kubata.faturacao.view;

import ao.allon.kubata.core.ui.table.AdvancedTableView;
import ao.allon.kubata.core.ui.table.TableUtils;
import ao.allon.kubata.core.domain.Fornecedor;
import ao.allon.kubata.faturacao.service.FornecedorService;
import ao.allon.kubata.faturacao.service.SessionManager;
import ao.allon.kubata.faturacao.ui.modal.ModalService;
import ao.allon.kubata.faturacao.ui.util.AlertUtils;
import ao.allon.kubata.faturacao.ui.util.IconUtils;
import atlantafx.base.controls.Card;
import atlantafx.base.controls.CustomTextField;
import atlantafx.base.theme.Styles;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.stage.FileChooser;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.*;

public class FornecedoresView extends BorderPane {

    private final FornecedorService fornecedorService;
    private final SessionManager sessionManager;
    private final ModalService modalService;
    private final ObservableList<Fornecedor> data = FXCollections.observableArrayList();
    private AdvancedTableView<Fornecedor> table;
    private CustomTextField searchField;

    // KPI Labels
    private Label lblTotalFornecedores;
    private Label lblAtivos;
    private Label lblAvaliacaoMedia;
    private Label lblTotalDivida;

    public FornecedoresView(FornecedorService fornecedorService, SessionManager sessionManager, ModalService modalService) {
        this.fornecedorService = fornecedorService;
        this.sessionManager = sessionManager;
        this.modalService = modalService;
        getStyleClass().add("fornecedores-view");
        initializeUI();
        refreshData();
    }

    private void initializeUI() {
        VBox content = new VBox(20);
        content.setPadding(new Insets(30));
        content.setFillWidth(true);

        // 1. Header
        content.getChildren().add(createHeader());

        // 2. KPI Cards
        content.getChildren().add(createKPISection());

        // 3. Filtros e Toolbar
        content.getChildren().add(createFiltersAndToolbar());

        // 4. Tabela
        content.getChildren().add(createTable());

        setCenter(content);
    }

    private HBox createHeader() {
        HBox header = new HBox(15);
        header.setAlignment(Pos.CENTER_LEFT);

        VBox titleBox = new VBox(5);
        Label title = new Label("Gestão de Fornecedores");
        title.getStyleClass().addAll(Styles.TITLE_2);
        title.setFont(Font.font("System", FontWeight.BOLD, 24));

        Label subtitle = new Label("Cadastro e avaliação de fornecedores");
        subtitle.getStyleClass().add(Styles.TEXT_MUTED);
        titleBox.getChildren().addAll(title, subtitle);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button btnExportar = new Button("Exportar", IconUtils.icon(Feather.DOWNLOAD, IconUtils.SIZE_SMALL));
        btnExportar.getStyleClass().addAll(Styles.BUTTON_OUTLINED);
        btnExportar.setOnAction(e -> exportarCSV());

        Button btnAtualizar = new Button("Atualizar", IconUtils.icon(Feather.REFRESH_CW, IconUtils.SIZE_SMALL));
        btnAtualizar.getStyleClass().addAll(Styles.BUTTON_OUTLINED, Styles.SUCCESS);
        btnAtualizar.setOnAction(e -> refreshData());

        header.getChildren().addAll(titleBox, spacer, btnExportar, btnAtualizar);
        return header;
    }

    private FlowPane createKPISection() {
        FlowPane pane = new FlowPane();
        pane.setHgap(20);
        pane.setVgap(20);
        pane.setAlignment(Pos.TOP_LEFT);

        lblTotalFornecedores = new Label("0");
        lblAtivos = new Label("0");
        lblAvaliacaoMedia = new Label("0.0");
        lblTotalDivida = new Label("Kz 0,00");

        pane.getChildren().addAll(
            createKPICard("Total Fornecedores", lblTotalFornecedores, Feather.USERS, Styles.ACCENT),
            createKPICard("Fornecedores Ativos", lblAtivos, Feather.USER_CHECK, Styles.SUCCESS),
            createKPICard("Avaliação Média", lblAvaliacaoMedia, Feather.STAR, Styles.WARNING),
            createKPICard("Total em Dívida", lblTotalDivida, Feather.DOLLAR_SIGN, Styles.DANGER)
        );

        return pane;
    }

    private Card createKPICard(String titulo, Label valorLabel, Feather icono, String colorStyle) {
        Card card = new Card();
        card.getStyleClass().addAll(Styles.ELEVATED_1);
        card.setMinWidth(180);
        card.setMaxWidth(220);

        VBox content = new VBox(8);
        content.setPadding(new Insets(15));

        HBox header = new HBox(10);
        header.setAlignment(Pos.CENTER_LEFT);

        FontIcon icon = new FontIcon(icono);
        icon.setIconSize(24);
        icon.getStyleClass().add(colorStyle);

        Label lblTitulo = new Label(titulo);
        lblTitulo.getStyleClass().add(Styles.TEXT_MUTED);
        lblTitulo.setWrapText(true);

        header.getChildren().addAll(icon, lblTitulo);

        valorLabel.getStyleClass().addAll(Styles.TITLE_3, colorStyle);
        valorLabel.setFont(Font.font("System", FontWeight.BOLD, 20));

        content.getChildren().addAll(header, valorLabel);
        card.setBody(content);

        return card;
    }

    private VBox createFiltersAndToolbar() {
        // Filtros
        HBox filters = new HBox(15);
        filters.setAlignment(Pos.CENTER_LEFT);
        filters.setPadding(new Insets(0, 0, 10, 0));

        searchField = new CustomTextField();
        searchField.setPromptText("Pesquisar por nome, NIF, email...");
        searchField.setLeft(IconUtils.icon(Feather.SEARCH, IconUtils.SIZE_SMALL));
        searchField.setPrefWidth(300);
        searchField.textProperty().addListener((obs, ov, nv) -> {
            String q = nv == null ? "" : nv.toLowerCase();
            table.setFilter(f ->
                q.isEmpty() ||
                (f.getNome() != null && f.getNome().toLowerCase().contains(q)) ||
                (f.getNif() != null && f.getNif().toLowerCase().contains(q)) ||
                (f.getEmail() != null && f.getEmail().toLowerCase().contains(q))
            );
        });

        filters.getChildren().addAll(searchField);

        // Toolbar
        HBox toolbar = new HBox(10);
        toolbar.setAlignment(Pos.CENTER_LEFT);

        Button btnNew = new Button("Novo Fornecedor", IconUtils.icon(Feather.PLUS, IconUtils.SIZE_SMALL));
        btnNew.getStyleClass().addAll(Styles.SUCCESS);
        btnNew.setOnAction(e -> openForm(null));

        Button btnEdit = new Button("Editar", IconUtils.icon(Feather.EDIT, IconUtils.SIZE_SMALL));
        btnEdit.setOnAction(e -> {
            Fornecedor f = table.getSelectionModel().getSelectedItem();
            if (f != null) openForm(f);
            else AlertUtils.showWarningAlert("Seleção", "Selecione um fornecedor.");
        });

        Button btnDelete = new Button("Excluir", IconUtils.icon(Feather.TRASH, IconUtils.SIZE_SMALL));
        btnDelete.getStyleClass().addAll(Styles.DANGER);
        btnDelete.setOnAction(e -> {
            Fornecedor f = table.getSelectionModel().getSelectedItem();
            if (f != null) deleteFornecedor(f);
            else AlertUtils.showWarningAlert("Seleção", "Selecione um fornecedor.");
        });

        Button btnDetalhes = new Button("Detalhes", IconUtils.icon(Feather.EYE, IconUtils.SIZE_SMALL));
        btnDetalhes.getStyleClass().add(Styles.BUTTON_OUTLINED);
        btnDetalhes.setOnAction(e -> {
            Fornecedor f = table.getSelectionModel().getSelectedItem();
            if (f != null) mostrarDetalhes(f);
            else AlertUtils.showWarningAlert("Seleção", "Selecione um fornecedor.");
        });

        // Permissões
        boolean canEdit = sessionManager.hasAccess("FORNECEDORES", "Editar");
        btnNew.setDisable(!canEdit);
        btnEdit.setDisable(!canEdit);
        btnDelete.setDisable(!canEdit);

        toolbar.getChildren().addAll(btnNew, btnEdit, btnDelete, new Separator(Orientation.VERTICAL), btnDetalhes);

        return new VBox(5, filters, toolbar);
    }

    private AdvancedTableView<Fornecedor> createTable() {
        table = new AdvancedTableView<>();
        table.setData(data);
        TableUtils.standardize(table);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPrefHeight(400);

        TableColumn<Fornecedor, String> colNome = new TableColumn<>("Nome");
        colNome.setCellValueFactory(new PropertyValueFactory<>("nome"));
        colNome.setMinWidth(200);

        TableColumn<Fornecedor, String> colNif = new TableColumn<>("NIF");
        colNif.setCellValueFactory(new PropertyValueFactory<>("nif"));
        colNif.setMinWidth(100);

        TableColumn<Fornecedor, String> colEmail = new TableColumn<>("Email");
        colEmail.setCellValueFactory(new PropertyValueFactory<>("email"));
        colEmail.setMinWidth(180);

        TableColumn<Fornecedor, String> colTel = new TableColumn<>("Telefone");
        colTel.setCellValueFactory(new PropertyValueFactory<>("telefone"));
        colTel.setMinWidth(120);

        TableColumn<Fornecedor, String> colCidade = new TableColumn<>("Cidade");
        colCidade.setCellValueFactory(new PropertyValueFactory<>("cidade"));
        colCidade.setMinWidth(110);

        TableColumn<Fornecedor, String> colTermos = new TableColumn<>("Termos Pgto");
        colTermos.setCellValueFactory(new PropertyValueFactory<>("termosPagamento"));
        colTermos.setMinWidth(100);

        TableColumn<Fornecedor, Integer> colAval = new TableColumn<>("Avaliação");
        colAval.setCellValueFactory(new PropertyValueFactory<>("avaliacao"));
        colAval.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(Integer item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                } else {
                    HBox stars = new HBox(2);
                    for (int i = 0; i < 5; i++) {
                        FontIcon star = new FontIcon(Feather.STAR);
                        star.setIconSize(12);
                        if (i < item) star.getStyleClass().add(Styles.WARNING);
                        else star.getStyleClass().add(Styles.TEXT_MUTED);
                        stars.getChildren().add(star);
                    }
                    setGraphic(stars);
                }
            }
        });
        colAval.setMinWidth(100);

        table.getColumns().addAll(colNome, colNif, colEmail, colTel, colCidade, colTermos, colAval);

        // Double click para editar (se tiver permissão) ou ver detalhes
        boolean canEditRow = sessionManager.hasAccess("FORNECEDORES", "Editar");
        table.setRowFactory(tv -> {
            TableRow<Fornecedor> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()) {
                    if (canEditRow) openForm(row.getItem());
                    else mostrarDetalhes(row.getItem());
                }
            });
            return row;
        });

        return table;
    }

    private void refreshData() {
        data.setAll(fornecedorService.findAll());
        table.setData(data);

        // Atualizar KPIs
        int total = data.size();
        int ativos = (int) data.stream().filter(f -> f.getAvaliacao() != null && f.getAvaliacao() >= 3).count();
        double avaliacaoMedia = data.stream()
            .filter(f -> f.getAvaliacao() != null)
            .mapToInt(Fornecedor::getAvaliacao)
            .average()
            .orElse(0.0);

        lblTotalFornecedores.setText(String.valueOf(total));
        lblAtivos.setText(String.valueOf(ativos));
        lblAvaliacaoMedia.setText(String.format("%.1f/5", avaliacaoMedia));
    }

    private void mostrarDetalhes(Fornecedor f) {
        String nome = safeText(f.getNome());
        String iniciais = nome.isBlank() ? "F" : nome.substring(0, 1).toUpperCase();

        Label avatar = new Label(iniciais);
        avatar.setAlignment(Pos.CENTER);
        avatar.setMinSize(48, 48);
        avatar.setMaxSize(48, 48);
        avatar.getStyleClass().addAll(Styles.TITLE_3, Styles.ACCENT);
        avatar.setStyle("-fx-background-color: -color-accent-subtle; -fx-background-radius: 50%;");

        Label lblNome = new Label(nome.isBlank() ? "Fornecedor" : nome);
        lblNome.getStyleClass().add(Styles.TITLE_4);

        int aval = f.getAvaliacao() != null ? f.getAvaliacao() : 0;
        HBox stars = new HBox(3);
        stars.setAlignment(Pos.CENTER_LEFT);
        for (int i = 0; i < 5; i++) {
            FontIcon s = new FontIcon(Feather.STAR);
            s.setIconSize(13);
            s.getStyleClass().add(i < aval ? Styles.WARNING : Styles.TEXT_MUTED);
            stars.getChildren().add(s);
        }
        Label lblAval = new Label(aval > 0 ? aval + "/5" : "Sem avaliação");
        lblAval.getStyleClass().addAll(Styles.TEXT_MUTED, Styles.SMALL);
        stars.getChildren().add(lblAval);

        VBox headText = new VBox(3, lblNome, stars);
        HBox head = new HBox(14, avatar, headText);
        head.setAlignment(Pos.CENTER_LEFT);

        GridPane grid = new GridPane();
        grid.setHgap(18);
        grid.setVgap(10);
        grid.setPadding(new Insets(12));
        grid.setStyle(
                "-fx-background-color: -color-bg-subtle;"
                        + "-fx-border-color: -color-border-muted;"
                        + "-fx-border-radius: 8;"
                        + "-fx-background-radius: 8;"
        );

        addDetailRow(grid, 0, "NIF", f.getNif());
        addDetailRow(grid, 1, "Email", f.getEmail());
        addDetailRow(grid, 2, "Telefone", f.getTelefone());
        addDetailRow(grid, 3, "Pessoa de Contacto", f.getPessoaContacto());
        addDetailRow(grid, 4, "Cidade", f.getCidade());
        addDetailRow(grid, 5, "Endereço", f.getEndereco());
        addDetailRow(grid, 6, "Termos de Pagamento", f.getTermosPagamento());
        addDetailRow(grid, 7, "Observações", f.getObservacoes());

        VBox content = new VBox(14, head, grid);
        content.setPadding(new Insets(8, 6, 4, 6));
        content.setPrefWidth(480);

        modalService.create()
            .title("Detalhes do Fornecedor")
            .content(content)
            .autoSize()
            .withConfirmButton("Fechar", () -> true)
            .buildAndShow();
    }

    private void addDetailRow(GridPane grid, int row, String label, String value) {
        Label k = new Label(label + ":");
        k.getStyleClass().addAll(Styles.TEXT_MUTED, Styles.SMALL);
        k.setMinWidth(130);
        Label v = new Label(value != null && !value.isBlank() ? value : "-");
        v.setWrapText(true);
        grid.addRow(row, k, v);
    }

    private void exportarCSV() {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Exportar Fornecedores");
        fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV", "*.csv"));
        fileChooser.setInitialFileName("fornecedores_" + java.time.LocalDate.now() + ".csv");

        File file = fileChooser.showSaveDialog(getScene() != null ? getScene().getWindow() : null);
        if (file != null) {
            try (FileWriter writer = new FileWriter(file)) {
                writer.write("Nome;NIF;Email;Telefone;Endereco;Cidade;Pessoa Contacto;Observacoes;Termos;Avaliacao\n");
                for (Fornecedor f : table.getItems()) {
                    writer.write(String.join(";",
                        csvCell(f.getNome()),
                        csvCell(f.getNif()),
                        csvCell(f.getEmail()),
                        csvCell(f.getTelefone()),
                        csvCell(f.getEndereco()),
                        csvCell(f.getCidade()),
                        csvCell(f.getPessoaContacto()),
                        csvCell(f.getObservacoes()),
                        csvCell(f.getTermosPagamento()),
                        String.valueOf(f.getAvaliacao() != null ? f.getAvaliacao() : 0)) + "\n");
                }
                AlertUtils.showInfoAlert("Sucesso", "Exportado com sucesso!");
            } catch (IOException e) {
                AlertUtils.showExceptionAlert("Erro", "Não foi possível exportar.", e);
            }
        }
    }

    private String csvCell(String val) {
        if (val == null) return "";
        String clean = val.replace("\r", " ").replace("\n", " ");
        if (clean.contains(";") || clean.contains("\"")) {
            return "\"" + clean.replace("\"", "\"\"") + "\"";
        }
        return clean;
    }

    private String safeText(String val) {
        return val == null ? "" : val.trim();
    }

    private VBox createFormSectionCard(String title, Feather icon, Node body) {
        FontIcon fi = new FontIcon(icon);
        fi.setIconSize(14);
        fi.getStyleClass().add(Styles.ACCENT);
        Label hdr = new Label(title, fi);
        hdr.setGraphicTextGap(7);
        hdr.setStyle("-fx-font-weight: bold; -fx-font-size: 12.5px;");

        VBox card = new VBox(10, hdr, new Separator(), body);
        card.setPadding(new Insets(14, 16, 14, 16));
        card.setStyle(
                "-fx-background-color: -color-bg-default;"
                        + "-fx-border-color: -color-border-default;"
                        + "-fx-border-width: 1;"
                        + "-fx-border-radius: 8;"
                        + "-fx-background-radius: 8;"
        );
        return card;
    }

    private GridPane createFormGrid() {
        GridPane g = new GridPane();
        g.setHgap(12);
        g.setVgap(10);
        ColumnConstraints c1 = new ColumnConstraints();
        c1.setPercentWidth(50);
        c1.setHgrow(Priority.ALWAYS);
        ColumnConstraints c2 = new ColumnConstraints();
        c2.setPercentWidth(50);
        c2.setHgrow(Priority.ALWAYS);
        g.getColumnConstraints().addAll(c1, c2);
        return g;
    }

    private VBox labeledField(String label, Node field) {
        Label l = new Label(label);
        l.getStyleClass().addAll(Styles.TEXT_MUTED, Styles.SMALL);
        VBox box = new VBox(4, l, field);
        return box;
    }

    private void openForm(Fornecedor fornecedor) {
        TextField txtNome = new TextField(fornecedor != null ? safeText(fornecedor.getNome()) : "");
        txtNome.setPromptText("Ex.: Distribuidora Angola, Lda.");
        TextField txtNif = new TextField(fornecedor != null ? safeText(fornecedor.getNif()) : "");
        txtNif.setPromptText("Ex.: 5412345678");
        TextField txtEmail = new TextField(fornecedor != null ? safeText(fornecedor.getEmail()) : "");
        txtEmail.setPromptText("compras@fornecedor.ao");

        CustomTextField txtTelefone = new CustomTextField();
        txtTelefone.setPromptText("9XX XXX XXX");
        txtTelefone.setText(fornecedor != null ? safeText(fornecedor.getTelefone()) : "");
        txtTelefone.setLeft(IconUtils.icon(Feather.PHONE, IconUtils.SIZE_SMALL));

        TextField txtPessoaContacto = new TextField(fornecedor != null ? safeText(fornecedor.getPessoaContacto()) : "");
        txtPessoaContacto.setPromptText("Nome do contacto comercial");
        TextField txtCidade = new TextField(fornecedor != null ? safeText(fornecedor.getCidade()) : "");
        txtCidade.setPromptText("Ex.: Luanda");
        TextField txtEndereco = new TextField(fornecedor != null ? safeText(fornecedor.getEndereco()) : "");
        txtEndereco.setPromptText("Rua, Bairro, Nº");

        TextField txtTermos = new TextField(fornecedor != null ? safeText(fornecedor.getTermosPagamento()) : "");
        txtTermos.setPromptText("Ex.: Pronto Pagamento, 30 dias");
        Spinner<Integer> spAval = new Spinner<>(1, 5,
                fornecedor != null && fornecedor.getAvaliacao() != null ? fornecedor.getAvaliacao() : 3);
        spAval.setMaxWidth(Double.MAX_VALUE);

        TextArea txtObservacoes = new TextArea(fornecedor != null ? safeText(fornecedor.getObservacoes()) : "");
        txtObservacoes.setPromptText("Notas internas sobre prazos, qualidade, condições especiais...");
        txtObservacoes.setPrefRowCount(2);

        // Secção 1: Identificação
        GridPane gId = createFormGrid();
        gId.add(labeledField("Nome *", txtNome), 0, 0);
        gId.add(labeledField("NIF", txtNif), 1, 0);

        // Secção 2: Contactos & Localização
        GridPane gContact = createFormGrid();
        gContact.add(labeledField("Telefone", txtTelefone), 0, 0);
        gContact.add(labeledField("Email", txtEmail), 1, 0);
        gContact.add(labeledField("Pessoa de Contacto", txtPessoaContacto), 0, 1);
        gContact.add(labeledField("Cidade", txtCidade), 1, 1);
        Node endField = labeledField("Endereço", txtEndereco);
        GridPane.setColumnSpan(endField, 2);
        gContact.add(endField, 0, 2);

        // Secção 3: Comercial & Avaliação
        GridPane gCom = createFormGrid();
        gCom.add(labeledField("Termos de Pagamento", txtTermos), 0, 0);
        gCom.add(labeledField("Avaliação (1 a 5 estrelas)", spAval), 1, 0);
        Node obsField = labeledField("Observações", txtObservacoes);
        GridPane.setColumnSpan(obsField, 2);
        gCom.add(obsField, 0, 1);

        Label hint = new Label("* Campos obrigatórios");
        hint.getStyleClass().addAll(Styles.TEXT_MUTED, Styles.SMALL);

        VBox cards = new VBox(12,
                createFormSectionCard("Identificação", Feather.BRIEFCASE, gId),
                createFormSectionCard("Contactos & Localização", Feather.MAP_PIN, gContact),
                createFormSectionCard("Comercial & Avaliação", Feather.STAR, gCom),
                hint
        );
        cards.setPadding(new Insets(12));

        ScrollPane sp = new ScrollPane(cards);
        sp.setFitToWidth(true);
        sp.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        sp.setStyle("-fx-background-color: transparent; -fx-border-width: 0;");
        sp.setPrefSize(620, 480);

        modalService.create()
            .title(fornecedor == null ? "Novo Fornecedor" : "Editar Fornecedor: " + safeText(fornecedor.getNome()))
            .content(sp)
            .autoSize()
            .withConfirmButton(fornecedor == null ? "Criar Fornecedor" : "Guardar Alterações", () -> {
                String nome = txtNome.getText() == null ? "" : txtNome.getText().trim();
                if (nome.isEmpty()) {
                    AlertUtils.showWarningAlert("Validação", "O nome do fornecedor é obrigatório.");
                    txtNome.requestFocus();
                    return false;
                }
                String nifRaw = txtNif.getText() == null ? "" : txtNif.getText().trim();
                if (!nifRaw.isEmpty()) {
                    String msg = ao.allon.kubata.faturacao.util.AngolaValidationUtils.validateNifMessage(nifRaw);
                    if (msg != null) {
                        AlertUtils.showWarningAlert("Validação", msg);
                        txtNif.requestFocus();
                        return false;
                    }
                }
                try {
                    Fornecedor f = fornecedor != null ? fornecedor : new Fornecedor();
                    f.setNome(nome);
                    f.setNif(ao.allon.kubata.faturacao.util.AngolaValidationUtils.normalizeNif(nifRaw));
                    f.setEmail(safeText(txtEmail.getText()));
                    f.setTelefone(safeText(txtTelefone.getText()));
                    f.setEndereco(safeText(txtEndereco.getText()));
                    f.setCidade(safeText(txtCidade.getText()));
                    f.setPessoaContacto(safeText(txtPessoaContacto.getText()));
                    f.setObservacoes(safeText(txtObservacoes.getText()));
                    f.setTermosPagamento(safeText(txtTermos.getText()));
                    f.setAvaliacao(spAval.getValue());
                    fornecedorService.save(f);
                    refreshData();
                    return true;
                } catch (Exception ex) {
                    AlertUtils.showErrorAlert("Erro", ex.getMessage());
                    return false;
                }
            })
            .withCancelButton("Cancelar")
            .buildAndShow();
    }

    private void deleteFornecedor(Fornecedor fornecedor) {
        Label msg = new Label("Confirma excluir este fornecedor?");
        modalService.create()
            .title("Excluir " + fornecedor.getNome())
            .content(msg)
            .autoSize()
            .withConfirmButton("Excluir", () -> {
                try {
                    fornecedorService.delete(fornecedor.getId());
                    refreshData();
                    return true;
                } catch (Exception ex) {
                    AlertUtils.showErrorAlert("Erro", ex.getMessage());
                    return false;
                }
            })
            .withCancelButton("Cancelar")
            .buildAndShow();
    }
}
