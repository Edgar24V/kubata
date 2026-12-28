package ao.allon.kubata.pdvui.view;

import ao.allon.kubata.faturacao.domain.Caixa;
import ao.allon.kubata.faturacao.domain.Categoria;
import ao.allon.kubata.faturacao.domain.ItemFatura;
import ao.allon.kubata.faturacao.domain.Produto;
import ao.allon.kubata.faturacao.domain.enums.MetodoPagamento;
import ao.allon.kubata.pdvservice.domain.PostoPdv;
import ao.allon.kubata.pdvservice.dto.FecharTurnoCommand;
import ao.allon.kubata.pdvservice.dto.FechoResultado;
import ao.allon.kubata.pdvservice.dto.ParcelaPagamento;
import ao.allon.kubata.pdvservice.dto.PdvVendaResultado;
import ao.allon.kubata.pdvservice.service.PdvTpaService;
import ao.allon.kubata.pdvui.controller.PdvFrenteCaixaController;
import ao.allon.kubata.pdvui.ui.component.PdvCustomTitleBar;
import ao.allon.kubata.pdvui.ui.component.PdvCustomerDisplay;
import ao.allon.kubata.pdvui.ui.component.PdvVirtualKeyboard;
import ao.allon.kubata.pdvui.ui.modal.PdvModalManager;
import ao.allon.kubata.pdvui.ui.util.PdvIconUtils;
import javafx.animation.FadeTransition;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.ListChangeListener;
import javafx.event.Event;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import javafx.util.Duration;
import javafx.util.StringConverter;
import org.kordamp.ikonli.feather.Feather;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/**
 * Frente de loja PDV com o mesmo shell visual do Kubata Administrator:
 * {@link PdvCustomTitleBar}, {@link PdvModalManager} para todos os diálogos
 * e barra de estado inferior.
 */
public class PdvFrenteCaixaView {

    private final PdvFrenteCaixaController controller;
    private final PdvModalManager modalManager;
    private final Stage stage;
    private final Runnable onLogout;
    private final Runnable onClose;

    private PdvCustomTitleBar titleBar;
    private PdvCustomerDisplay customerDisplay;
    private PdvVirtualKeyboard tecladoVirtual;
    private Node tecladoKeyboardNode;
    private ComboBox<PostoPdv> postoCombo;
    private Label operadorLabel;
    private Label caixaStatusLabel;
    private Region caixaDot;
    private TextField pesquisaField;
    private ComboBox<Categoria> categoriaCombo;
    private Label catalogoCountLabel;
    private ListView<Produto> produtoList;
    private final Map<String, Image> imageCache = new HashMap<>();
    private TableView<ItemFatura> carrinhoTable;
    private Label totalLabel;
    private Label subtotalLabel;
    private Label subtotalCaption;
    private Label descontoCaption;
    private Label totalCaption;
    private Label shortcutsLabel;
    private TextField descontoField;
    private TextField quantidadeField;
    private Button receberButton;
    private Button limparCarrinhoButton;
    private TableColumn<ItemFatura, String> descricaoColumn;
    private TableColumn<ItemFatura, String> quantidadeColumn;
    private TableColumn<ItemFatura, String> precoColumn;
    private TableColumn<ItemFatura, String> totalColumn;
    private Label mensagemLabel;
    private Label balancaStatusLabel;
    private Boolean compactLayout;
    private Boolean smallLayout;

    public PdvFrenteCaixaView(PdvFrenteCaixaController controller,
                              PdvModalManager modalManager,
                              Stage stage,
                              Runnable onLogout,
                              Runnable onClose) {
        this.controller = controller;
        this.modalManager = modalManager;
        this.stage = stage;
        this.onLogout = onLogout;
        this.onClose = onClose;
    }

    public Parent createView() {
        BorderPane root = new BorderPane();
        root.getStyleClass().add("pdv-root");

        customerDisplay = new PdvCustomerDisplay(controller, stage);
        tecladoVirtual = new PdvVirtualKeyboard();
        tecladoVirtual.setOnClose(this::toggleTecladoVirtual);

        // Topo: Barra de título personalizada (Admin) + barra de acções de caixa
        VBox topArea = new VBox();
        topArea.getChildren().addAll(createTitleBar(), createActionBar());
        root.setTop(topArea);

        root.setCenter(createCenter());
        root.widthProperty().addListener((o, anterior, largura) ->
                ajustarLayoutResponsivo(root, largura.doubleValue(), root.getHeight()));
        root.heightProperty().addListener((o, anterior, altura) ->
                ajustarLayoutResponsivo(root, root.getWidth(), altura.doubleValue()));

        // Fundo: teclado virtual (opcional, configurável) + barra de estado
        tecladoKeyboardNode = tecladoVirtual.getNode();
        boolean tecladoActivo = controller.isTecladoVirtualHabilitado();
        boolean mostrarTecladoAoFocar = controller.isNumpadShowOnFocus();
        boolean tecladoVisivel = tecladoActivo && !mostrarTecladoAoFocar;
        tecladoKeyboardNode.setVisible(tecladoVisivel);
        tecladoKeyboardNode.setManaged(tecladoVisivel);
        VBox bottomArea = new VBox();
        bottomArea.getChildren().addAll(tecladoKeyboardNode, createStatusBar());
        root.setBottom(bottomArea);
        modalManager.setKeyboardOverlay(tecladoKeyboardNode);

        // O teclado virtual escreve no campo de texto que tiver o foco
        root.sceneProperty().addListener((o, antiga, scene) -> {
            if (scene != null) {
                scene.focusOwnerProperty().addListener((fo, antigo, novo) -> {
                    if (novo instanceof TextInputControl tic) {
                        tecladoVirtual.setTarget(tic);
                        if (mostrarTecladoAoFocar && controller.isTecladoVirtualHabilitado()) {
                            tecladoKeyboardNode.setVisible(true);
                            tecladoKeyboardNode.setManaged(true);
                        }
                    } else if (mostrarTecladoAoFocar) {
                        tecladoKeyboardNode.setVisible(false);
                        tecladoKeyboardNode.setManaged(false);
                    }
                    modalManager.refreshKeyboardOverlay();
                });
            }
        });
        Platform.runLater(() -> {
            customerDisplay.showConfigured();
            if (controller.isOfflineModeEnabled()) {
                modalManager.warning("Modo Offline não suportado",
                        "A preferência de Modo Offline da Faturação está activa, mas este Kubata PDV "
                                + "não tem uma fila local de vendas. As vendas continuam a exigir ligação ao servidor.");
            }
        });

        // Atalhos globais de balcão
        root.setOnKeyPressed(e -> {
            if (e.isControlDown() && (e.getCode() == KeyCode.K || e.getCode() == KeyCode.F)) {
                if (titleBar != null) titleBar.focusSearch();
                e.consume();
            } else if (e.getCode() == KeyCode.F9) receber();
            else if (e.getCode() == KeyCode.F2) focarPesquisa();
            else if (e.getCode() == KeyCode.F4) abrirGaveta();
            else if (e.getCode() == KeyCode.F7) balanca();
            else if (e.getCode() == KeyCode.F8) reimprimir2aVia();
        });
        return root;
    }

    private void ajustarLayoutResponsivo(BorderPane root, double largura, double altura) {
        boolean compacto = largura < 1500 || altura < 640;
        boolean pequeno = largura < 900 || altura < 540;
        boolean compactChanged = compactLayout == null || compactLayout != compacto;
        boolean smallChanged = smallLayout == null || smallLayout != pequeno;
        if (compactChanged) {
            if (compactLayout != null) {
                root.getStyleClass().remove("pdv-compact");
            }
            if (compacto) root.getStyleClass().add("pdv-compact");
            compactLayout = compacto;
        }
        if (smallChanged) {
            if (smallLayout != null) {
                root.getStyleClass().remove("pdv-small");
            }
            if (pequeno) root.getStyleClass().add("pdv-small");
            smallLayout = pequeno;
        }

        if (compactChanged && shortcutsLabel != null) {
            shortcutsLabel.setVisible(!compacto);
            shortcutsLabel.setManaged(!compacto);
        }
        if (smallChanged && operadorLabel != null) {
            operadorLabel.setVisible(!pequeno);
            operadorLabel.setManaged(!pequeno);
        }
        if (compactChanged || smallChanged) {
            if (postoCombo != null) postoCombo.setPrefWidth(pequeno ? 105 : compacto ? 130 : 170);
            if (categoriaCombo != null) categoriaCombo.setPrefWidth(pequeno ? 120 : compacto ? 150 : 190);
            if (mensagemLabel != null) mensagemLabel.setMaxWidth(pequeno ? 120 : compacto ? 180 : 320);
            if (receberButton != null) receberButton.setText(pequeno ? "Receber" : "F9 — Receber Pagamento");
            if (limparCarrinhoButton != null) limparCarrinhoButton.setText(pequeno ? "Limpar" : "Limpar Carrinho");
            if (subtotalCaption != null) subtotalCaption.setText(pequeno ? "Subt.:" : "Subtotal:");
            if (descontoCaption != null) descontoCaption.setText(pequeno ? "Desc. %:" : "Desconto %:");
            if (totalCaption != null) totalCaption.setText(pequeno ? "Total:" : "TOTAL:");
        }
        if ((compactChanged || smallChanged) && descricaoColumn != null) {
            descricaoColumn.setPrefWidth(pequeno ? 135 : compacto ? 190 : 260);
            quantidadeColumn.setPrefWidth(pequeno ? 48 : compacto ? 55 : 65);
            precoColumn.setPrefWidth(pequeno ? 82 : compacto ? 95 : 110);
            totalColumn.setPrefWidth(pequeno ? 82 : compacto ? 95 : 110);
        }
    }

