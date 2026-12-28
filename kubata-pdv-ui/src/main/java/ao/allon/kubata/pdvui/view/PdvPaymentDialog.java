package ao.allon.kubata.pdvui.view;

import ao.allon.kubata.faturacao.domain.enums.MetodoPagamento;
import ao.allon.kubata.pdvservice.dto.ParcelaPagamento;
import ao.allon.kubata.pdvservice.service.PdvTpaService;
import ao.allon.kubata.faturacao.ui.components.VirtualKeyboardPopup;
import ao.allon.kubata.pdvui.ui.util.PdvIconUtils;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import org.kordamp.ikonli.feather.Feather;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Payment selection and amount entry, matching the Faturacao PDV checkout flow. */
final class PdvPaymentDialog extends HBox {

    private static final MetodoPagamento[] METHODS = {
            MetodoPagamento.CARTAO_POS,
            MetodoPagamento.DINHEIRO,
            MetodoPagamento.TRANSFERENCIA_BANCARIA,
            MetodoPagamento.MOBILE_MONEY,
            MetodoPagamento.CHEQUE
    };

    private final BigDecimal total;
    private final BiConsumer<BigDecimal, Consumer<PdvTpaService.Transacao>> tpaCharger;
    private final ToggleGroup methodGroup = new ToggleGroup();
    private final VBox dynamicContent = new VBox(16);
    private final EnumMap<MetodoPagamento, TextField> mixedFields = new EnumMap<>(MetodoPagamento.class);
    private final Label paymentSummary = new Label();
    private final Label tpaResult = new Label();

    private MetodoPagamento selectedMethod = MetodoPagamento.CARTAO_POS;
    private TextField singleAmountField;
    private VBox splitContent;
    private boolean mixed;

    PdvPaymentDialog(BigDecimal total,
                     BiConsumer<BigDecimal, Consumer<PdvTpaService.Transacao>> tpaCharger) {
        this.total = total == null ? BigDecimal.ZERO : total;
        this.tpaCharger = tpaCharger;

        getStyleClass().add("pdv-payment-layout");
        setAlignment(Pos.CENTER_LEFT);
        setSpacing(0);

        VBox methodsPane = createMethodsPane();
        VBox detailsPane = createDetailsPane();
        getChildren().addAll(methodsPane, detailsPane);
        HBox.setHgrow(detailsPane, Priority.ALWAYS);
        methodsPane.setPrefWidth(270);
        methodsPane.setMinWidth(230);
        widthProperty().addListener((o, oldWidth, width) ->
                methodsPane.setPrefWidth(width.doubleValue() < 850 ? 260 : 300));
    }

    String validationMessage() {
        Map<MetodoPagamento, BigDecimal> payments = payments();
        if (payments.isEmpty()) {
            return "Informe pelo menos um método de pagamento.";
        }
        BigDecimal paid = payments.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        if (paid.compareTo(total) < 0) {
            return "O valor informado é inferior ao total a pagar.";
        }

        BigDecimal change = paid.subtract(total);
        BigDecimal cash = payments.getOrDefault(MetodoPagamento.DINHEIRO, BigDecimal.ZERO);
        if (change.signum() > 0 && cash.compareTo(change) < 0) {
            return "O troco só pode ser atribuído ao valor recebido em numerário.";
        }
        return null;
    }

    List<ParcelaPagamento> parcelas() {
        List<ParcelaPagamento> result = new ArrayList<>();
        payments().forEach((method, amount) -> {
            if (amount.signum() > 0) result.add(new ParcelaPagamento(method, amount));
        });
        return result;
    }

