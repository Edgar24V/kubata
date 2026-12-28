package ao.allon.kubata.pdvui.view;

import ao.allon.kubata.faturacao.domain.enums.MetodoPagamento;
import ao.allon.kubata.pdvservice.dto.FecharTurnoCommand;
import ao.allon.kubata.pdvservice.dto.ParcelaPagamento;
import ao.allon.kubata.pdvui.ui.component.PdvVirtualKeyboard;
import javafx.event.EventHandler;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.math.BigDecimal;
import java.util.*;

/** Diálogos modais da frente de loja (pagamento, turno, estorno). */
public final class PdvDialogs {

    private PdvDialogs() {}

    public record MovimentoInput(BigDecimal valor, String motivo) {}
    public record ReimpressaoInput(String numero, boolean formatoA4) {}

    private static final String PDV_CSS = "/ao/allon/kubata/pdvui/styles/pdv.css";

    /** Aplica a classe de tema e o stylesheet Kubata a um diálogo. */
    private static <T> Dialog<T> estilizar(Dialog<T> dialog) {
        dialog.getDialogPane().getStyleClass().add("pdv-dialog");
        dialog.setOnShown(e -> {
            var css = PdvDialogs.class.getResource(PDV_CSS);
            if (css != null) {
                dialog.getDialogPane().getScene().getStylesheets().add(css.toExternalForm());
            }
        });
        return dialog;
    }

    /**
     * Diálogo de pagamento misto. Devolve as parcelas por método ou empty se cancelado.
     * O troco é calculado em numerário (DINHEIRO) e apenas informativo —
     * a validação final é feita no servidor.
     */
    public static Optional<List<ParcelaPagamento>> pagamento(BigDecimal total, Window owner) {
        Dialog<List<ParcelaPagamento>> dialog = estilizar(new Dialog<>());
        dialog.setTitle("Receber Pagamento");
        dialog.setHeaderText("Total a pagar: " + fmt(total));

        EnumMap<MetodoPagamento, TextField> campos = new EnumMap<>(MetodoPagamento.class);
        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);
        grid.setPadding(new Insets(15));

        MetodoPagamento[] metodos = {
                MetodoPagamento.DINHEIRO,
                MetodoPagamento.CARTAO_POS,
                MetodoPagamento.TRANSFERENCIA_BANCARIA,
                MetodoPagamento.MOBILE_MONEY,
                MetodoPagamento.CHEQUE
        };
        Label trocoLabel = new Label("Troco: 0,00");
        trocoLabel.setStyle("-fx-font-weight: bold;");

        int row = 0;
        for (MetodoPagamento m : metodos) {
            grid.add(new Label(labelMetodo(m) + ":"), 0, row);
            TextField tf = new TextField();
            tf.setPromptText("0,00");
            tf.setPrefWidth(160);
            tf.setOnKeyReleased(e -> atualizarTroco(total, campos, trocoLabel));
            grid.add(tf, 1, row);
            campos.put(m, tf);
            row++;
        }
        grid.add(trocoLabel, 1, row);

        Button exacto = new Button("Preencher Exacto");
        exacto.setOnAction(e -> {
            BigDecimal soma = soma(campos);
            BigDecimal restante = total.subtract(soma);
            if (restante.signum() > 0) {
                TextField dinheiro = campos.get(MetodoPagamento.DINHEIRO);
                BigDecimal atual = parse(dinheiro.getText());
                dinheiro.setText(fmtPlain(atual.add(restante)));
                atualizarTroco(total, campos, trocoLabel);
            }
        });
        HBox botoes = new HBox(10, exacto);
        botoes.setPadding(new Insets(0, 15, 10, 15));

        VBox content = new VBox(10, grid, botoes);
        dialog.getDialogPane().setContent(content);
        anexarTecladoNumerico(dialog, content, campos.values().toArray(new TextField[0]));
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.getDialogPane().lookupButton(ButtonType.OK).addEventFilter(javafx.event.ActionEvent.ACTION,
                ev -> {
                    if (soma(campos).compareTo(total) < 0) {
                        new Alert(Alert.AlertType.WARNING, "O valor pago é inferior ao total.").showAndWait();
                        ev.consume();
                    }
                });

