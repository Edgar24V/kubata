package ao.allon.kubata.faturacao.pdv.view;

import ao.allon.kubata.faturacao.domain.enums.MetodoPagamento;
import ao.allon.kubata.faturacao.ui.components.VirtualKeyboardPopup;
import ao.allon.kubata.faturacao.ui.modal.ModalService;
import ao.allon.kubata.faturacao.ui.util.AlertUtils;
import ao.allon.kubata.faturacao.util.Money;
import atlantafx.base.theme.Styles;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.*;
import javafx.scene.text.TextAlignment;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Diálogo único e partilhado de Pagamento para <b>Kubata Faturação</b> e <b>Kubata PDV</b>.
 *
 * <p>Concebido para ser compacto em ecrãs pequenos (ex.: 800×480 / 1024×600),
 * redimensionável e prático (botões rápidos de numerário, pagamento misto inline,
 * cálculo instantâneo de troco/falta e suporte opcional a terminal TPA).</p>
 */
public class PaymentDialog extends BorderPane {

    private static final MetodoPagamento[] METHODS = {
            MetodoPagamento.CARTAO_POS,
            MetodoPagamento.DINHEIRO,
            MetodoPagamento.TRANSFERENCIA_BANCARIA,
            MetodoPagamento.MOBILE_MONEY,
            MetodoPagamento.CHEQUE
    };

    private final BigDecimal totalAmount;
    private final Consumer<Map<MetodoPagamento, BigDecimal>> onConfirm;
    private final Runnable onCancel;
    private final BiConsumer<BigDecimal, Consumer<String>> tpaCharger;
    private final boolean showFooterButtons;
    private final NumberFormat currencyFormat = Money.getCurrencyFormat();

    private final ToggleGroup methodGroup = new ToggleGroup();
    private final VBox dynamicContent = new VBox(10);
    private final EnumMap<MetodoPagamento, TextField> mixedFields = new EnumMap<>(MetodoPagamento.class);

    private MetodoPagamento selectedMethod = MetodoPagamento.CARTAO_POS;
    private boolean mixed = false;

    private TextField txtAmount;
    private TextField txtReference;
    private Label lblSummaryTitle;
    private Label lblSummaryValue;
    private HBox summaryCard;
    private Label lblTpaStatus;
    private VBox splitContent;

    /**
     * Construtor utilizado pelo <b>Kubata Faturação</b> (inclui barra de botões Cancelar / Confirmar).
     */
    public PaymentDialog(BigDecimal totalAmount,
                         Consumer<Map<MetodoPagamento, BigDecimal>> onConfirm,
                         ModalService modalService,
                         Runnable onCancel) {
        this(totalAmount, onConfirm, onCancel, null, true);
    }

    /**
     * Construtor embutido utilizado pelo <b>Kubata PDV</b> (os botões de confirmação
     * são renderizados pelo {@code PdvModalManager}).
     */
    public PaymentDialog(BigDecimal totalAmount,
                         BiConsumer<BigDecimal, Consumer<String>> tpaCharger) {
        this(totalAmount, null, null, tpaCharger, false);
    }