    private VBox createMethodsPane() {
        VBox pane = new VBox(16);
        pane.getStyleClass().add("pdv-payment-methods");
        pane.setPadding(new Insets(16));
        pane.setAlignment(Pos.TOP_LEFT);

        Label title = new Label("Método de Pagamento");
        title.getStyleClass().add("pdv-payment-section-title");

        GridPane grid = new GridPane();
        grid.setHgap(8);
        grid.setVgap(8);

        String[] labels = {"Multicaixa", "Numerário", "Transferência", "Mobile Money", "Cheque"};
        Feather[] icons = {Feather.CREDIT_CARD, Feather.DOLLAR_SIGN, Feather.REPEAT,
                Feather.SMARTPHONE, Feather.FILE_TEXT};
        for (int i = 0; i < METHODS.length; i++) {
            ToggleButton card = new ToggleButton(labels[i]);
            card.setGraphic(PdvIconUtils.icon(icons[i], 20, "#217346"));
            card.getStyleClass().add("pdv-payment-method");
            card.setContentDisplay(ContentDisplay.TOP);
            card.setWrapText(true);
            card.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
            card.setPrefSize(96, 64);
            card.setToggleGroup(methodGroup);
            MetodoPagamento method = METHODS[i];
            card.selectedProperty().addListener((o, wasSelected, selected) -> {
                if (selected) {
                    selectedMethod = method;
                    mixed = false;
                    updateDynamicContent();
                }
            });
            grid.add(card, i % 2, i / 2);
            if (i == 0) card.setSelected(true);
        }

        Button splitButton = new Button("Pagamento Misto", PdvIconUtils.icon(Feather.LAYERS, 18, "#217346"));
        splitButton.getStyleClass().add("pdv-payment-method");
        splitButton.setMaxWidth(Double.MAX_VALUE);
        splitButton.setPrefHeight(44);
        splitButton.setOnAction(e -> {
            mixed = true;
            methodGroup.selectToggle(null);
            updateDynamicContent();
        });
        grid.add(splitButton, 0, 3, 2, 1);

        Label infoTitle = new Label("Informação");
        infoTitle.getStyleClass().add("pdv-payment-info-title");
        Label info = new Label("Para pagamentos via TPA, confirme a operação no terminal antes de finalizar a venda. Use Pagamento Misto para dividir o valor.");
        info.getStyleClass().add("pdv-payment-info");
        info.setWrapText(true);

        pane.getChildren().addAll(title, grid, new Separator(), infoTitle, info);
        return pane;
    }

    private VBox createDetailsPane() {
        VBox pane = new VBox(16);
        pane.getStyleClass().add("pdv-payment-details");
        pane.setPadding(new Insets(18));
        pane.setAlignment(Pos.TOP_CENTER);

        VBox totalCard = new VBox(6);
        totalCard.getStyleClass().add("pdv-payment-total-card");
        totalCard.setAlignment(Pos.CENTER);
        Label caption = new Label("TOTAL A PAGAR");
        caption.getStyleClass().add("pdv-payment-total-caption");
        Label amount = new Label(PdvDialogs.fmt(total) + " Kz");
        amount.getStyleClass().add("pdv-payment-total-value");
        totalCard.getChildren().addAll(caption, amount);

        dynamicContent.setFillWidth(true);
        VBox.setVgrow(dynamicContent, Priority.ALWAYS);
        paymentSummary.getStyleClass().add("pdv-payment-summary");
        paymentSummary.setWrapText(true);
        paymentSummary.setMaxWidth(Double.MAX_VALUE);
        tpaResult.getStyleClass().add("pdv-payment-tpa-result");
        tpaResult.setWrapText(true);

        pane.getChildren().addAll(totalCard, dynamicContent, paymentSummary, tpaResult);
        return pane;
    }

    private void updateDynamicContent() {
        dynamicContent.getChildren().clear();
        tpaResult.setText("");
        if (mixed) {
            showSplitPayment();
        } else {
            showSinglePayment();
        }
        updateSummary();
    }