        dialog.setResultConverter(btn -> {
            if (btn != ButtonType.OK) return null;
            List<ParcelaPagamento> parcelas = new ArrayList<>();
            campos.forEach((m, tf) -> {
                BigDecimal v = parse(tf.getText());
                if (v.signum() > 0) parcelas.add(new ParcelaPagamento(m, v));
            });
            return parcelas.isEmpty() ? null : parcelas;
        });

        if (owner != null) dialog.initOwner(owner);
        return dialog.showAndWait().filter(l -> !l.isEmpty());
    }

    /** Diálogo de abertura de caixa — devolve o saldo inicial. */
    public static Optional<BigDecimal> abrirCaixa(Window owner) {
        return valorEMotivoOpcional("Abertura de Caixa", "Saldo inicial em numerário:", owner)
                .map(MovimentoInput::valor);
    }

    /** Diálogo de sangria/suprimento — devolve valor + motivo. */
    public static Optional<MovimentoInput> movimentoCaixa(String titulo, Window owner) {
        Dialog<MovimentoInput> dialog = estilizar(new Dialog<>());
        dialog.setTitle(titulo);
        dialog.setHeaderText(titulo);

        TextField valor = new TextField();
        valor.setPromptText("0,00");
        TextField motivo = new TextField();
        motivo.setPromptText("Motivo");

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);
        grid.setPadding(new Insets(15));
        grid.add(new Label("Valor:"), 0, 0);
        grid.add(valor, 1, 0);
        grid.add(new Label("Motivo:"), 0, 1);
        grid.add(motivo, 1, 1);

        VBox content = new VBox(10, grid);
        dialog.getDialogPane().setContent(content);
        anexarTecladoNumerico(dialog, content, valor);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.getDialogPane().lookupButton(ButtonType.OK).addEventFilter(javafx.event.ActionEvent.ACTION,
                ev -> {
                    if (parse(valor.getText()).signum() <= 0 || motivo.getText().isBlank()) {
                        new Alert(Alert.AlertType.WARNING, "Informe um valor positivo e o motivo.").showAndWait();
                        ev.consume();
                    }
                });
        dialog.setResultConverter(btn -> btn == ButtonType.OK
                ? new MovimentoInput(parse(valor.getText()), motivo.getText().trim()) : null);
        if (owner != null) dialog.initOwner(owner);
        return dialog.showAndWait();
    }

    private static Optional<MovimentoInput> valorEMotivoOpcional(String titulo, String label, Window owner) {
        Dialog<MovimentoInput> dialog = estilizar(new Dialog<>());
        dialog.setTitle(titulo);
        dialog.setHeaderText(titulo);

        TextField valor = new TextField();
        valor.setPromptText("0,00");
        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);
        grid.setPadding(new Insets(15));
        grid.add(new Label(label), 0, 0);
        grid.add(valor, 1, 0);

        VBox content = new VBox(10, grid);
        dialog.getDialogPane().setContent(content);
        anexarTecladoNumerico(dialog, content, valor);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.getDialogPane().lookupButton(ButtonType.OK).addEventFilter(javafx.event.ActionEvent.ACTION,
                ev -> {
                    if (parse(valor.getText()).signum() < 0) {
                        new Alert(Alert.AlertType.WARNING, "Valor inválido.").showAndWait();
                        ev.consume();
                    }
                });
        dialog.setResultConverter(btn -> btn == ButtonType.OK
                ? new MovimentoInput(parse(valor.getText()), null) : null);
        if (owner != null) dialog.initOwner(owner);
        return dialog.showAndWait();
    }

    /**
     * Fecho cego: o operador conta o dinheiro sem ver os valores esperados.
     * A tolerância e a justificativa são opcionais (obrigatória se divergência > tolerância).
     */
    public static Optional<FecharTurnoCommand> fechoCego(Window owner) {
        Dialog<FecharTurnoCommand> dialog = estilizar(new Dialog<>());
        dialog.setTitle("Fecho de Turno (Contagem Cega)");
        dialog.setHeaderText("Conte o dinheiro físico. Os valores esperados não são apresentados.");

        TextField dinheiro = campoValor("Numerário (AOA)");
        TextField tpa = campoValor("Cartão POS (AOA)");
        TextField transferencia = campoValor("Transferência (AOA)");
        TextField tolerancia = campoValor("Tolerância p/ diferença (AOA)");
        tolerancia.setText("0,00");
        TextField justificativa = new TextField();
        justificativa.setPromptText("Obrigatória se houver diferença relevante");
        TextField observacoes = new TextField();
        observacoes.setPromptText("Observações do turno");

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);
        grid.setPadding(new Insets(15));
        int r = 0;
        grid.add(new Label("Contagem física:"), 0, r);
        grid.add(dinheiro, 1, r++);
        grid.add(tpa, 1, r++);
        grid.add(transferencia, 1, r++);
        grid.add(new Label("Tolerância:"), 0, r);
        grid.add(tolerancia, 1, r++);
        grid.add(new Label("Justificativa:"), 0, r);
        grid.add(justificativa, 1, r++);
        grid.add(new Label("Observações:"), 0, r);
        grid.add(observacoes, 1, r);

        VBox content = new VBox(10, grid);
        content.setPadding(new Insets(5));
        dialog.getDialogPane().setContent(content);
        anexarTecladoNumerico(dialog, content, dinheiro, tpa, transferencia, tolerancia);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        dialog.setResultConverter(btn -> {
            if (btn != ButtonType.OK) return null;
            FecharTurnoCommand cmd = new FecharTurnoCommand();
            cmd.setSaldoContadoDinheiro(parse(dinheiro.getText()));
            cmd.setSaldoContadoTpa(parse(tpa.getText()));
            cmd.setSaldoContadoTransferencia(parse(transferencia.getText()));
            cmd.setTolerancia(parse(tolerancia.getText()));
            cmd.setJustificativa(justificativa.getText().isBlank() ? null : justificativa.getText().trim());
            cmd.setObservacoes(observacoes.getText().isBlank() ? null : observacoes.getText().trim());
            return cmd;
        });
        if (owner != null) dialog.initOwner(owner);
        return dialog.showAndWait();
    }

    /** Diálogo de estorno — devolve {numeroFatura, motivo} ou empty. */
    public static Optional<String[]> estorno(Window owner) {
        Dialog<String[]> dialog = estilizar(new Dialog<>());
        dialog.setTitle("Estornar Venda (Nota de Crédito)");
        dialog.setHeaderText("Emite NC e repõe o stock. Exige caixa aberto.");

        TextField numero = new TextField();
        numero.setPromptText("Número da Fatura-Recibo");
        TextField motivo = new TextField();
        motivo.setPromptText("Motivo do estorno");

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);
        grid.setPadding(new Insets(15));
        grid.add(new Label("Fatura:"), 0, 0);
        grid.add(numero, 1, 0);
        grid.add(new Label("Motivo:"), 0, 1);
        grid.add(motivo, 1, 1);

        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.getDialogPane().lookupButton(ButtonType.OK).addEventFilter(javafx.event.ActionEvent.ACTION,
                ev -> {
                    if (numero.getText().isBlank() || motivo.getText().isBlank()) {
                        new Alert(Alert.AlertType.WARNING, "Informe a fatura e o motivo.").showAndWait();
                        ev.consume();
                    }
                });
        dialog.setResultConverter(btn -> btn == ButtonType.OK
                ? new String[]{numero.getText().trim(), motivo.getText().trim()} : null);
        if (owner != null) dialog.initOwner(owner);
        return dialog.showAndWait();
    }

    /** Diálogo de reimpressão (2ª Via) — número do documento e formato (80mm / A4). */
    public static Optional<ReimpressaoInput> reimpressao2aVia(String numeroSugerido, Window owner) {
        Dialog<ReimpressaoInput> dialog = estilizar(new Dialog<>());
        dialog.setTitle("Reimpressão (2ª Via)");
        dialog.setHeaderText("Reimprimir talão térmico (80mm) ou PDF (A4)");

        TextField numero = new TextField(numeroSugerido != null ? numeroSugerido : "");
        numero.setPromptText("Ex.: FR 2026/1");
        CheckBox formatoA4 = new CheckBox("Gerar PDF A4 em vez de talão térmico 80mm");

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);
        grid.setPadding(new Insets(15));
        grid.add(new Label("Documento:"), 0, 0);
        grid.add(numero, 1, 0);
        grid.add(formatoA4, 1, 1);

        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.getDialogPane().lookupButton(ButtonType.OK).addEventFilter(javafx.event.ActionEvent.ACTION,
                ev -> {
                    if (numero.getText().isBlank()) {
                        new Alert(Alert.AlertType.WARNING, "Informe o número do documento.").showAndWait();
                        ev.consume();
                    }
                });
        dialog.setResultConverter(btn -> btn == ButtonType.OK
                ? new ReimpressaoInput(numero.getText().trim(), formatoA4.isSelected()) : null);
        if (owner != null) dialog.initOwner(owner);
        return dialog.showAndWait();
    }

    // ---------- helpers ----------

    /**
     * Cria e anexa um teclado numérico virtual (estilo calculadora) ao final de
     * {@code container}, pronto para introduzir os {@code camposNumericos}
     * indicados — prático para valores de pagamento, trocos e contagens em
     * postos tácteis sem teclado físico. O teclado segue automaticamente o
     * campo que estiver em foco dentro do diálogo.
     */
    private static void anexarTecladoNumerico(Dialog<?> dialog, VBox container, TextInputControl... camposNumericos) {
        for (TextInputControl campo : camposNumericos) {
            if (!campo.getStyleClass().contains(PdvVirtualKeyboard.NUMERIC_FIELD_STYLE_CLASS)) {
                campo.getStyleClass().add(PdvVirtualKeyboard.NUMERIC_FIELD_STYLE_CLASS);
            }
        }
        PdvVirtualKeyboard teclado = new PdvVirtualKeyboard();
        if (camposNumericos.length > 0) {
            teclado.setTarget(camposNumericos[0]);
        }
        container.getChildren().add(teclado.getNode());

        // O diálogo só tem Scene depois de apresentado — encadeia com o onShown
        // já usado por estilizar() para injectar o stylesheet Kubata.
        EventHandler<DialogEvent> anterior = dialog.getOnShown();
        dialog.setOnShown(e -> {
            if (anterior != null) anterior.handle(e);
            var scene = dialog.getDialogPane().getScene();
            if (scene != null) {
                scene.focusOwnerProperty().addListener((obs, antigo, novo) -> {
                    if (novo instanceof TextInputControl tic) {
                        teclado.setTarget(tic);
                    }
                });
            }
        });
    }

    private static TextField campoValor(String prompt) {
        TextField tf = new TextField();
        tf.setPromptText(prompt);
        tf.setPrefWidth(180);
        return tf;
    }

    static String labelMetodo(MetodoPagamento m) {
        return switch (m) {
            case DINHEIRO -> "Numerário";
            case CARTAO_POS -> "Cartão POS/TPA";
            case TRANSFERENCIA_BANCARIA -> "Transferência";
            case MOBILE_MONEY -> "Mobile Money";
            case CHEQUE -> "Cheque";
            case MISTO -> "Misto";
        };
    }

    private static void atualizarTroco(BigDecimal total, Map<MetodoPagamento, TextField> campos, Label label) {
        BigDecimal pago = soma(campos);
        BigDecimal troco = pago.subtract(total).max(BigDecimal.ZERO);
        label.setText("Troco (numerário): " + fmt(troco));
    }

    private static BigDecimal soma(Map<MetodoPagamento, TextField> campos) {
        return campos.values().stream().map(t -> parse(t.getText())).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    static BigDecimal parse(String s) {
        if (s == null || s.isBlank()) return BigDecimal.ZERO;
        try {
            String limpo = s.trim().replace(" ", "").replace(",", ".");
            return new BigDecimal(limpo);
        } catch (NumberFormatException e) {
            return BigDecimal.ZERO;
        }
    }

    static String fmt(BigDecimal v) {
        return String.format(Locale.forLanguageTag("pt-AO"), "%,.2f", v != null ? v : BigDecimal.ZERO);
    }

    private static String fmtPlain(BigDecimal v) {
        return v.stripTrailingZeros().toPlainString();
    }
}