    // ---------- Barra de título estilo Kubata Administrator ----------

    private record ComandoPesquisa(String label, String detalhe, String keywords, Feather icon, Runnable acao) {}

    private List<ComandoPesquisa> comandosDisponiveis() {
        return List.of(
                new ComandoPesquisa("Receber Pagamento", "F9 · Finalizar venda actual", "pagar receber checkout finalizar f9", Feather.CREDIT_CARD, this::receber),
                new ComandoPesquisa("Abrir Caixa", "Iniciar turno com fundo de maneio", "abertura turno fundo maneio iniciar", Feather.UNLOCK, this::abrirCaixa),
                new ComandoPesquisa("Sangria de Caixa", "Retirada de numerário", "sangria retirada cofre saida", Feather.ARROW_UP_RIGHT, () -> movimentoCaixa(true)),
                new ComandoPesquisa("Suprimento / Reforço", "Entrada de trocos em caixa", "suprimento reforco entrada troco", Feather.ARROW_DOWN_LEFT, () -> movimentoCaixa(false)),
                new ComandoPesquisa("Abrir Gaveta", "F4 · Abertura manual auditada", "gaveta abrir manual f4", Feather.ARCHIVE, this::abrirGaveta),
                new ComandoPesquisa("Balança (Granel)", "F7 · Pesagem de artigo a granel", "balanca peso granel pesagem kg f7", Feather.SLIDERS, this::balanca),
                new ComandoPesquisa("Pagamento TPA", "Cobrar no terminal de cartão", "tpa cartao terminal pin pad multicaixa", Feather.CREDIT_CARD, this::cobrarTpaDireto),
                new ComandoPesquisa("Reimpressão (2ª Via)", "F8 · Talão 80mm ou PDF A4", "reimprimir 2a via talao pdf f8", Feather.PRINTER, this::reimprimir2aVia),
                new ComandoPesquisa("Estornar Venda", "Emitir Nota de Crédito (NC)", "estornar devolucao nota credito anular", Feather.ROTATE_CCW, this::estornar),
                new ComandoPesquisa("Diagnóstico POS", "Verificar prontidão do terminal", "diagnostico prontidao configuracao verificar", Feather.CHECK_SQUARE, () -> mostrarDiagnostico(true)),
                new ComandoPesquisa("Fechar Turno", "Contagem cega e Mapa Z", "fechar turno cego mapa z encerrar", Feather.LOCK, this::fecharTurno),
                new ComandoPesquisa("Limpar Carrinho", "Remover todos os itens", "limpar carrinho esvaziar", Feather.TRASH_2, this::limparCarrinho),
                new ComandoPesquisa("Informações da Sessão", "Operador, posto e estado do caixa", "sessao operador perfil info", Feather.USER, this::showSessionInfo)
        );
    }

    // ---------- Barra de acções de caixa (substitui o antigo Ribbon) ----------

    private Node createActionBar() {
        ToolBar bar = new ToolBar();
        bar.getStyleClass().add("pdv-action-bar");
        bar.setPrefHeight(44);

        balancaStatusLabel = new Label("Balança: —");
        balancaStatusLabel.getStyleClass().add("text-muted");

        bar.getItems().addAll(
                actionButton("Abertura", "Abrir caixa / iniciar turno com fundo de maneio", Feather.UNLOCK, this::abrirCaixa),
                actionButton("Sangria", "Retirada de numerário do caixa", Feather.ARROW_UP_RIGHT, () -> movimentoCaixa(true)),
                actionButton("Suprimento", "Entrada de trocos / reforço de caixa", Feather.ARROW_DOWN_LEFT, () -> movimentoCaixa(false)),
                actionButton("Abrir Gaveta", "Abertura manual auditada (F4)", Feather.ARCHIVE, this::abrirGaveta),
                new Separator(Orientation.VERTICAL),
                actionButton("Balança", "Pesagem de artigo a granel (F7)", Feather.SLIDERS, this::balanca),
                actionButton("Capturar Peso", "Aplicar a leitura da balança série ao artigo a granel", Feather.ARROW_DOWN, this::capturarPesoBalanca),
                balancaStatusLabel,
                actionButton("2ª Via", "Reimpressão de talão / PDF (F8)", Feather.PRINTER, this::reimprimir2aVia),
                actionButton("Estornar", "Emitir Nota de Crédito (devolução)", Feather.ROTATE_CCW, this::estornar),
                new Separator(Orientation.VERTICAL),
                actionButton("Ecrã Cliente", "Abrir/fechar o ecrã voltado ao cliente", Feather.MONITOR, this::toggleEcraCliente),
                actionButton("Teclado", "Mostrar/ocultar o teclado virtual on-screen", Feather.TYPE, this::toggleTecladoVirtual),
                actionButton("Diagnóstico", "Verificar prontidão do POS", Feather.CHECK_SQUARE, () -> mostrarDiagnostico(true)),
                actionButton("Fechar Turno", "Contagem cega e Mapa Z", Feather.LOCK, this::fecharTurno)
        );
        return bar;
    }

    private void toggleEcraCliente() {
        if (customerDisplay == null) return;
        if (!controller.isCustomerDisplayEnabled()) {
            modalManager.info("Ecrã do cliente desactivado",
                    "Active o visor do cliente na configuração do Kubata Faturação para o poder abrir.");
            return;
        }
        customerDisplay.toggle();
        mensagem(customerDisplay.isShowing()
                ? "Ecrã do cliente aberto."
                : "Ecrã do cliente fechado.");
    }

    /** Mostra/oculta o teclado virtual em tempo de execução (para além da configuração de sistema). */
    private void toggleTecladoVirtual() {
        if (tecladoKeyboardNode == null) return;
        if (!controller.isTecladoVirtualHabilitado()) {
            tecladoKeyboardNode.setVisible(false);
            tecladoKeyboardNode.setManaged(false);
            modalManager.refreshKeyboardOverlay();
            mensagem("O teclado virtual está desactivado nas configurações.");
            return;
        }
        boolean visivel = !tecladoKeyboardNode.isVisible();
        if (visivel) {
            tecladoKeyboardNode.setOpacity(0);
            tecladoKeyboardNode.setVisible(true);
            tecladoKeyboardNode.setManaged(true);
            FadeTransition ft = new FadeTransition(Duration.millis(160), tecladoKeyboardNode);
            ft.setFromValue(0);
            ft.setToValue(1);
            ft.play();
        } else {
            FadeTransition ft = new FadeTransition(Duration.millis(120), tecladoKeyboardNode);
            ft.setFromValue(1);
            ft.setToValue(0);
            ft.setOnFinished(e -> {
                tecladoKeyboardNode.setVisible(false);
                tecladoKeyboardNode.setManaged(false);
                tecladoKeyboardNode.setOpacity(1);
            });
            ft.play();
        }
        modalManager.refreshKeyboardOverlay();
        mensagem(visivel ? "Teclado virtual activado." : "Teclado virtual ocultado.");
        if (visivel && pesquisaField != null) {
            tecladoVirtual.setTarget(pesquisaField);
        }
    }

    private Button actionButton(String text, String tooltip, Feather icon, Runnable action) {
        Button b = new Button(text, PdvIconUtils.icon(icon, 14, "#217346"));
        b.getStyleClass().add("button-outlined");
        b.setMinWidth(Region.USE_PREF_SIZE);
        b.setTooltip(new Tooltip(tooltip));
        b.setOnAction(e -> action.run());
        b.setFocusTraversable(false);
        return b;
    }

    private Node createTitleBar() {
        titleBar = new PdvCustomTitleBar(stage, "Kubata PDV");
        titleBar.setSearchPrompt("Pesquisar artigos, código de barras ou comandos... (Ctrl+K)");
        titleBar.setOnSearchTextChanged(this::atualizarPesquisaGlobal);
        titleBar.setOnSearch(this::executarPesquisaGlobal);
        titleBar.setOnUserInfo(this::showSessionInfo);
        titleBar.setOnLogout(() -> modalManager.showConfirm(
                "Encerrar sessão",
                "Pretende encerrar a sessão actual e regressar ao ecrã de autenticação?",
                () -> {
                    if (customerDisplay != null) customerDisplay.dispose();
                    onLogout.run();
                }
        ));
        titleBar.setOnWindowClose(() -> modalManager.showConfirm(
                "Fechar Kubata PDV",
                "Pretende sair da frente de loja?",
                () -> {
                    if (customerDisplay != null) customerDisplay.dispose();
                    onClose.run();
                }
        ));
        return titleBar;
    }

