package ao.allon.kubata.pdvui.ui.component;

import ao.allon.kubata.faturacao.domain.ItemFatura;
import ao.allon.kubata.pdvui.controller.PdvFrenteCaixaController;
import ao.allon.kubata.pdvui.ui.util.PdvThemeManager;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.geometry.Rectangle2D;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.Separator;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Screen;
import javafx.stage.Window;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * Ecrã voltado ao cliente (display secundário do PDV).
 *
 * <p>Apresenta, em tempo real, os artigos da venda em curso e o total a pagar,
 * permitindo que o consumidor acompanhe a operação. Pode ser arrastado para um
 * segundo monitor virado para o cliente.</p>
 */
public class PdvCustomerDisplay {

    private static final DecimalFormat FMT =
            new DecimalFormat("#,##0.00", new DecimalFormatSymbols(Locale.forLanguageTag("pt-AO")));

    private static final DecimalFormat FMT_PESO =
            new DecimalFormat("#,##0.000", new DecimalFormatSymbols(Locale.forLanguageTag("pt-AO")));

    private final PdvFrenteCaixaController controller;
    private final Window owner;

    private Stage stage;
    private ListView<ItemFatura> itemsView;
    private Label messageLabel;
    private Label countLabel;
    private Label subtotalLabel;
    private Label descontoLabel;
    private Label totalLabel;

    private ListChangeListener<ItemFatura> cartListener;
    private int ultimoTamanho = 0;

    public PdvCustomerDisplay(PdvFrenteCaixaController controller, Window owner) {
        this.controller = controller;
        this.owner = owner;
    }

    public boolean isShowing() {
        return stage != null && stage.isShowing();
    }

    public void toggle() {
        if (isShowing()) {
            hide();
        } else {
            show();
        }
    }

    public void show() {
        if (stage == null) {
            build();
        }
        positionOnConfiguredScreen();
        stage.show();
        stage.toFront();
        refresh();
    }

    public void showConfigured() {
        if (controller.isCustomerDisplayEnabled()) {
            show();
        }
    }

    public void hide() {
        if (stage != null) {
            stage.hide();
        }
    }

    public void dispose() {
        if (cartListener != null) {
            controller.getCarrinho().removeListener(cartListener);
            cartListener = null;
        }
        if (stage != null) {
            stage.close();
            stage = null;
        }
    }

    /** Atualiza a mensagem destacada apresentada ao cliente. */
    public void setMessage(String msg) {
        if (messageLabel == null || msg == null) return;
        Platform.runLater(() -> messageLabel.setText(msg));
    }

    /** Mensagem de agradecimento apresentada após a conclusão de uma venda. */
    public void mostrarVendaConcluida(String numero, BigDecimal total, BigDecimal troco) {
        StringBuilder sb = new StringBuilder("Venda concluída — ").append(numero != null ? numero : "");
        if (total != null) {
            sb.append("  ·  Total: ").append(FMT.format(total)).append(" Kz");
        }
        if (troco != null && troco.signum() > 0) {
            sb.append("  ·  Troco: ").append(FMT.format(troco)).append(" Kz");
        }
        sb.append("  ·  Obrigado pela preferência!");
        setMessage(sb.toString());
    }

    private void build() {
        // Cabeçalho verde Kubata
        Label marca = new Label("KUBATA");
        marca.getStyleClass().add("pdv-cliente-marca");
        Label sub = new Label("Ecrã do Cliente");
        sub.getStyleClass().add("pdv-cliente-sub");
        VBox header = new VBox(2, marca, sub);
        header.getStyleClass().add("pdv-cliente-header");
        header.setPadding(new Insets(16, 24, 16, 24));

        // Mensagem + lista de artigos
        messageLabel = new Label("Bem-vindo!");
        messageLabel.getStyleClass().add("pdv-cliente-mensagem");
        messageLabel.setWrapText(true);
        messageLabel.setPadding(new Insets(14, 24, 6, 24));

        itemsView = new ListView<>(controller.getCarrinho());
        itemsView.getStyleClass().add("pdv-cliente-lista");
        itemsView.setCellFactory(lv -> new ItemCell());
        itemsView.setFocusTraversable(false);
        Label placeholder = new Label("Sem artigos na venda");
        placeholder.getStyleClass().add("pdv-cliente-placeholder");
        itemsView.setPlaceholder(placeholder);
        VBox.setVgrow(itemsView, Priority.ALWAYS);

        VBox center = new VBox(messageLabel, itemsView);
        VBox.setVgrow(itemsView, Priority.ALWAYS);

        // Totais
        countLabel = new Label("0 artigos");
        countLabel.getStyleClass().add("pdv-cliente-count");
        subtotalLabel = valorLabel("pdv-cliente-valor");
        descontoLabel = valorLabel("pdv-cliente-valor");
        totalLabel = valorLabel("pdv-cliente-total");

        HBox linhaSub = linha("Subtotal", subtotalLabel);
        HBox linhaDesc = linha("Desconto", descontoLabel);
        HBox linhaTotal = linha("TOTAL A PAGAR", totalLabel);
        linhaTotal.getStyleClass().add("pdv-cliente-linha-total");

        VBox totais = new VBox(6, countLabel, new Separator(),
                linhaSub, linhaDesc, new Separator(), linhaTotal);
        totais.getStyleClass().add("pdv-cliente-totais");
        totais.setPadding(new Insets(14, 24, 18, 24));

        BorderPane root = new BorderPane();
        root.getStyleClass().addAll("pdv-root", "pdv-cliente");
        root.setTop(header);
        root.setCenter(center);
        root.setBottom(totais);

        Scene scene = new Scene(root, 540, 660);
        PdvThemeManager.applyTheme(scene);

        stage = new Stage();
        if (owner != null) stage.initOwner(owner);
        stage.setTitle("Kubata PDV — Ecrã do Cliente");
        stage.setScene(scene);
        stage.setMinWidth(420);
        stage.setMinHeight(520);

        cartListener = c -> {
            int atual = controller.getCarrinho().size();
            if (atual > 0 && ultimoTamanho == 0) {
                setMessage("Bem-vindo!");
            }
            ultimoTamanho = atual;
            refresh();
        };
        controller.getCarrinho().addListener(cartListener);
        // Alterações em linha (incremento de quantidade de um item já existente) não
        // disparam eventos na lista; a revisão do carrinho cobre esse caso.
        controller.versaoCarrinhoProperty().addListener((o, a, b) -> refresh());
        ultimoTamanho = controller.getCarrinho().size();

        refresh();
    }