    private PaymentDialog(BigDecimal totalAmount,
                          Consumer<Map<MetodoPagamento, BigDecimal>> onConfirm,
                          Runnable onCancel,
                          BiConsumer<BigDecimal, Consumer<String>> tpaCharger,
                          boolean showFooterButtons) {
        this.totalAmount = totalAmount == null ? BigDecimal.ZERO : totalAmount;
        this.onConfirm = onConfirm;
        this.onCancel = onCancel;
        this.tpaCharger = tpaCharger;
        this.showFooterButtons = showFooterButtons;

        getStyleClass().add("payment-dialog");
        setMinSize(0, 0);
        setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        setStyle("-fx-background-color: #FFFFFF;");

        // Inicializa primeiro os componentes do painel de detalhes.
        // createMethodsPane() selecciona o método inicial e dispara o listener,
        // que chama updateDynamicContent()/updateSummary(); por isso os labels
        // do TPA e do resumo têm de existir antes dessa selecção.
        VBox centerPane = createDetailsPane();
        VBox leftPane = createMethodsPane();

        setLeft(leftPane);
        setCenter(centerPane);

        // Adapta a largura do painel lateral em ecrãs estreitos
        widthProperty().addListener((obs, oldW, newW) -> {
            double w = newW == null ? 800 : newW.doubleValue();
            leftPane.setPrefWidth(w < 680 ? 195 : (w < 900 ? 225 : 250));
        });

        setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE && this.onCancel != null) {
                this.onCancel.run();
            } else if (e.getCode() == KeyCode.ENTER && this.showFooterButtons) {
                confirm();
            }
        });

        updateDynamicContent();
    }

    /** Valida os valores introduzidos; devolve {@code null} se estiver pronto a finalizar. */
    public String validationMessage() {
        Map<MetodoPagamento, BigDecimal> payments = getPaymentsMap();
        if (payments.isEmpty()) {
            return "Informe pelo menos um método de pagamento.";
        }
        BigDecimal paid = payments.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        if (paid.compareTo(totalAmount) < 0) {
            return "O valor recebido é inferior ao total a pagar (" + currencyFormat.format(totalAmount.subtract(paid)) + " em falta).";
        }
        BigDecimal change = paid.subtract(totalAmount);
        BigDecimal cash = payments.getOrDefault(MetodoPagamento.DINHEIRO, BigDecimal.ZERO);
        if (change.signum() > 0 && cash.compareTo(change) < 0) {
            return "O troco só pode ser devolvido a partir de valor recebido em numerário.";
        }
        return null;
    }

    /** Mapa de pagamentos efectivo (no modo simples com numerário acima do total, mantém o valor recebido). */
    public Map<MetodoPagamento, BigDecimal> getPaymentsMap() {
        Map<MetodoPagamento, BigDecimal> result = new LinkedHashMap<>();
        if (mixed) {
            for (MetodoPagamento m : METHODS) {
                TextField f = mixedFields.get(m);
                if (f != null) {
                    BigDecimal v = parseDecimal(f.getText());
                    if (v.signum() > 0) {
                        result.put(m, v);
                    }
                }
            }
        } else if (txtAmount != null) {
            BigDecimal v = parseDecimal(txtAmount.getText());
            if (v.signum() > 0) {
                result.put(selectedMethod, v);
            }
        }
        return result;
    }

    /** Devolve os pagamentos ajustados ao total (para gravação no Faturação). */
    private Map<MetodoPagamento, BigDecimal> getFinalizedPaymentsForInvoice() {
        Map<MetodoPagamento, BigDecimal> raw = getPaymentsMap();
        if (!mixed && raw.size() == 1) {
            Map<MetodoPagamento, BigDecimal> normalized = new LinkedHashMap<>();
            normalized.put(selectedMethod, totalAmount);
            return normalized;
        }
        return raw;
    }

    // ── Painel esquerdo: Métodos ─────────────────────────────────────────────

    private VBox createMethodsPane() {
        VBox pane = new VBox(10);
        pane.setPadding(new Insets(12));
        pane.setPrefWidth(225);
        pane.setMinWidth(185);
        pane.setStyle("-fx-background-color: #F8FAFC; -fx-border-color: #E2E8F0; -fx-border-width: 0 1 0 0;");

        Label title = new Label("Método");
        title.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: #1E293B;");

        GridPane grid = new GridPane();
        grid.setHgap(6);
        grid.setVgap(6);
        ColumnConstraints c1 = new ColumnConstraints();
        c1.setPercentWidth(50);
        ColumnConstraints c2 = new ColumnConstraints();
        c2.setPercentWidth(50);
        grid.getColumnConstraints().addAll(c1, c2);

        String[] labels = {"Multicaixa", "Numerário", "Transf.", "Mobile", "Cheque"};
        Feather[] icons = {Feather.CREDIT_CARD, Feather.DOLLAR_SIGN, Feather.REPEAT,
                Feather.SMARTPHONE, Feather.FILE_TEXT};

        for (int i = 0; i < METHODS.length; i++) {
            ToggleButton btn = new ToggleButton(labels[i]);
            FontIcon ic = new FontIcon(icons[i]);
            ic.setIconSize(16);
            btn.setGraphic(ic);
            btn.getStyleClass().addAll(Styles.BUTTON_OUTLINED, "method-card");
            btn.setContentDisplay(ContentDisplay.TOP);
            btn.setTextAlignment(TextAlignment.CENTER);
            btn.setWrapText(true);
            btn.setMaxWidth(Double.MAX_VALUE);
            btn.setPrefHeight(58);
            btn.setStyle("-fx-font-size: 11px; -fx-font-weight: bold;");
            btn.setToggleGroup(methodGroup);

            final MetodoPagamento method = METHODS[i];
            btn.selectedProperty().addListener((obs, was, isNow) -> {
                if (isNow) {
                    selectedMethod = method;
                    mixed = false;
                    updateDynamicContent();
                }
            });

            grid.add(btn, i % 2, i / 2);
            if (i == 0) {
                btn.setSelected(true);
            }
        }

        ToggleButton btnSplit = new ToggleButton("Misto (Dividir)");
        FontIcon splitIcon = new FontIcon(Feather.LAYERS);
        splitIcon.setIconSize(15);
        btnSplit.setGraphic(splitIcon);
        btnSplit.getStyleClass().addAll(Styles.BUTTON_OUTLINED, "method-card");
        btnSplit.setMaxWidth(Double.MAX_VALUE);
        btnSplit.setPrefHeight(40);
        btnSplit.setStyle("-fx-font-size: 11.5px; -fx-font-weight: bold;");
        btnSplit.setToggleGroup(methodGroup);
        btnSplit.selectedProperty().addListener((obs, was, isNow) -> {
            if (isNow) {
                mixed = true;
                updateDynamicContent();
            }
        });
        grid.add(btnSplit, 0, 3, 2, 1);

        Label hint = new Label("Use «Misto» para combinar Numerário + Multicaixa ou outros métodos.");
        hint.setWrapText(true);
        hint.setStyle("-fx-font-size: 11px; -fx-text-fill: #64748B;");

        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);

        pane.getChildren().addAll(title, grid, spacer, new Separator(), hint);
        return pane;
    }

    // ── Painel central: Total, Valores & Acções ──────────────────────────────

    private VBox createDetailsPane() {
        VBox wrapper = new VBox(10);
        wrapper.setPadding(new Insets(14));
        wrapper.setMinWidth(0);

        // Cartão de Total compacto e moderno
        VBox totalCard = new VBox(2);
        totalCard.setAlignment(Pos.CENTER);
        totalCard.setPadding(new Insets(12, 16, 12, 16));
        totalCard.setStyle("-fx-background-color: linear-gradient(to right, #217346, #1B5E3A); -fx-background-radius: 8;");

        Label lblTotalCaption = new Label("TOTAL A PAGAR");
        lblTotalCaption.setStyle("-fx-text-fill: rgba(255,255,255,0.85); -fx-font-size: 10.5px; -fx-font-weight: bold;");

        Label lblTotalValue = new Label(currencyFormat.format(totalAmount));
        lblTotalValue.setStyle("-fx-text-fill: white; -fx-font-size: 26px; -fx-font-weight: bold;");

        totalCard.getChildren().addAll(lblTotalCaption, lblTotalValue);

        // Conteúdo dinâmico com scroll (nunca corta em telas pequenas)
        dynamicContent.setFillWidth(true);
        ScrollPane scroll = new ScrollPane(dynamicContent);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setStyle("-fx-background-color: transparent; -fx-background: transparent; -fx-border-color: transparent;");
        VBox.setVgrow(scroll, Priority.ALWAYS);

        // Cartão de Resumo (Troco / Em falta / Exacto)
        lblSummaryTitle = new Label("Estado:");
        lblSummaryTitle.setStyle("-fx-font-size: 12.5px; -fx-font-weight: bold; -fx-text-fill: #334155;");
        lblSummaryValue = new Label("Valor exacto");
        lblSummaryValue.setStyle("-fx-font-size: 17px; -fx-font-weight: bold; -fx-text-fill: #217346;");

        Region sumSpacer = new Region();
        HBox.setHgrow(sumSpacer, Priority.ALWAYS);

        summaryCard = new HBox(10, lblSummaryTitle, sumSpacer, lblSummaryValue);
        summaryCard.setAlignment(Pos.CENTER_LEFT);
        summaryCard.setPadding(new Insets(10, 14, 10, 14));
        summaryCard.setStyle("-fx-background-color: #F0FDF4; -fx-border-color: #BBF7D0; -fx-border-radius: 8; -fx-background-radius: 8;");

        lblTpaStatus = new Label("");
        lblTpaStatus.setWrapText(true);
        lblTpaStatus.setVisible(false);
        lblTpaStatus.setManaged(false);
        lblTpaStatus.setStyle("-fx-font-size: 11.5px; -fx-text-fill: #1E40AF; -fx-font-weight: bold;");

        wrapper.getChildren().addAll(totalCard, scroll, lblTpaStatus, summaryCard);

        if (showFooterButtons) {
            HBox actions = new HBox(8);
            actions.setAlignment(Pos.CENTER_RIGHT);
            actions.setPadding(new Insets(4, 0, 0, 0));

            Button btnCancel = new Button("Cancelar");
            btnCancel.getStyleClass().addAll(Styles.BUTTON_OUTLINED);
            btnCancel.setPrefHeight(36);
            btnCancel.setOnAction(e -> {
                if (onCancel != null) onCancel.run();
            });

            Button btnConfirm = new Button("Confirmar Pagamento", new FontIcon(Feather.CHECK));
            btnConfirm.getStyleClass().addAll(Styles.SUCCESS);
            btnConfirm.setPrefHeight(36);
            btnConfirm.setPrefWidth(190);
            btnConfirm.setDefaultButton(true);
            btnConfirm.setOnAction(e -> confirm());

            actions.getChildren().addAll(btnCancel, btnConfirm);
            wrapper.getChildren().add(actions);
        }

        return wrapper;
    }

    private void updateDynamicContent() {
        dynamicContent.getChildren().clear();
        setTpaStatus(null);
        if (mixed) {
            if (splitContent == null) {
                splitContent = createSplitContent();
            }
            dynamicContent.getChildren().add(splitContent);
        } else {
            showSingleMethod();
        }
        updateSummary();
    }

    private void showSingleMethod() {
        Label section = new Label(methodTitle(selectedMethod));
        section.setStyle("-fx-font-size: 13.5px; -fx-font-weight: bold; -fx-text-fill: #1E293B;");

        Label lblInput = new Label(selectedMethod == MetodoPagamento.DINHEIRO
                ? "Valor Recebido (Kz)" : "Valor a Pagar (Kz)");
        lblInput.setStyle("-fx-font-size: 11.5px; -fx-font-weight: bold; -fx-text-fill: #475569;");

        txtAmount = createAmountField();
        txtAmount.setText(formatInput(totalAmount));
        txtAmount.setStyle("-fx-font-size: 17px; -fx-font-weight: bold;");
        txtAmount.textProperty().addListener((obs, o, n) -> updateSummary());
        HBox.setHgrow(txtAmount, Priority.ALWAYS);

        Button btnPad = new Button("", new FontIcon(Feather.TYPE));
        btnPad.setTooltip(new Tooltip("Teclado numérico"));
        btnPad.getStyleClass().addAll(Styles.BUTTON_OUTLINED);
        btnPad.setPrefHeight(38);
        btnPad.setOnAction(e -> VirtualKeyboardPopup.show(
                txtAmount, VirtualKeyboardPopup.KeyboardType.NUMERIC,
                showFooterButtons ? this::confirm : null));

        HBox inputRow = new HBox(6, txtAmount, btnPad);
        inputRow.setAlignment(Pos.CENTER_LEFT);

        if (selectedMethod == MetodoPagamento.CARTAO_POS && tpaCharger != null) {
            Button btnTpa = new Button("Cobrar TPA", new FontIcon(Feather.CREDIT_CARD));
            btnTpa.getStyleClass().addAll(Styles.BUTTON_OUTLINED);
            btnTpa.setPrefHeight(38);
            btnTpa.setOnAction(e -> cobrarNoTpa(txtAmount, false));
            inputRow.getChildren().add(btnTpa);
        }

        dynamicContent.getChildren().addAll(section, lblInput, inputRow);

        if (selectedMethod == MetodoPagamento.DINHEIRO) {
            FlowPane quick = new FlowPane(6, 6);
            quick.getChildren().add(createQuickCashButton("Exato", totalAmount, true));
            for (int v : new int[]{1000, 2000, 5000, 10000, 20000}) {
                quick.getChildren().add(createQuickCashButton("+" + String.format("%,d", v).replace(',', '.'), BigDecimal.valueOf(v), false));
            }
            Button btnClear = new Button("Limpar");
            btnClear.getStyleClass().addAll(Styles.BUTTON_OUTLINED);
            btnClear.setStyle("-fx-font-size: 11px; -fx-padding: 5 10 5 10;");
            btnClear.setOnAction(e -> {
                txtAmount.clear();
                txtAmount.requestFocus();
            });
            quick.getChildren().add(btnClear);
            dynamicContent.getChildren().add(quick);
        } else {
            Label lblRef = new Label("Referência / Talão (opcional)");
            lblRef.setStyle("-fx-font-size: 11.5px; -fx-font-weight: bold; -fx-text-fill: #475569;");
            txtReference = new TextField();
            txtReference.setPromptText("Ex.: n.º da transacção ou comprovativo...");
            dynamicContent.getChildren().addAll(lblRef, txtReference);
        }

        Platform.runLater(() -> {
            txtAmount.requestFocus();
            txtAmount.selectAll();
        });
    }

    private VBox createSplitContent() {
        VBox box = new VBox(8);
        Label title = new Label("Dividir entre métodos");
        title.setStyle("-fx-font-size: 13.5px; -fx-font-weight: bold; -fx-text-fill: #1E293B;");

        GridPane grid = new GridPane();
        grid.setHgap(6);
        grid.setVgap(6);
        ColumnConstraints cLabel = new ColumnConstraints(96);
        ColumnConstraints cField = new ColumnConstraints();
        cField.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().addAll(cLabel, cField);

        int row = 0;
        for (MetodoPagamento m : METHODS) {
            Label lbl = new Label(shortMethodLabel(m));
            lbl.setStyle("-fx-font-size: 11.5px; -fx-font-weight: bold; -fx-text-fill: #334155;");

            TextField field = createAmountField();
            field.textProperty().addListener((obs, o, n) -> updateSummary());
            mixedFields.put(m, field);

            Button btnResto = new Button("Resto");
            btnResto.getStyleClass().addAll(Styles.BUTTON_OUTLINED);
            btnResto.setStyle("-fx-font-size: 11px; -fx-padding: 4 8 4 8;");
            btnResto.setOnAction(e -> fillRemaining(field));

            HBox controls = new HBox(4, btnResto);
            if (m == MetodoPagamento.CARTAO_POS && tpaCharger != null) {
                Button btnTpa = new Button("", new FontIcon(Feather.CREDIT_CARD));
                btnTpa.getStyleClass().addAll(Styles.BUTTON_OUTLINED);
                btnTpa.setTooltip(new Tooltip("Cobrar restante no TPA"));
                btnTpa.setOnAction(e -> cobrarNoTpa(field, true));
                controls.getChildren().add(btnTpa);
            }

            grid.add(lbl, 0, row);
            grid.add(field, 1, row);
            grid.add(controls, 2, row);
            row++;
        }

        box.getChildren().addAll(title, grid);
        return box;
    }

    private Button createQuickCashButton(String label, BigDecimal amount, boolean replace) {
        Button btn = new Button(label);
        btn.getStyleClass().addAll(Styles.BUTTON_OUTLINED);
        btn.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-padding: 5 10 5 10;");
        btn.setOnAction(e -> {
            if (replace) {
                txtAmount.setText(formatInput(amount));
            } else {
                txtAmount.setText(formatInput(parseDecimal(txtAmount.getText()).add(amount)));
            }
            txtAmount.requestFocus();
            txtAmount.positionCaret(txtAmount.getText().length());
        });
        return btn;
    }

    private TextField createAmountField() {
        TextField field = new TextField();
        field.setPromptText("0,00");
        field.setTextFormatter(new TextFormatter<>(change ->
                change.getControlNewText().matches("\\d{0,12}([\\.,]\\d{0,2})?") ? change : null));
        field.focusedProperty().addListener((obs, was, focused) -> {
            if (focused) {
                VirtualKeyboardPopup.show(field, VirtualKeyboardPopup.KeyboardType.NUMERIC,
                        showFooterButtons ? this::confirm : null);
            }
        });
        return field;
    }

    private void fillRemaining(TextField target) {
        BigDecimal used = mixedFields.entrySet().stream()
                .filter(e -> e.getValue() != target)
                .map(e -> parseDecimal(e.getValue().getText()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        target.setText(formatInput(totalAmount.subtract(used).max(BigDecimal.ZERO)));
    }

    private void cobrarNoTpa(TextField target, boolean mixedMode) {
        BigDecimal amount = mixedMode
                ? totalAmount.subtract(mixedFields.values().stream()
                        .map(f -> f == target ? BigDecimal.ZERO : parseDecimal(f.getText()))
                        .reduce(BigDecimal.ZERO, BigDecimal::add)).max(BigDecimal.ZERO)
                : parseDecimal(target.getText());
        if (amount.signum() <= 0) {
            setTpaStatus("Sem valor restante para cobrar no TPA.");
            return;
        }
        setTpaStatus("A aguardar confirmação do terminal TPA…");
        tpaCharger.accept(amount, statusText -> {
            setTpaStatus(statusText);
            updateSummary();
        });
    }

    private void setTpaStatus(String text) {
        boolean show = text != null && !text.isBlank();
        lblTpaStatus.setText(show ? text : "");
        lblTpaStatus.setVisible(show);
        lblTpaStatus.setManaged(show);
    }

    private void updateSummary() {
        Map<MetodoPagamento, BigDecimal> entered = getPaymentsMap();
        BigDecimal paid = entered.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal balance = totalAmount.subtract(paid);
        BigDecimal cash = entered.getOrDefault(MetodoPagamento.DINHEIRO, BigDecimal.ZERO);

        if (balance.signum() > 0) {
            lblSummaryTitle.setText("Falta pagar:");
            lblSummaryValue.setText(currencyFormat.format(balance));
            setSummaryStyle("#FFFBEB", "#FCD34D", "#B45309");
        } else if (balance.signum() < 0) {
            BigDecimal change = balance.abs();
            if (cash.compareTo(change) >= 0) {
                lblSummaryTitle.setText("Troco:");
                lblSummaryValue.setText(currencyFormat.format(change));
                setSummaryStyle("#F0FDF4", "#BBF7D0", "#217346");
            } else {
                lblSummaryTitle.setText("Excesso sem numerário:");
                lblSummaryValue.setText(currencyFormat.format(change));
                setSummaryStyle("#FEF2F2", "#FECACA", "#C62828");
            }
        } else {
            lblSummaryTitle.setText("Estado:");
            lblSummaryValue.setText("Valor exacto");
            setSummaryStyle("#F0FDF4", "#BBF7D0", "#217346");
        }
    }

    private void setSummaryStyle(String bg, String border, String textColor) {
        summaryCard.setStyle("-fx-background-color: " + bg + "; -fx-border-color: " + border
                + "; -fx-border-radius: 8; -fx-background-radius: 8;");
        lblSummaryValue.setStyle("-fx-font-size: 17px; -fx-font-weight: bold; -fx-text-fill: " + textColor + ";");
    }

    private void confirm() {
        String err = validationMessage();
        if (err != null) {
            AlertUtils.showWarningAlert("Pagamento inválido", err);
            return;
        }
        Map<MetodoPagamento, BigDecimal> finalized = getFinalizedPaymentsForInvoice();
        // Fecha o modal de pagamento ANTES de chamar onConfirm para não fechar o modal "Imprimir fatura?"
        if (onCancel != null) {
            onCancel.run();
        }
        if (onConfirm != null) {
            onConfirm.accept(finalized);
        }
    }

    private static BigDecimal parseDecimal(String raw) {
        if (raw == null || raw.isBlank()) {
            return BigDecimal.ZERO;
        }
        try {
            return new BigDecimal(raw.trim().replace(",", "."));
        } catch (NumberFormatException e) {
            return BigDecimal.ZERO;
        }
    }

    private static String formatInput(BigDecimal val) {
        return val.setScale(2, RoundingMode.HALF_UP).toPlainString().replace('.', ',');
    }

    private static String shortMethodLabel(MetodoPagamento m) {
        return switch (m) {
            case CARTAO_POS -> "Multicaixa";
            case DINHEIRO -> "Numerário";
            case TRANSFERENCIA_BANCARIA -> "Transferência";
            case MOBILE_MONEY -> "Mobile Money";
            case CHEQUE -> "Cheque";
            case MISTO -> "Misto";
        };
    }

    private static String methodTitle(MetodoPagamento m) {
        return switch (m) {
            case CARTAO_POS -> "Pagamento via Multicaixa / TPA";
            case DINHEIRO -> "Pagamento em Numerário";
            case TRANSFERENCIA_BANCARIA -> "Transferência Bancária";
            case MOBILE_MONEY -> "Mobile Money";
            case CHEQUE -> "Pagamento por Cheque";
            case MISTO -> "Pagamento Misto";
        };
    }
}