    private void atualizarPesquisaGlobal(String raw) {
        String q = PdvFrenteCaixaController.normalizeSearch(raw);
        controller.filtrarProdutos(raw);
        if (q.isEmpty()) {
            titleBar.hideSearchResults();
            return;
        }

        List<MenuItem> items = new ArrayList<>();

        // 1. Artigos ordenados por relevância
        List<Produto> encontrados = controller.pesquisarProdutos(raw, 6);
        if (!encontrados.isEmpty()) {
            MenuItem headerArt = new MenuItem("ARTIGOS (" + encontrados.size() + ")");
            headerArt.setDisable(true);
            items.add(headerArt);

            for (Produto p : encontrados) {
                String stock = p.isServico() ? "Serviço" : "Stock: " + p.getStock();
                String code = p.getCodigoBarra() != null && !p.getCodigoBarra().isBlank()
                        ? p.getCodigoBarra() + " · "
                        : (p.getCodigo() != null && !p.getCodigo().isBlank() ? p.getCodigo() + " · " : "");
                MenuItem mi = new MenuItem(
                        p.getNome() + "  —  " + fmt(p.getPrecoUnitario()) + " Kz  (" + code + stock + ")",
                        PdvIconUtils.icon(Feather.PACKAGE, 13, "#217346"));
                mi.setOnAction(e -> {
                    adicionarAoCarrinho(p);
                    mensagem("Adicionado: " + p.getNome());
                    titleBar.clearSearch();
                    if (pesquisaField != null) pesquisaField.requestFocus();
                });
                items.add(mi);
            }
        }

        // 2. Comandos PDV
        List<ComandoPesquisa> cmds = comandosDisponiveis().stream()
                .filter(c -> PdvFrenteCaixaController.normalizeSearch(c.label()).contains(q)
                        || PdvFrenteCaixaController.normalizeSearch(c.detalhe()).contains(q)
                        || PdvFrenteCaixaController.normalizeSearch(c.keywords()).contains(q))
                .limit(6)
                .toList();

        if (!cmds.isEmpty()) {
            if (!items.isEmpty()) {
                items.add(new SeparatorMenuItem());
            }
            MenuItem headerCmd = new MenuItem("COMANDOS (" + cmds.size() + ")");
            headerCmd.setDisable(true);
            items.add(headerCmd);

            for (ComandoPesquisa cmd : cmds) {
                MenuItem mi = new MenuItem(
                        cmd.label() + "  ·  " + cmd.detalhe(),
                        PdvIconUtils.icon(cmd.icon(), 13, "#57606a"));
                mi.setOnAction(e -> {
                    titleBar.clearSearch();
                    cmd.acao().run();
                });
                items.add(mi);
            }
        }

        if (items.isEmpty()) {
            MenuItem empty = new MenuItem("Nenhum artigo ou comando encontrado para \"" + raw.trim() + "\"");
            empty.setDisable(true);
            items.add(empty);
        }

        titleBar.showSearchResults(items);
    }

    private void executarPesquisaGlobal(String query) {
        if (query == null || query.isBlank()) return;
        String q = PdvFrenteCaixaController.normalizeSearch(query);

        // 0. Etiqueta de balança (EAN-13 de medida variável) → adiciona com o peso embutido
        var etiqueta = controller.resolverEtiquetaBalanca(query);
        if (etiqueta != null) {
            adicionarPesadoAoCarrinho(etiqueta.produto(), etiqueta.quantidade());
            mensagem("Adicionado (balança): " + etiqueta.produto().getNome()
                    + " — " + fmtPeso(etiqueta.quantidade()) + " kg");
            titleBar.clearSearch();
            return;
        }

        // 1. Código de barras ou código interno exacto → adiciona directamente ao carrinho
        Produto exacto = controller.procurarPorCodigoOuBarra(query);
        if (exacto != null) {
            adicionarAoCarrinho(exacto);
            mensagem("Adicionado: " + exacto.getNome());
            titleBar.clearSearch();
            return;
        }

        // 2. Melhor artigo encontrado
        List<Produto> arts = controller.pesquisarProdutos(query, 1);
        if (!arts.isEmpty()) {
            Produto p = arts.get(0);
            adicionarAoCarrinho(p);
            mensagem("Adicionado: " + p.getNome());
            titleBar.clearSearch();
            return;
        }

        // 3. Comando correspondente
        Optional<ComandoPesquisa> cmd = comandosDisponiveis().stream()
                .filter(c -> PdvFrenteCaixaController.normalizeSearch(c.label()).contains(q)
                        || PdvFrenteCaixaController.normalizeSearch(c.keywords()).contains(q))
                .findFirst();
        if (cmd.isPresent()) {
            titleBar.clearSearch();
            cmd.get().acao().run();
            return;
        }

        mensagem("Nenhum resultado encontrado para \"" + query + "\".");
    }

    private void focarPesquisa() {
        if (pesquisaField != null) {
            pesquisaField.requestFocus();
            pesquisaField.selectAll();
        }
    }

    private void limparCarrinho() {
        controller.limparCarrinho();
        if (descontoField != null) descontoField.setText("0");
        mensagem("Carrinho limpo.");
        focarPesquisa();
    }

    /**
     * Adiciona um artigo ao carrinho e sincroniza a tabela. É necessário o refresh
     * explícito porque o incremento de quantidade de um item já existente altera o
     * modelo sem add/remove, pelo que o {@code ListChangeListener} não é notificado
     * e o contador/linha da tabela permaneceriam desactualizados.
     */
    private void adicionarAoCarrinho(Produto p) {
        if (p == null) return;
        controller.adicionarProduto(p);
        sincronizarCarrinho();
    }

    /** Idem para artigos pesáveis (balança), com a quantidade em kg indicada. */
    private void adicionarPesadoAoCarrinho(Produto p, BigDecimal kg) {
        if (p == null) return;
        controller.adicionarProdutoPorPeso(p, kg);
        sincronizarCarrinho();
    }

    /** Força a actualização visual do carrinho (linhas), do catálogo (contadores) e dos totais. */
    private void sincronizarCarrinho() {
        if (carrinhoTable != null) carrinhoTable.refresh();
        if (produtoList != null) produtoList.refresh();
        atualizarTotais();
    }

    /**
     * Aplica ao artigo seleccionado a quantidade inteira indicada no campo «Definir»,
     * validando o valor (inteiro positivo) e recalculando subtotal e total.
     */
    private void aplicarQuantidadeDefinida() {
        ItemFatura sel = carrinhoTable.getSelectionModel().getSelectedItem();
        if (sel == null) {
            mensagem("Selecione um artigo do carrinho para definir a quantidade.");
            return;
        }
        Integer qtd = PdvFrenteCaixaController.parseQuantidade(quantidadeField.getText());
        if (qtd == null) {
            mensagem("Quantidade inválida — introduza um número inteiro positivo (ex.: 5).");
            quantidadeField.requestFocus();
            quantidadeField.selectAll();
            return;
        }
        controller.definirQuantidade(sel, qtd);
        carrinhoTable.refresh();
        atualizarTotais();
        mensagem("Quantidade definida: " + qtd + " × " + sel.getDescricao());
    }

    // ---------- Área central ----------