    private void positionOnConfiguredScreen() {
        var screens = Screen.getScreens();
        if (screens.size() > 1) {
            int index = controller.getCustomerDisplayMonitorIndex();
            if (index < 0 || index >= screens.size()) {
                index = 1;
            }
            Rectangle2D bounds = screens.get(index).getVisualBounds();
            stage.setX(bounds.getMinX());
            stage.setY(bounds.getMinY());
            stage.setWidth(bounds.getWidth());
            stage.setHeight(bounds.getHeight());
            stage.setFullScreen(true);
            return;
        }

        Rectangle2D bounds = Screen.getPrimary().getVisualBounds();
        double width = Math.min(800, bounds.getWidth());
        double height = Math.min(480, bounds.getHeight());
        stage.setFullScreen(false);
        stage.setWidth(width);
        stage.setHeight(height);
        stage.setX(bounds.getMaxX() - width - 16);
        stage.setY(bounds.getMaxY() - height - 16);
    }

    private Label valorLabel(String styleClass) {
        Label l = new Label("0,00 Kz");
        l.getStyleClass().add(styleClass);
        return l;
    }

    private HBox linha(String titulo, Label valor) {
        Label t = new Label(titulo);
        t.getStyleClass().add("pdv-cliente-rotulo");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        HBox h = new HBox(8, t, sp, valor);
        h.setAlignment(Pos.CENTER_LEFT);
        return h;
    }

    public void refresh() {
        if (stage == null) return;
        Platform.runLater(() -> {
            BigDecimal bruto = controller.getTotalCarrinho();
            BigDecimal liquido = controller.getTotalLiquido();
            BigDecimal desconto = bruto.subtract(liquido);
            subtotalLabel.setText(FMT.format(bruto) + " Kz");
            descontoLabel.setText((desconto.signum() > 0 ? "-" : "") + FMT.format(desconto) + " Kz");
            totalLabel.setText(FMT.format(liquido) + " Kz");
            int n = controller.getCarrinho().size();
            countLabel.setText(n + (n == 1 ? " artigo" : " artigos"));
            // Repõe as linhas (quantidades/preços) — cobre o incremento em linha de um item.
            if (itemsView != null) itemsView.refresh();
        });
    }

    /** Linha de artigo no ecrã do cliente. */
    private final class ItemCell extends ListCell<ItemFatura> {

        private final Label desc = new Label();
        private final Label qtd = new Label();
        private final Label total = new Label();
        private final HBox box;

        ItemCell() {
            desc.getStyleClass().add("pdv-cliente-item-desc");
            desc.setWrapText(true);
            qtd.getStyleClass().add("pdv-cliente-item-qtd");
            total.getStyleClass().add("pdv-cliente-item-total");

            VBox esq = new VBox(2, desc, qtd);
            esq.setAlignment(Pos.CENTER_LEFT);
            HBox.setHgrow(esq, Priority.ALWAYS);

            box = new HBox(10, esq, total);
            box.setAlignment(Pos.CENTER_LEFT);
            box.getStyleClass().add("pdv-cliente-item");
        }

        @Override
        protected void updateItem(ItemFatura item, boolean empty) {
            super.updateItem(item, empty);
            if (empty || item == null) {
                setGraphic(null);
                return;
            }
            desc.setText(item.getDescricao());
            BigDecimal preco = item.getPrecoUnitario() != null ? item.getPrecoUnitario() : BigDecimal.ZERO;
            // Artigos pesáveis (granel) mostram os kg; os restantes, a quantidade inteira.
            String quantidade = item.getQuantidadeDecimal() != null
                    ? FMT_PESO.format(item.getQuantidadeDecimal()) + " kg"
                    : String.valueOf(item.getQuantidade());
            qtd.setText(quantidade + " × " + FMT.format(preco) + " Kz");
            total.setText(FMT.format(item.getTotal() != null ? item.getTotal() : BigDecimal.ZERO) + " Kz");
            setGraphic(box);
        }
    }
}