    private void showSinglePayment() {
        Label section = new Label(methodDetailsTitle(selectedMethod));
        section.getStyleClass().add("pdv-payment-section-title");

        Label amountLabel = new Label(selectedMethod == MetodoPagamento.DINHEIRO
                ? "Valor Recebido (Kz)" : "Valor a Pagar (Kz)");
        amountLabel.getStyleClass().add("pdv-payment-field-label");

        singleAmountField = createAmountField();
        singleAmountField.setText(formatInput(total));
        HBox inputRow = new HBox(8, singleAmountField);
        inputRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(singleAmountField, Priority.ALWAYS);

        Button keyboard = new Button("Teclado", PdvIconUtils.icon(Feather.TYPE, 14));
        keyboard.getStyleClass().add("button-outlined");
        keyboard.setOnAction(e -> VirtualKeyboardPopup.show(
                singleAmountField, VirtualKeyboardPopup.KeyboardType.NUMERIC));
        inputRow.getChildren().add(keyboard);

        if (selectedMethod == MetodoPagamento.CARTAO_POS) {
            Button charge = new Button("Cobrar TPA", PdvIconUtils.icon(Feather.CREDIT_CARD, 14));
            charge.getStyleClass().add("button-outlined");
            charge.setTooltip(new Tooltip("Enviar o valor ao terminal de pagamento"));
            charge.setOnAction(e -> cobrarNoTpa(singleAmountField, false));
            inputRow.getChildren().add(charge);
        }

        Label help = new Label(methodHelp(selectedMethod));
        help.getStyleClass().add("pdv-payment-info");
        help.setWrapText(true);
        dynamicContent.getChildren().addAll(section, amountLabel, inputRow);

        if (selectedMethod == MetodoPagamento.DINHEIRO) {
            FlowPane quickCash = new FlowPane(6, 6);
            Button btnExato = new Button("Exato");
            btnExato.getStyleClass().add("button-outlined");
            btnExato.setOnAction(e -> singleAmountField.setText(formatInput(total)));
            quickCash.getChildren().add(btnExato);
            for (int v : new int[]{1000, 2000, 5000, 10000, 20000}) {
                Button b = new Button("+" + String.format("%,d", v).replace(',', '.'));
                b.getStyleClass().add("button-outlined");
                final BigDecimal inc = BigDecimal.valueOf(v);
                b.setOnAction(e -> {
                    BigDecimal cur = PdvDialogs.parse(singleAmountField.getText());
                    singleAmountField.setText(formatInput(cur.add(inc)));
                });
                quickCash.getChildren().add(b);
            }
            dynamicContent.getChildren().add(quickCash);
        }

        dynamicContent.getChildren().add(help);
        singleAmountField.textProperty().addListener((o, oldValue, newValue) -> updateSummary());
        Platform.runLater(() -> {
            singleAmountField.requestFocus();
            singleAmountField.selectAll();
        });
    }

    private void showSplitPayment() {
        if (splitContent == null) splitContent = createSplitContent();
        dynamicContent.getChildren().add(splitContent);
    }

    private VBox createSplitContent() {
        VBox content = new VBox(10);
        Label title = new Label("Dividir entre métodos de pagamento");
        title.getStyleClass().add("pdv-payment-section-title");
        GridPane grid = new GridPane();
        grid.setHgap(8);
        grid.setVgap(8);
        grid.getColumnConstraints().add(new ColumnConstraints(105));
        ColumnConstraints inputColumn = new ColumnConstraints();
        inputColumn.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().add(inputColumn);

        int row = 0;
        for (MetodoPagamento method : METHODS) {
            Label label = new Label(PdvDialogs.labelMetodo(method));
            label.getStyleClass().add("pdv-payment-field-label");
            TextField field = createAmountField();
            field.textProperty().addListener((o, oldValue, newValue) -> updateSummary());
            mixedFields.put(method, field);
            HBox controls = new HBox(4);
            Button fill = new Button("Resto");
            fill.getStyleClass().add("button-outlined");
            fill.setTooltip(new Tooltip("Preencher o valor restante"));
            fill.setOnAction(e -> fillRemaining(field));
            controls.getChildren().add(fill);
            if (method == MetodoPagamento.CARTAO_POS) {
                Button charge = new Button("", PdvIconUtils.icon(Feather.CREDIT_CARD, 14));
                charge.getStyleClass().add("button-outlined");
                charge.setTooltip(new Tooltip("Cobrar o restante no TPA"));
                charge.setOnAction(e -> cobrarNoTpa(field, true));
                controls.getChildren().add(charge);
            }
            grid.add(label, 0, row);
            grid.add(field, 1, row);
            grid.add(controls, 2, row);
            GridPane.setHgrow(field, Priority.ALWAYS);
            row++;
        }

        content.getChildren().addAll(title, grid);
        return content;
    }

    private TextField createAmountField() {
        TextField field = new TextField();
        field.setPromptText("0,00");
        field.setPrefWidth(150);
        field.setTextFormatter(new TextFormatter<String>(change ->
                change.getControlNewText().matches("\\d{0,12}([\\.,]\\d{0,2})?")
                        ? change : null));
        field.focusedProperty().addListener((o, wasFocused, focused) -> {
            if (focused) VirtualKeyboardPopup.show(field, VirtualKeyboardPopup.KeyboardType.NUMERIC);
        });
        return field;
    }