    private Node createCenter() {
        SplitPane split = new SplitPane();
        split.setOrientation(Orientation.HORIZONTAL);
        split.setDividerPositions(0.42);

        // Esquerda: pesquisa + catálogo (card estilo Admin)
        VBox esquerda = new VBox(10);
        esquerda.getStyleClass().add("card-container");
        esquerda.setPadding(new Insets(12));
        VBox.setMargin(esquerda, new Insets(10));

        // Cabeçalho do catálogo: título + contador
        Label catTitle = new Label("Catálogo de Artigos");
        catTitle.getStyleClass().add("label-title");
        catalogoCountLabel = new Label();
        catalogoCountLabel.getStyleClass().add("text-muted");
        catalogoCountLabel.textProperty().bind(
                Bindings.size(controller.getProdutosOrdenados()).asString("%d artigo(s)"));
        Region catSpacer = new Region();
        HBox.setHgrow(catSpacer, Priority.ALWAYS);
        HBox catHeader = new HBox(8, catTitle, catSpacer, catalogoCountLabel);
        catHeader.setAlignment(Pos.CENTER_LEFT);

        pesquisaField = new TextField();
        pesquisaField.getStyleClass().add("modern-text-field");
        pesquisaField.setPromptText("Código de barras, código ou nome (F2 / Enter)...");
        pesquisaField.textProperty().addListener((o, a, b) -> controller.filtrarProdutos(b));
        // Enter adiciona o artigo pesquisado. Ligado por acção (e não por KeyPressed)
        // para que funcione tanto no teclado físico como no teclado virtual on-screen,
        // que emite um ActionEvent ao premir Enter.
        pesquisaField.setOnAction(e -> adicionarPorPesquisa());
        pesquisaField.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.DOWN && !produtoList.getItems().isEmpty()) {
                produtoList.requestFocus();
                produtoList.getSelectionModel().selectFirst();
                e.consume();
            } else if (e.getCode() == KeyCode.ESCAPE) {
                pesquisaField.clear();
                e.consume();
            }
        });

        Button clearCatalogBtn = new Button("", PdvIconUtils.icon(Feather.X, 12));
        clearCatalogBtn.getStyleClass().add("button-outlined");
        clearCatalogBtn.setTooltip(new Tooltip("Limpar filtro (Esc)"));
        clearCatalogBtn.setOnAction(e -> {
            pesquisaField.clear();
            pesquisaField.requestFocus();
        });
        clearCatalogBtn.setVisible(false);
        clearCatalogBtn.setManaged(false);
        pesquisaField.textProperty().addListener((o, a, b) -> {
            boolean hasText = b != null && !b.isEmpty();
            clearCatalogBtn.setVisible(hasText);
            clearCatalogBtn.setManaged(hasText);
        });
        HBox.setHgrow(pesquisaField, Priority.ALWAYS);

        // Filtro por categoria + botão para limpar
        categoriaCombo = new ComboBox<>();
        categoriaCombo.getStyleClass().add("pdv-categoria-filter");
        categoriaCombo.setPromptText("Todas as categorias");
        categoriaCombo.setPrefWidth(190);
        categoriaCombo.setConverter(new StringConverter<>() {
            @Override public String toString(Categoria c) { return c == null ? "Todas as categorias" : c.getNome(); }
            @Override public Categoria fromString(String s) { return null; }
        });
        categoriaCombo.getSelectionModel().selectedItemProperty()
                .addListener((o, a, b) -> controller.setCategoriaFiltro(b));

        Button clearCategoriaBtn = new Button("", PdvIconUtils.icon(Feather.X, 12));
        clearCategoriaBtn.getStyleClass().add("button-outlined");
        clearCategoriaBtn.setTooltip(new Tooltip("Mostrar todas as categorias"));
        clearCategoriaBtn.setOnAction(e -> categoriaCombo.getSelectionModel().clearSelection());
        clearCategoriaBtn.visibleProperty().bind(categoriaCombo.getSelectionModel().selectedItemProperty().isNotNull());
        clearCategoriaBtn.managedProperty().bind(clearCategoriaBtn.visibleProperty());

        HBox pesquisaBox = new HBox(6, pesquisaField, clearCatalogBtn, categoriaCombo, clearCategoriaBtn);
        pesquisaBox.setAlignment(Pos.CENTER_LEFT);

        produtoList = new ListView<>(controller.getProdutosOrdenados());
        produtoList.getStyleClass().add("pdv-catalogo");
        produtoList.setCellFactory(lv -> new ProdutoCardCell());
        produtoList.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER && produtoList.getSelectionModel().getSelectedItem() != null) {
                adicionarAoCarrinho(produtoList.getSelectionModel().getSelectedItem());
            }
        });
        VBox.setVgrow(produtoList, Priority.ALWAYS);
        esquerda.getChildren().addAll(catHeader, pesquisaBox, produtoList);

        // Direita: carrinho + totais + acções (card estilo Admin)
        VBox direita = new VBox(10);
        direita.getStyleClass().add("card-container");
        direita.setPadding(new Insets(12));

        Label cartTitle = new Label("Carrinho de Venda");
        cartTitle.getStyleClass().add("label-title");

        carrinhoTable = new TableView<>(controller.getCarrinho());
        carrinhoTable.getSelectionModel().setSelectionMode(SelectionMode.SINGLE);
        descricaoColumn = new TableColumn<>("Descrição");
        descricaoColumn.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getDescricao() != null ? d.getValue().getDescricao() : ""));
        descricaoColumn.setPrefWidth(260);
        quantidadeColumn = new TableColumn<>("Qtd");
        quantidadeColumn.setCellValueFactory(d -> {
            ItemFatura it = d.getValue();
            if (it.getQuantidadeDecimal() != null) {
                return new SimpleStringProperty(fmtPeso(it.getQuantidadeDecimal()) + " kg");
            }
            return new SimpleStringProperty(String.valueOf(it.getQuantidade()));
        });
        quantidadeColumn.setPrefWidth(65);
        precoColumn = new TableColumn<>("Preço Unit.");
        precoColumn.setCellValueFactory(d -> new SimpleStringProperty(fmt(d.getValue().getPrecoUnitario())));
        precoColumn.setPrefWidth(110);
        totalColumn = new TableColumn<>("Total");
        totalColumn.setCellValueFactory(d -> new SimpleStringProperty(fmt(d.getValue().getTotal())));
        totalColumn.setPrefWidth(110);
        carrinhoTable.getColumns().addAll(descricaoColumn, quantidadeColumn, precoColumn, totalColumn);
        carrinhoTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        carrinhoTable.setPlaceholder(new Label("Carrinho vazio — pesquise ou clique num artigo do catálogo"));
        VBox.setVgrow(carrinhoTable, Priority.ALWAYS);

        HBox qtyBar = new HBox(8);
        qtyBar.setAlignment(Pos.CENTER_LEFT);
        Button menos = new Button("", PdvIconUtils.icon(Feather.MINUS, 13));
        menos.getStyleClass().add("button-outlined");
        Button mais = new Button("", PdvIconUtils.icon(Feather.PLUS, 13));
        mais.getStyleClass().add("button-outlined");
        Button remover = new Button("Remover", PdvIconUtils.icon(Feather.TRASH_2, 13));
        remover.getStyleClass().add("button-outlined");
        menos.setOnAction(e -> {
            ItemFatura sel = carrinhoTable.getSelectionModel().getSelectedItem();
            if (sel != null) { controller.alterarQuantidade(sel, -1); carrinhoTable.refresh(); atualizarTotais(); }
        });
        mais.setOnAction(e -> {
            ItemFatura sel = carrinhoTable.getSelectionModel().getSelectedItem();
            if (sel != null) { controller.alterarQuantidade(sel, +1); carrinhoTable.refresh(); atualizarTotais(); }
        });
        remover.setOnAction(e -> {
            ItemFatura sel = carrinhoTable.getSelectionModel().getSelectedItem();
            if (sel != null) controller.removerItem(sel);
        });
        carrinhoTable.setOnKeyPressed(e -> {
            if (atalhoCorrespondente(e.getCode(), controller.getShortcutRemove())) {
                remover.fire();
                e.consume();
            } else if (atalhoCorrespondente(e.getCode(), controller.getShortcutQuantity())) {
                if (!quantidadeField.isDisabled()) {
                    quantidadeField.requestFocus();
                    quantidadeField.selectAll();
                }
                e.consume();
            } else if (atalhoCorrespondente(e.getCode(), controller.getShortcutDiscount())) {
                descontoField.requestFocus();
                descontoField.selectAll();
                e.consume();
            }
        });

        // Definir a quantidade de uma só vez no artigo seleccionado (sem somar de 1 em 1).
        quantidadeField = new TextField();
        quantidadeField.getStyleClass().addAll("modern-text-field", PdvVirtualKeyboard.NUMERIC_FIELD_STYLE_CLASS);
        quantidadeField.setPromptText("Qtd");
        quantidadeField.setPrefWidth(64);
        quantidadeField.setAlignment(Pos.CENTER_RIGHT);
        quantidadeField.setDisable(true);
        quantidadeField.setOnAction(e -> aplicarQuantidadeDefinida());
        Button aplicar = new Button("Aplicar", PdvIconUtils.icon(Feather.CHECK, 13));
        aplicar.getStyleClass().add("button-outlined");
        aplicar.setDisable(true);
        aplicar.setOnAction(e -> aplicarQuantidadeDefinida());

        // Só faz sentido definir a quantidade inteira em artigos contáveis; os artigos
        // pesáveis (granel) são tratados pela Balança com quantidade decimal (kg).
        carrinhoTable.getSelectionModel().selectedItemProperty().addListener((o, antigo, sel) -> {
            boolean editavel = sel != null && sel.getQuantidadeDecimal() == null;
            quantidadeField.setDisable(!editavel);
            aplicar.setDisable(!editavel);
            if (editavel && sel.getQuantidade() != null) {
                quantidadeField.setText(String.valueOf(sel.getQuantidade()));
            } else {
                quantidadeField.clear();
            }
        });

        qtyBar.getChildren().addAll(new Label("Quantidade:"), menos, mais, remover,
                new Separator(Orientation.VERTICAL),
                new Label("Definir:"), quantidadeField, aplicar);

        subtotalLabel = new Label("0,00");
        subtotalLabel.getStyleClass().add("pdv-subtotal");
        descontoField = new TextField("0");
        descontoField.getStyleClass().addAll("modern-text-field", PdvVirtualKeyboard.NUMERIC_FIELD_STYLE_CLASS);
        descontoField.setPrefWidth(72);

        totalLabel = new Label("0,00");
        totalLabel.getStyleClass().add("pdv-total");

        HBox totais = new HBox(14);
        totais.setAlignment(Pos.CENTER_RIGHT);
        subtotalCaption = new Label("Subtotal:");
        descontoCaption = new Label("Desconto %:");
        totalCaption = new Label("TOTAL:");
        totais.getChildren().addAll(
                subtotalCaption, subtotalLabel,
                descontoCaption, descontoField,
                totalCaption, totalLabel);

        receberButton = new Button("F9 — Receber Pagamento", PdvIconUtils.icon(Feather.CHECK_CIRCLE, 16, "#FFFFFF"));
        receberButton.getStyleClass().add("button-primary");
        receberButton.setTooltip(new Tooltip("Finalizar venda e receber pagamento (F9)"));
        receberButton.setMaxWidth(Double.MAX_VALUE);
        receberButton.setPrefHeight(40);
        receberButton.setDisable(true);
        receberButton.setOnAction(e -> receber());
        HBox.setHgrow(receberButton, Priority.ALWAYS);

        Button limpar = new Button("Limpar Carrinho", PdvIconUtils.icon(Feather.X, 14));
        limparCarrinhoButton = limpar;
        limpar.getStyleClass().add("button-outlined");
        limpar.setPrefHeight(36);
        limpar.setOnAction(e -> { controller.limparCarrinho(); descontoField.setText("0"); });

        HBox botoes = new HBox(10, receberButton, limpar);
        direita.getChildren().addAll(cartTitle, carrinhoTable, qtyBar, new Separator(), totais, botoes);

        split.getItems().addAll(esquerda, direita);
        BorderPane.setMargin(split, new Insets(10));
        return split;
    }

    // ---------- Barra de estado inferior (mesmo estilo do Administrator) ----------

    private Node createStatusBar() {
        HBox bar = new HBox(12);
        bar.setPadding(new Insets(5, 14, 5, 14));
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.getStyleClass().add("pdv-statusbar");

        // Estado do caixa (ponto colorido + texto), no mesmo espírito do status bar do Admin
        caixaDot = new Region();
        caixaDot.getStyleClass().addAll("pdv-status-dot", "pdv-status-dot-fechado");
        caixaStatusLabel = new Label("Caixa FECHADO");
        caixaStatusLabel.getStyleClass().addAll("pdv-caixa-status", "pdv-caixa-fechado");
        HBox caixaBox = new HBox(6, caixaDot, caixaStatusLabel);
        caixaBox.setAlignment(Pos.CENTER_LEFT);

        // Selector de posto PDV
        Label postoCaption = new Label("Posto:");
        postoCombo = new ComboBox<>();
        postoCombo.getStyleClass().add("pdv-status-field");
        postoCombo.setItems(controller.getPostos());
        postoCombo.setConverter(new StringConverter<>() {
            @Override public String toString(PostoPdv p) { return p == null ? "" : p.getNome(); }
            @Override public PostoPdv fromString(String s) { return null; }
        });
        postoCombo.setPromptText("Posto PDV");
        postoCombo.setPrefWidth(170);
        postoCombo.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> {
            controller.setPostoSelecionado(b);
            atualizarEstadoBalanca();
        });

        operadorLabel = new Label("Operador: —");
        mensagemLabel = new Label("Pronto.");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Label shortcuts = new Label("Ctrl+K Pesquisa · F2 Catálogo · F4 Gaveta · F7 Balança · F8 2ª Via · F9 Receber"
                + " · " + controller.getShortcutRemove() + " Remover"
                + " · " + controller.getShortcutQuantity() + " Quantidade"
                + " · " + controller.getShortcutDiscount() + " Desconto");
        shortcuts.getStyleClass().add("text-muted");

        bar.getChildren().addAll(caixaBox, new Separator(Orientation.VERTICAL),
                postoCaption, postoCombo, operadorLabel, new Separator(Orientation.VERTICAL),
                mensagemLabel, spacer, shortcuts);
        shortcutsLabel = shortcuts;
        return bar;
    }

    // ---------- Acções com PdvModalManager ----------

    private void adicionarPorPesquisa() {
        String texto = pesquisaField.getText();
        if (texto == null || texto.isBlank()) return;
        // Etiqueta de balança (EAN-13 de medida variável): adiciona já com o peso embutido
        var etiqueta = controller.resolverEtiquetaBalanca(texto);
        if (etiqueta != null) {
            adicionarPesadoAoCarrinho(etiqueta.produto(), etiqueta.quantidade());
            mensagem("Adicionado (balança): " + etiqueta.produto().getNome()
                    + " — " + fmtPeso(etiqueta.quantidade()) + " kg");
            pesquisaField.clear();
            pesquisaField.requestFocus();
            return;
        }
        Produto porCodigo = controller.procurarPorCodigoOuBarra(texto);
        if (porCodigo != null) {
            adicionarAoCarrinho(porCodigo);
            mensagem("Adicionado: " + porCodigo.getNome());
        } else {
            Produto sel = produtoList.getSelectionModel().getSelectedItem();
            if (sel == null && !produtoList.getItems().isEmpty()) {
                sel = produtoList.getItems().get(0);
            }
            if (sel != null) {
                adicionarAoCarrinho(sel);
                mensagem("Adicionado: " + sel.getNome());
            } else {
                mensagem("Nenhum artigo encontrado para \"" + texto.trim() + "\".");
            }
        }
        pesquisaField.clear();
        pesquisaField.requestFocus();
    }

    private BigDecimal totalLiquidoAtual() {
        return controller.getTotalLiquido();
    }

    private boolean exigirCaixaAberto(String operacao) {
        if (controller.getCaixaAberto().isPresent()) {
            return true;
        }
        Label msg = new Label(
                "Não existe um turno de caixa aberto para o operador " + controller.getOperador() + ".\n"
                        + "Para " + operacao + ", é obrigatório abrir o caixa primeiro (com o fundo de maneio inicial)."
        );
        msg.setWrapText(true);
        msg.getStyleClass().add("kubata-modal-message");
        modalManager.showModal(new VBox(10, msg), new PdvModalManager.ModalConfig()
                .title("Caixa Fechado")
                .subtitle("Abertura de turno obrigatória antes de operar")
                .icon(Feather.LOCK)
                .tone(PdvModalManager.ModalTone.WARNING)
                .size(460, 230)
                .withConfirmButtons("Abrir Caixa Agora", "Cancelar")
                .onConfirm(this::abrirCaixa));
        return false;
    }

    private void receber() {
        if (!exigirCaixaAberto("receber pagamentos e finalizar vendas")) {
            return;
        }
        if (controller.getCarrinho().isEmpty()) {
            modalManager.warning("Carrinho vazio", "Adicione pelo menos um artigo antes de receber o pagamento.");
            return;
        }
        BigDecimal total = totalLiquidoAtual();
        ao.allon.kubata.faturacao.pdv.view.PaymentDialog payment =
                new ao.allon.kubata.faturacao.pdv.view.PaymentDialog(total,
                        (amount, onStatus) -> cobrarTpa(amount, null, tx ->
                                onStatus.accept("TPA aprovado" + (tx.autorizacao() != null
                                        ? " · Autorização " + tx.autorizacao() + " · NSU " + tx.nsu() : ""))));
        int modalWidth = Math.min(820, Math.max(580, (int) stage.getWidth() - 48));
        int modalHeight = Math.min(520, Math.max(380, (int) stage.getHeight() - 48));
        modalManager.showModal(payment, new PdvModalManager.ModalConfig()
                .title("Pagamento")
                .subtitle("Escolha o método, confirme o valor e finalize a venda")
                .icon(Feather.CREDIT_CARD)
                .tone(PdvModalManager.ModalTone.SUCCESS)
                .size(modalWidth, modalHeight)
                .withConfirmButtons("Confirmar Pagamento", "Cancelar")
                .beforeConfirm(() -> {
                    String validationMessage = payment.validationMessage();
                    if (validationMessage != null) {
                        modalManager.warning("Pagamento inválido", validationMessage);
                        return false;
                    }
                    return true;
                })
                .onConfirm(() -> {
                    List<ParcelaPagamento> parcelas = new java.util.ArrayList<>();
                    payment.getPaymentsMap().forEach((m, v) -> parcelas.add(new ParcelaPagamento(m, v)));
                    executarVenda(parcelas);
                }));
    }

    private void executarVenda(List<ParcelaPagamento> parcelas) {
        receberButton.setDisable(true);
        mensagem("A processar venda…");
        var task = controller.finalizarVenda(parcelas);
        modalManager.showLoadingModal("A finalizar venda", "A emitir documento fiscal, abater stock e registar tesouraria...", task);
        task.setOnSucceeded(e -> {
            modalManager.hideModal();
            // O controller repõe o desconto a zero ao limpar o carrinho; manter o campo coerente.
            if (descontoField != null) descontoField.setText("0");
            PdvVendaResultado r = task.getValue();
            String numero = r.getFatura() != null ? r.getFatura().getNumero() : "?";
            String troco = r.getTroco() != null && r.getTroco().signum() > 0
                    ? "\nTroco: " + fmt(r.getTroco()) + " Kz" : "";
            mensagem("Venda " + numero + " concluída.");

            if (customerDisplay != null) {
                customerDisplay.mostrarVendaConcluida(numero,
                        r.getFatura() != null ? r.getFatura().getTotal() : null,
                        r.getTroco());
            }
            // Sempre pergunta se pretende imprimir a fatura após finalizar a venda
            Label pergunta = new Label("A venda foi gravada com sucesso. Pretende imprimir agora"
                    + (controller.isPrintCustomerCopyEnabled()
                    ? " o talão e a cópia do cliente (DUPLICADO)?" : " o talão?"));
            pergunta.setWrapText(true);
            modalManager.showModal(pergunta, new PdvModalManager.ModalConfig()
                    .title("Imprimir fatura?")
                    .subtitle("Fatura-Recibo: " + numero + troco)
                    .icon(Feather.PRINTER)
                    .tone(PdvModalManager.ModalTone.INFO)
                    .size(460, 220)
                    .windowControls(false)
                    .closeOnOverlayClick(false)
                    .closeOnEscape(false)
                    .withConfirmButtons("Imprimir", "Não imprimir")
                    .onConfirm(() -> imprimirVenda(r, numero, troco))
                    .onCancel(() -> vendaSemImpressao(numero, troco)));
        });
        task.setOnFailed(e -> {
            modalManager.hideModal();
            receberButton.setDisable(false);
            erro(task.getException());
        });
        new Thread(task).start();
    }

    private void abrirCaixa() {
        TextField valor = new TextField("0,00");
        valor.getStyleClass().add("modern-text-field");
        VBox content = new VBox(8, new Label("Saldo inicial em numerário (Kz):"), valor);
        modalManager.showModal(content, new PdvModalManager.ModalConfig()
                .title("Abertura de Caixa")
                .icon(Feather.UNLOCK)
                .size(380, 220)
                .withConfirmButtons("Abrir Caixa", "Cancelar")
                .onConfirm(() -> {
                    BigDecimal saldo = PdvDialogs.parse(valor.getText());
                    var task = controller.abrirCaixa(saldo);
                    task.setOnSucceeded(e -> {
                        mensagem("Caixa aberto com " + fmt(saldo) + " Kz.");
                        refreshCaixaStatus();
                        modalManager.success("Caixa aberto", "Turno iniciado com fundo de maneio de " + fmt(saldo) + " Kz.");
                    });
                    task.setOnFailed(e -> erro(task.getException()));
                    new Thread(task).start();
                }));
    }

    private void movimentoCaixa(boolean sangria) {
        if (!exigirCaixaAberto(sangria ? "registar uma sangria" : "registar um suprimento")) {
            return;
        }
        String titulo = sangria ? "Sangria de Caixa" : "Suprimento / Reforço";
        TextField valor = new TextField();
        valor.getStyleClass().add("modern-text-field");
        valor.setPromptText("0,00");
        TextField motivo = new TextField();
        motivo.getStyleClass().add("modern-text-field");
        motivo.setPromptText("Motivo");
        VBox content = new VBox(8, new Label("Valor (Kz):"), valor, new Label("Motivo:"), motivo);
        modalManager.showModal(content, new PdvModalManager.ModalConfig()
                .title(titulo)
                .icon(sangria ? Feather.ARROW_UP_RIGHT : Feather.ARROW_DOWN_LEFT)
                .size(400, 270)
                .withConfirmButtons("Registar", "Cancelar")
                .beforeConfirm(() -> {
                    if (PdvDialogs.parse(valor.getText()).signum() <= 0 || motivo.getText().isBlank()) {
                        modalManager.warning("Dados inválidos", "Informe um valor positivo e o motivo.");
                        return false;
                    }
                    return true;
                })
                .onConfirm(() -> {
                    var task = controller.registrarMovimentoCaixa(
                            MetodoPagamento.DINHEIRO, PdvDialogs.parse(valor.getText()), motivo.getText().trim(), sangria);
                    task.setOnSucceeded(e -> {
                        mensagem(titulo + " registado.");
                        modalManager.success(titulo, "Movimento registado no turno activo.");
                    });
                    task.setOnFailed(e -> erro(task.getException()));
                    new Thread(task).start();
                }));
    }

    private void fecharTurno() {
        if (!exigirCaixaAberto("fechar o turno")) {
            return;
        }
        TextField dinheiro = campo("Numerário contado (Kz)");
        TextField tpa = campo("TPA contado (Kz)");
        TextField trf = campo("Transferência contada (Kz)");
        TextField tol = campo("Tolerância (Kz)");
        tol.setText("0,00");
        TextField just = campo("Justificativa (se exceder tolerância)");

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);
        grid.add(new Label("Numerário:"), 0, 0); grid.add(dinheiro, 1, 0);
        grid.add(new Label("TPA / Cartão:"), 0, 1); grid.add(tpa, 1, 1);
        grid.add(new Label("Transferência:"), 0, 2); grid.add(trf, 1, 2);
        grid.add(new Label("Tolerância:"), 0, 3); grid.add(tol, 1, 3);
        grid.add(new Label("Justificativa:"), 0, 4); grid.add(just, 1, 4);

        modalManager.showModal(grid, new PdvModalManager.ModalConfig()
                .title("Fecho de Turno (Contagem Cega)")
                .subtitle("Introduza os valores físicos contados sem consultar o saldo esperado.")
                .icon(Feather.LOCK)
                .tone(PdvModalManager.ModalTone.WARNING)
                .size(460, 360)
                .withConfirmButtons("Fechar Turno", "Cancelar")
                .onConfirm(() -> {
                    FecharTurnoCommand cmd = new FecharTurnoCommand();
                    cmd.setCaixaId(controller.getCaixaAberto().map(Caixa::getId).orElse(null));
                    cmd.setSaldoContadoDinheiro(PdvDialogs.parse(dinheiro.getText()));
                    cmd.setSaldoContadoTpa(PdvDialogs.parse(tpa.getText()));
                    cmd.setSaldoContadoTransferencia(PdvDialogs.parse(trf.getText()));
                    cmd.setTolerancia(PdvDialogs.parse(tol.getText()));
                    cmd.setJustificativa(just.getText().isBlank() ? null : just.getText().trim());
                    var task = controller.fecharTurnoCego(cmd);
                    task.setOnSucceeded(e -> {
                        FechoResultado r = task.getValue();
                        StringBuilder sb = new StringBuilder("Mapa de Conferência (Z):\n\n");
                        r.getDiferenca().forEach((m, d) -> sb.append(m)
                                .append(" — Contado: ").append(fmt(r.getContado().get(m)))
                                .append(" | Diferença: ").append(fmt(d)).append("\n"));
                        modalManager.info("Turno fechado", sb.toString());
                        mensagem("Turno fechado.");
                        refreshCaixaStatus();
                    });
                    task.setOnFailed(e -> erro(task.getException()));
                    new Thread(task).start();
                }));
    }

    private void estornar() {
        if (!controller.temPermissao("FATURACAO", "Anular")) {
            modalManager.warning("Sem permissão", "Não tem permissão para anular/estornar documentos (FAT_ANULAR).");
            return;
        }
        TextField numero = campo("Ex.: FR 2026/1");
        TextField motivo = campo("Motivo da devolução/estorno");
        VBox content = new VBox(8, new Label("Número da Fatura-Recibo:"), numero, new Label("Motivo:"), motivo);
        modalManager.showModal(content, new PdvModalManager.ModalConfig()
                .title("Estornar Venda (Nota de Crédito)")
                .subtitle("Emite Nota de Crédito e repõe o stock. Nunca apaga o documento original.")
                .icon(Feather.ROTATE_CCW)
                .tone(PdvModalManager.ModalTone.DANGER)
                .size(430, 290)
                .withConfirmButtons("Emitir Nota de Crédito", "Cancelar")
                .confirmStyle("button-danger")
                .beforeConfirm(() -> {
                    if (numero.getText().isBlank() || motivo.getText().isBlank()) {
                        modalManager.warning("Dados obrigatórios", "Informe o número do documento e o motivo.");
                        return false;
                    }
                    return true;
                })
                .onConfirm(() -> {
                    var task = controller.estornarPorNumero(numero.getText().trim(), motivo.getText().trim());
                    task.setOnSucceeded(e -> {
                        mensagem("Estorno concluído — NC " + task.getValue().getNumero());
                        modalManager.success("Estorno concluído", "Nota de Crédito emitida: " + task.getValue().getNumero());
                    });
                    task.setOnFailed(e -> erro(task.getException()));
                    new Thread(task).start();
                }));
    }

    private void reimprimir2aVia() {
        TextField numero = campo("Ex.: FR 2026/1");
        if (controller.getUltimoNumeroEmitido() != null) {
            numero.setText(controller.getUltimoNumeroEmitido());
        }
        CheckBox a4 = new CheckBox("Gerar PDF A4 em vez de talão térmico 80mm");
        VBox content = new VBox(10, new Label("Número do documento:"), numero, a4);
        if (!controller.isReprintConfirmEnabled() && controller.getUltimoNumeroEmitido() != null) {
            executarReimpressao(numero.getText().trim(), a4.isSelected());
            return;
        }
        modalManager.showModal(content, new PdvModalManager.ModalConfig()
                .title("Reimpressão (2ª Via)")
                .icon(Feather.PRINTER)
                .size(420, 250)
                .withConfirmButtons("Reimprimir", "Cancelar")
                .onConfirm(() -> executarReimpressao(numero.getText().trim(), a4.isSelected())));
    }

    private void executarReimpressao(String numero, boolean formatoA4) {
        var task = controller.reimprimir2aVia(numero, formatoA4);
        task.setOnSucceeded(e -> {
            mensagem(task.getValue());
            modalManager.success("Reimpressão", task.getValue());
        });
        task.setOnFailed(e -> erro(task.getException()));
        new Thread(task).start();
    }

    private void imprimirVenda(PdvVendaResultado resultado, String numero, String troco) {
        Thread printThread = new Thread(() -> {
            String aviso = controller.imprimirPosCommit(resultado);
            Platform.runLater(() -> {
                if (aviso != null) {
                    modalManager.warning("Venda registada com aviso de impressão",
                            "Fatura-Recibo: " + numero + troco + "\n\n" + aviso);
                } else if (controller.isUseReportViewerEnabled()) {
                    mensagem("Relatório aberto no visualizador: " + numero);
                } else {
                    String copia = controller.isPrintCustomerCopyEnabled()
                            ? "\nFoi enviado também o exemplar identificado como CÓPIA DO CLIENTE." : "";
                    modalManager.success("Venda concluída",
                            "Fatura-Recibo: " + numero + troco + "\nTalão enviado para impressão." + copia);
                }
                pesquisaField.requestFocus();
            });
        }, "kubata-pdv-print");
        printThread.setDaemon(true);
        printThread.start();
    }

    private boolean atalhoCorrespondente(KeyCode codigo, String atalho) {
        return codigo != null && atalho != null && codigo.getName().equalsIgnoreCase(atalho.trim());
    }

    private void vendaSemImpressao(String numero, String troco) {
        modalManager.success("Venda concluída",
                "Fatura-Recibo: " + numero + troco + "\nA venda foi gravada sem impressão.");
        pesquisaField.requestFocus();
    }

    private void abrirGaveta() {
        TextField motivo = campo("Ex.: Conferência de caixa");
        motivo.setText("Conferência de caixa");
        VBox content = new VBox(8, new Label("Motivo da abertura manual (registado em audit_logs):"), motivo);
        modalManager.showModal(content, new PdvModalManager.ModalConfig()
                .title("Abrir Gaveta")
                .icon(Feather.ARCHIVE)
                .size(400, 220)
                .withConfirmButtons("Abrir", "Cancelar")
                .onConfirm(() -> {
                    var task = controller.abrirGavetaManual(motivo.getText());
                    task.setOnSucceeded(e -> mensagem(Boolean.TRUE.equals(task.getValue())
                            ? "Comando de gaveta enviado e registado em auditoria."
                            : "Abertura registada em auditoria (impressora não detetada)."));
                    task.setOnFailed(e -> erro(task.getException()));
                    new Thread(task).start();
                }));
    }

    // ---------- Periféricos: balança e TPA ----------

    /** Actualiza o indicador de estado da balança série na barra de acções. */
    private void atualizarEstadoBalanca() {
        if (balancaStatusLabel == null) return;
        balancaStatusLabel.setText(controller.balancaSerialLigada()
                ? "Balança: ligada" : "Balança: —");
    }

    /**
     * Aplica a leitura actual da balança série: se houver uma linha pesável
     * seleccionada no carrinho, define-lhe o peso; caso contrário, resolve o
     * artigo a granel pelo código/PLU (campo de pesquisa ou catálogo).
     */
    private void capturarPesoBalanca() {
        if (!controller.balancaSerialLigada()) {
            mensagem("Balança série não está ligada neste posto.");
            return;
        }
        Optional<BigDecimal> leitura = controller.lerPesoBalanca();
        if (leitura.isEmpty() || leitura.get().signum() <= 0) {
            mensagem("Sem leitura de peso válida da balança.");
            return;
        }
        BigDecimal peso = leitura.get();
        ItemFatura sel = carrinhoTable.getSelectionModel().getSelectedItem();
        if (sel != null && sel.getQuantidadeDecimal() != null) {
            controller.definirPeso(sel, peso);
            carrinhoTable.refresh();
            atualizarTotais();
            mensagem("Peso aplicado a " + sel.getDescricao() + ": " + fmtPeso(peso) + " kg");
            return;
        }
        Produto p = controller.procurarPorCodigoOuBarra(pesquisaField != null ? pesquisaField.getText() : null);
        if (p == null) {
            p = produtoList.getSelectionModel().getSelectedItem();
        }
        if (p == null) {
            mensagem("Seleccione um artigo a granel (carrinho ou catálogo) e volte a capturar o peso.");
            return;
        }
        adicionarPesadoAoCarrinho(p, peso);
        mensagem("Adicionado (balança): " + p.getNome() + " — " + fmtPeso(peso) + " kg");
        if (pesquisaField != null) pesquisaField.clear();
    }

    private void balanca() {
        TextField codigo = campo("Código / PLU do artigo a granel");
        if (pesquisaField != null && !pesquisaField.getText().isBlank()) {
            codigo.setText(pesquisaField.getText().trim());
        }
        TextField peso = campo("Peso líquido em kg — ex.: 1,250");
        Label hint = new Label("Venda por peso: o total é calculado pelo preço/kg do artigo.");
        hint.getStyleClass().add("text-muted");
        hint.setWrapText(true);
        VBox content = new VBox(8,
                new Label("Código / PLU do artigo:"), codigo,
                new Label("Peso líquido (kg):"), peso,
                hint);
        modalManager.showModal(content, new PdvModalManager.ModalConfig()
                .title("Balança — Artigo a Granel")
                .subtitle("Pesagem manual (kg)")
                .icon(Feather.SLIDERS)
                .size(440, 310)
                .withConfirmButtons("Adicionar ao Carrinho", "Cancelar")
                .beforeConfirm(() -> {
                    if (controller.procurarPorCodigoOuBarra(codigo.getText()) == null) {
                        modalManager.warning("Artigo não encontrado",
                                "Nenhum artigo corresponde a \"" + codigo.getText().trim() + "\".");
                        return false;
                    }
                    if (PdvDialogs.parse(peso.getText()).signum() <= 0) {
                        modalManager.warning("Peso inválido", "Informe um peso superior a zero (kg).");
                        return false;
                    }
                    return true;
                })
                .onConfirm(() -> {
                    Produto p = controller.procurarPorCodigoOuBarra(codigo.getText());
                    BigDecimal kg = PdvDialogs.parse(peso.getText());
                    adicionarPesadoAoCarrinho(p, kg);
                    mensagem("Adicionado: " + p.getNome() + " — " + fmtPeso(kg) + " kg");
                    if (pesquisaField != null) { pesquisaField.clear(); pesquisaField.requestFocus(); }
                }));
    }

    private void cobrarTpaDireto() {
        TextField valor = campo("Valor a cobrar (Kz)");
        TextField bandeira = campo("Bandeira (ex.: MULTICAIXA)");
        Label modo = new Label(controller.tpaModoSimulado()
                ? "Modo: SIMULADO (sem hardware ligado) — o pagamento é aprovado localmente e auditado."
                : "Modo: TERMINAL EXTERNO — introduza a referência impressa no talão do TPA.");
        modo.getStyleClass().add("text-muted");
        modo.setWrapText(true);
        VBox content = new VBox(8,
                new Label("Valor a cobrar:"), valor,
                new Label("Bandeira / operador:"), bandeira,
                modo);
        modalManager.showModal(content, new PdvModalManager.ModalConfig()
                .title("Pagamento TPA")
                .subtitle("Terminal de cartão / PIN pad")
                .icon(Feather.CREDIT_CARD)
                .size(440, 300)
                .withConfirmButtons("Cobrar", "Cancelar")
                .beforeConfirm(() -> {
                    if (PdvDialogs.parse(valor.getText()).signum() <= 0) {
                        modalManager.warning("Valor inválido", "Informe o valor a cobrar no terminal.");
                        return false;
                    }
                    return true;
                })
                .onConfirm(() -> cobrarTpa(PdvDialogs.parse(valor.getText()), bandeira.getText(),
                        t -> modalManager.success("TPA — " + t.bandeira(),
                                t.mensagem() + (t.autorizacao() != null
                                        ? "\nAutorização: " + t.autorizacao() + "\nNSU: " + t.nsu()
                                        : "")))));
    }

    private void cobrarTpa(BigDecimal valor, String bandeira,
                           java.util.function.Consumer<PdvTpaService.Transacao> onResultado) {
        var task = controller.solicitarPagamentoTpa(valor, bandeira);
        task.setOnSucceeded(e -> onResultado.accept(task.getValue()));
        task.setOnFailed(e -> erro(task.getException()));
        new Thread(task).start();
    }

    private static String fmtPeso(BigDecimal v) {
        return String.format(Locale.forLanguageTag("pt-AO"), "%.3f", v != null ? v : BigDecimal.ZERO);
    }

    private void showSessionInfo() {
        String posto = controller.getPostoSelecionado() != null
                ? controller.getPostoSelecionado().getNome() + " (" + controller.getPostoSelecionado().getCodigo() + ")"
                : "Não seleccionado";
        String caixa = controller.getCaixaAberto().isPresent() ? "ABERTO" : "FECHADO";
        modalManager.info("Informações da sessão",
                "Operador: " + controller.getOperador()
                        + "\nPosto activo: " + posto
                        + "\nEstado do caixa: " + caixa);
    }

    // ---------- Estado e bindings ----------

    public void inicializar() {
        controller.carregarPostos();
        controller.carregarCatalogo();
        categoriaCombo.getItems().setAll(controller.getCategorias());
        String op = controller.getOperador();
        operadorLabel.setText("Operador: " + op);
        if (titleBar != null) titleBar.setUserName(op);
        if (!controller.getPostos().isEmpty()) {
            postoCombo.getSelectionModel().select(0);
        }
        refreshCaixaStatus();
        atualizarEstadoBalanca();

        controller.onPesoBalanca(peso -> Platform.runLater(() ->
                balancaStatusLabel.setText("Balança: " + fmtPeso(peso) + " kg")));

        controller.getCarrinho().addListener((ListChangeListener<ItemFatura>) c -> sincronizarCarrinho());
        controller.versaoCarrinhoProperty().addListener((o, a, b) -> sincronizarCarrinho());
        descontoField.textProperty().addListener((o, a, b) -> {
            controller.setDescontoPercentual(PdvDialogs.parse(b));
            atualizarTotais();
        });
        atualizarTotais();
        pesquisaField.requestFocus();
        // Validação de prontidão estilo Primavera V10 ao abrir o terminal
        mostrarDiagnostico(false);
    }

    private void mostrarDiagnostico(boolean sempreMostrar) {
        Thread worker = new Thread(() -> {
            try {
                var report = controller.verificarProntidao();
                if (!sempreMostrar && report.prontoParaVender()) {
                    return;
                }
                Platform.runLater(() -> {
                    VBox content = new VBox(8);
                    for (var item : report.items()) {
                        HBox row = new HBox(10);
                        row.setAlignment(Pos.CENTER_LEFT);
                        row.setPadding(new Insets(8, 10, 8, 10));
                        row.getStyleClass().add("card-container");

                        Feather ico = item.ok()
                                ? Feather.CHECK_CIRCLE
                                : (item.obrigatorio() ? Feather.X_CIRCLE : Feather.ALERT_TRIANGLE);
                        Label title = new Label("[" + item.area() + "] " + item.titulo());
                        title.setStyle("-fx-font-weight: bold;");
                        Label det = new Label(item.detalhe());
                        det.getStyleClass().add("text-muted");
                        det.setWrapText(true);
                        VBox texts = new VBox(2, title, det);
                        HBox.setHgrow(texts, Priority.ALWAYS);
                        row.getChildren().addAll(new Label("", PdvIconUtils.icon(ico, 15)), texts);
                        content.getChildren().add(row);
                    }
                    modalManager.showModal(content, new PdvModalManager.ModalConfig()
                            .title(report.prontoParaVender()
                                    ? "Diagnóstico POS — Terminal Pronto"
                                    : "Configuração Pendente do POS")
                            .subtitle(report.prontoParaVender()
                                    ? "Todos os pré-requisitos obrigatórios estão configurados."
                                    : "Tal como no Primavera V10, conclua os cadastros no Kubata Administrator → Gestão → Postos PDV.")
                            .icon(report.prontoParaVender() ? Feather.CHECK_CIRCLE : Feather.ALERT_TRIANGLE)
                            .tone(report.prontoParaVender()
                                    ? PdvModalManager.ModalTone.SUCCESS
                                    : PdvModalManager.ModalTone.WARNING)
                            .size(560, 440)
                            .scrollable(true)
                            .singleButton("Entendido"));
                });
            } catch (Exception ignored) {
                // Não impedir abertura da UI caso o diagnóstico falhe
            }
        }, "kubata-pdv-readiness");
        worker.setDaemon(true);
        worker.start();
    }

    private void atualizarTotais() {
        BigDecimal bruto = controller.getTotalCarrinho();
        BigDecimal liquido = totalLiquidoAtual();
        subtotalLabel.setText(fmt(bruto));
        totalLabel.setText(fmt(liquido));
        receberButton.setDisable(controller.getCarrinho().isEmpty());
    }

    private void refreshCaixaStatus() {
        Optional<Caixa> caixa = controller.getCaixaAberto();
        Platform.runLater(() -> {
            if (caixa.isPresent()) {
                caixaStatusLabel.setText("Caixa ABERTO");
                caixaStatusLabel.getStyleClass().setAll("pdv-caixa-status", "pdv-caixa-aberto");
                if (caixaDot != null) caixaDot.getStyleClass().setAll("pdv-status-dot", "pdv-status-dot-aberto");
            } else {
                caixaStatusLabel.setText("Caixa FECHADO");
                caixaStatusLabel.getStyleClass().setAll("pdv-caixa-status", "pdv-caixa-fechado");
                if (caixaDot != null) caixaDot.getStyleClass().setAll("pdv-status-dot", "pdv-status-dot-fechado");
            }
        });
    }

    private TextField campo(String prompt) {
        TextField tf = new TextField();
        tf.getStyleClass().add("modern-text-field");
        tf.setPromptText(prompt);
        tf.setPrefWidth(230);
        return tf;
    }

    private void mensagem(String msg) { mensagemLabel.setText(msg); }

    private void erro(Throwable t) {
        Throwable c = t;
        while (c != null && c.getCause() != null && c.getCause() != c) c = c.getCause();
        String msg = c != null && c.getMessage() != null ? c.getMessage() : String.valueOf(t);
        mensagem("Erro: " + msg);
        modalManager.showErrorModal("Erro", msg, t);
    }

    private static String fmt(BigDecimal v) { return PdvDialogs.fmt(v); }

    private static boolean notBlank(String s) { return s != null && !s.isBlank(); }

    // ---------- Cartão de artigo do catálogo (ListView) ----------

    /**
     * Célula em formato de cartão para o catálogo: miniatura (imagemUrl com fallback),
     * nome, marca/categoria/código, preço e disponibilidade de stock, com botão de
     * adição rápida ao carrinho.
     */
    private final class ProdutoCardCell extends ListCell<Produto> {

        private final ImageView thumb = new ImageView();
        private final Label thumbPlaceholder;
        private final StackPane thumbBox;
        private final Label nomeLabel = new Label();
        private final Label metaLabel = new Label();
        private final Label precoLabel = new Label();
        private final Label stockLabel = new Label();
        private final Label qtdBadge = new Label();
        private final Button addBtn;
        private final HBox card;

        ProdutoCardCell() {
            thumb.setFitWidth(56);
            thumb.setFitHeight(56);
            thumb.setPreserveRatio(true);
            thumb.setSmooth(true);

            thumbPlaceholder = new Label("", PdvIconUtils.icon(Feather.IMAGE, 22, "#afb8c1"));
            thumbBox = new StackPane(thumbPlaceholder, thumb);
            thumbBox.getStyleClass().add("pdv-catalogo-thumb");
            thumbBox.setMinSize(60, 60);
            thumbBox.setPrefSize(60, 60);
            thumbBox.setMaxSize(60, 60);

            // Contador de quantidade no carrinho, sobreposto ao canto da miniatura.
            qtdBadge.getStyleClass().add("pdv-catalogo-qtd");
            qtdBadge.setMouseTransparent(true);
            qtdBadge.setVisible(false);
            qtdBadge.setManaged(false);
            StackPane thumbWrapper = new StackPane(thumbBox, qtdBadge);
            thumbWrapper.setMinSize(60, 60);
            thumbWrapper.setPrefSize(60, 60);
            thumbWrapper.setMaxSize(60, 60);
            StackPane.setAlignment(qtdBadge, Pos.TOP_RIGHT);
            StackPane.setMargin(qtdBadge, new Insets(-6, -6, 0, 0));

            nomeLabel.getStyleClass().add("pdv-catalogo-nome");
            nomeLabel.setWrapText(true);
            metaLabel.getStyleClass().add("pdv-catalogo-meta");
            precoLabel.getStyleClass().add("pdv-catalogo-preco");
            stockLabel.getStyleClass().add("pdv-catalogo-stock");

            HBox precoRow = new HBox(10, precoLabel, stockLabel);
            precoRow.setAlignment(Pos.CENTER_LEFT);

            VBox info = new VBox(3, nomeLabel, metaLabel, precoRow);
            info.setAlignment(Pos.CENTER_LEFT);
            HBox.setHgrow(info, Priority.ALWAYS);

            addBtn = new Button("", PdvIconUtils.icon(Feather.PLUS, 14, "#FFFFFF"));
            addBtn.getStyleClass().add("pdv-catalogo-add");
            addBtn.setTooltip(new Tooltip("Adicionar ao carrinho"));
            addBtn.setFocusTraversable(false);
            addBtn.setOnAction(e -> adicionarArtigo());
            // Consumir o clique para não disparar também o clique do cartão (evita adicionar a dobrar).
            addBtn.addEventHandler(MouseEvent.MOUSE_CLICKED, Event::consume);

            card = new HBox(12, thumbWrapper, info, addBtn);
            card.getStyleClass().add("pdv-catalogo-card");
            card.setAlignment(Pos.CENTER_LEFT);
            card.setCursor(javafx.scene.Cursor.HAND);
            // Clique único em qualquer ponto do cartão adiciona o artigo (incrementa o contador).
            card.setOnMouseClicked(e -> {
                if (e.getClickCount() == 1) {
                    adicionarArtigo();
                }
            });
        }

        private void adicionarArtigo() {
            Produto p = getItem();
            if (p == null || isEmpty()) return;
            adicionarAoCarrinho(p);
            mensagem("Adicionado: " + p.getNome());
        }

        @Override
        protected void updateItem(Produto item, boolean empty) {
            super.updateItem(item, empty);
            if (empty || item == null) {
                setGraphic(null);
                setText(null);
                return;
            }

            nomeLabel.setText(item.getNome());

            List<String> meta = new ArrayList<>();
            if (notBlank(item.getMarca())) meta.add(item.getMarca());
            if (item.getCategoria() != null && notBlank(item.getCategoria().getNome())) {
                meta.add(item.getCategoria().getNome());
            }
            if (notBlank(item.getCodigoBarra())) meta.add("Cód. " + item.getCodigoBarra());
            metaLabel.setText(String.join("  ·  ", meta));
            metaLabel.setVisible(!meta.isEmpty());
            metaLabel.setManaged(!meta.isEmpty());

            precoLabel.setText(fmt(item.getPrecoUnitario()) + " Kz");

            if (item.isServico()) {
                stockLabel.setText("Serviço");
                stockLabel.getStyleClass().setAll("pdv-catalogo-stock", "pdv-catalogo-stock-ok");
            } else {
                int stock = item.getStock() != null ? item.getStock() : 0;
                int min = item.getStockMinimo() != null ? item.getStockMinimo() : 0;
                if (stock <= 0) {
                    stockLabel.setText("Sem stock");
                    stockLabel.getStyleClass().setAll("pdv-catalogo-stock", "pdv-catalogo-stock-zero");
                } else if (stock <= min) {
                    stockLabel.setText(stock + " un. (baixo)");
                    stockLabel.getStyleClass().setAll("pdv-catalogo-stock", "pdv-catalogo-stock-low");
                } else {
                    stockLabel.setText(stock + " un.");
                    stockLabel.getStyleClass().setAll("pdv-catalogo-stock", "pdv-catalogo-stock-ok");
                }
            }

            addBtn.setDisable(!item.isServico() && (item.getStock() == null || item.getStock() <= 0));

            // Contador de quantidade no carrinho (actualizado a cada clique)
            int noCarrinho = controller.quantidadeNoCarrinho(item);
            qtdBadge.setText(String.valueOf(noCarrinho));
            boolean mostrarContador = noCarrinho > 0;
            qtdBadge.setVisible(mostrarContador);
            qtdBadge.setManaged(mostrarContador);

            aplicarImagem(item.getImagemUrl());

            setGraphic(card);
            setText(null);
        }

        private void aplicarImagem(String url) {
            if (url == null || url.isBlank()) {
                thumb.setImage(null);
                return;
            }
            Image img = imageCache.get(url);
            if (img == null) {
                try {
                    // Carregamento em background (não bloqueia a UI); o placeholder
                    // permanece visível por baixo enquanto a imagem não estiver pronta.
                    img = new Image(url, 124, 124, true, true, true);
                } catch (Exception ex) {
                    img = null;
                }
                imageCache.put(url, img);
            }
            thumb.setImage(img != null && !img.isError() ? img : null);
        }
    }
}