    private void fillRemaining(TextField target) {
        BigDecimal alreadyPaid = mixedFields.entrySet().stream()
                .filter(entry -> entry.getValue() != target)
                .map(entry -> PdvDialogs.parse(entry.getValue().getText()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        target.setText(formatInput(total.subtract(alreadyPaid).max(BigDecimal.ZERO)));
    }

    private void cobrarNoTpa(TextField target, boolean mixedPayment) {
        BigDecimal amount = mixedPayment
                ? total.subtract(mixedFields.values().stream()
                        .map(field -> field == target ? BigDecimal.ZERO : PdvDialogs.parse(field.getText()))
                        .reduce(BigDecimal.ZERO, BigDecimal::add))
                        .max(BigDecimal.ZERO)
                : PdvDialogs.parse(target.getText());
        if (amount.signum() <= 0) {
            tpaResult.setText("Não existe valor restante para cobrar no TPA.");
            return;
        }
        tpaResult.setText("A aguardar confirmação do terminal…");
        tpaCharger.accept(amount, transaction -> {
            BigDecimal paid = transaction.valor() != null ? transaction.valor() : amount;
            target.setText(mixedPayment
                    ? PdvDialogs.parse(target.getText()).add(paid).toPlainString()
                    : paid.toPlainString());
            tpaResult.setText("TPA aprovado" + (transaction.autorizacao() != null
                    ? " · Autorização " + transaction.autorizacao() + " · NSU " + transaction.nsu()
                    : ""));
            updateSummary();
        });
    }

    private void updateSummary() {
        Map<MetodoPagamento, BigDecimal> entered = payments();
        BigDecimal paid = entered.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal balance = total.subtract(paid);
        BigDecimal cash = entered.getOrDefault(MetodoPagamento.DINHEIRO, BigDecimal.ZERO);
        if (balance.signum() > 0) {
            paymentSummary.setText("Restante: " + PdvDialogs.fmt(balance) + " Kz");
            setSummaryTone("pdv-payment-summary-pending");
        } else if (balance.signum() < 0) {
            BigDecimal change = balance.abs();
            if (cash.compareTo(change) >= 0) {
                paymentSummary.setText("Troco: " + PdvDialogs.fmt(change) + " Kz");
                setSummaryTone("pdv-payment-summary-ready");
            } else {
                paymentSummary.setText("Excesso sem cobertura em numerário: " + PdvDialogs.fmt(change) + " Kz");
                setSummaryTone("pdv-payment-summary-error");
            }
        } else {
            paymentSummary.setText("Valor exacto — pronto para finalizar.");
            setSummaryTone("pdv-payment-summary-ready");
        }
    }

    private void setSummaryTone(String tone) {
        paymentSummary.getStyleClass().removeAll(
                "pdv-payment-summary-pending", "pdv-payment-summary-ready", "pdv-payment-summary-error");
        paymentSummary.getStyleClass().add(tone);
    }

    private Map<MetodoPagamento, BigDecimal> payments() {
        EnumMap<MetodoPagamento, BigDecimal> result = new EnumMap<>(MetodoPagamento.class);
        if (mixed) {
            mixedFields.forEach((method, field) -> {
                BigDecimal value = PdvDialogs.parse(field.getText());
                if (value.signum() > 0) result.put(method, value);
            });
        } else if (singleAmountField != null) {
            BigDecimal value = PdvDialogs.parse(singleAmountField.getText());
            if (value.signum() > 0) result.put(selectedMethod, value);
        }
        return result;
    }

    private String methodDetailsTitle(MetodoPagamento method) {
        return switch (method) {
            case CARTAO_POS -> "Pagamento via Multicaixa / TPA";
            case DINHEIRO -> "Detalhes do Numerário";
            case TRANSFERENCIA_BANCARIA -> "Transferência Bancária";
            case MOBILE_MONEY -> "Mobile Money";
            case CHEQUE -> "Pagamento por Cheque";
            case MISTO -> "Pagamento Misto";
        };
    }

    private String methodHelp(MetodoPagamento method) {
        return switch (method) {
            case CARTAO_POS -> "Confirme o pagamento no terminal antes de finalizar. Também pode cobrar directamente no TPA.";
            case DINHEIRO -> "Introduza o valor recebido; o troco será calculado quando houver excesso.";
            case TRANSFERENCIA_BANCARIA -> "Confirme a recepção da transferência antes de finalizar.";
            case MOBILE_MONEY -> "Confirme a operação na aplicação ou no comprovativo antes de finalizar.";
            case CHEQUE -> "Registe o valor do cheque recebido.";
            case MISTO -> "";
        };
    }

    private String formatInput(BigDecimal value) {
        return value.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString().replace('.', ',');
    }
}
