package ao.allon.kubata.pdvui.ui.component;

import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

import java.util.ArrayList;
import java.util.List;

/**
 * Teclado virtual (on-screen) do terminal PDV.
 *
 * <p>Pensado para postos com ecrã táctil (digitais de loja) ou sem teclado físico.
 * Escreve no {@link TextInputControl} que tiver o foco — o campo focado é
 * acompanhado pelo anfitrião (ver {@code PdvFrenteCaixaView}). Pode ser ligado ou
 * desligado tanto pela configuração de sistema ({@code kubata.pdv.teclado-virtual})
 * como em tempo de execução através da barra de acções.</p>
 */
public class PdvVirtualKeyboard {

    /** Número de meias-unidades de largura usadas pelo layout (permite teclas de largura variável). */
    private static final int COLUNAS = 20;

    private final GridPane root = new GridPane();
    private final List<Button> letras = new ArrayList<>();

    private TextInputControl target;
    private boolean shift;

    public PdvVirtualKeyboard() {
        root.getStyleClass().add("pdv-keyboard");
        root.setHgap(6);
        root.setVgap(6);
        root.setPadding(new Insets(10, 12, 10, 12));
        root.setAlignment(Pos.CENTER);

        for (int i = 0; i < COLUNAS; i++) {
            ColumnConstraints cc = new ColumnConstraints();
            cc.setPercentWidth(100.0 / COLUNAS);
            root.getColumnConstraints().add(cc);
        }

        int row = 0;
        // Linha 0: dígitos
        int col = 0;
        for (String d : "1234567890".split("")) {
            if (d.isBlank()) continue;
            root.add(tecla(d, null, () -> inserirTexto(d)), col, row, 2, 1);
            col += 2;
        }

        // Linha 1: QWERTYUIOP
        row++;
        col = 0;
        for (String l : "QWERTYUIOP".split("")) {
            root.add(teclaLetra(l), col, row, 2, 1);
            col += 2;
        }

        // Linha 2: ASDFGHJKL (com meia-tecla de recuo a cada lado)
        row++;
        root.add(espacador(), 0, row, 1, 1);
        col = 1;
        for (String l : "ASDFGHJKL".split("")) {
            root.add(teclaLetra(l), col, row, 2, 1);
            col += 2;
        }
        root.add(espacador(), COLUNAS - 1, row, 1, 1);

        // Linha 3: Shift + ZXCVBNM + Backspace
        row++;
        Button shiftBtn = tecla("Shift", "pdv-key-fn", this::alternarShift);
        root.add(shiftBtn, 0, row, 3, 1);
        col = 3;
        for (String l : "ZXCVBNM".split("")) {
            root.add(teclaLetra(l), col, row, 2, 1);
            col += 2;
        }
        root.add(tecla("\u232B", "pdv-key-fn", this::apagar), COLUNAS - 3, row, 3, 1);

        // Linha 4: Limpar + vírgula + espaço + ponto + Enter
        row++;
        root.add(tecla("C", "pdv-key-fn", this::limpar), 0, row, 3, 1);
        root.add(tecla(",", null, () -> inserirTexto(",")), 3, row, 2, 1);
        Button espaco = tecla("Espaço", "pdv-key-space", () -> inserirTexto(" "));
        root.add(espaco, 5, row, 9, 1);
        root.add(tecla(".", null, () -> inserirTexto(".")), 14, row, 2, 1);
        root.add(tecla("Enter", "pdv-key-accent", this::confirmar), 16, row, 4, 1);
    }

    /** Nó JavaFX a colocar na interface. */
    public Node getNode() {
        return root;
    }

    /** Define o campo de texto que recebe a digitação do teclado virtual. */
    public void setTarget(TextInputControl target) {
        this.target = target;
    }

    public TextInputControl getTarget() {
        return target;
    }

    private Button teclaLetra(String base) {
        Button b = tecla(base, null, null);
        letras.add(b);
        b.setOnAction(e -> inserirTexto(shift ? base : base.toLowerCase()));
        return b;
    }

    private Button tecla(String texto, String estiloExtra, Runnable acao) {
        Button b = new Button(texto);
        b.setFocusTraversable(false);
        b.setMaxWidth(Double.MAX_VALUE);
        b.setPrefHeight(44);
        b.getStyleClass().add("pdv-key");
        if (estiloExtra != null) {
            b.getStyleClass().add(estiloExtra);
        }
        if (acao != null) {
            b.setOnAction(e -> acao.run());
        }
        return b;
    }

    private Region espacador() {
        Region r = new Region();
        r.setMinWidth(Region.USE_PREF_SIZE);
        return r;
    }

    private void alternarShift() {
        shift = !shift;
        for (Button b : letras) {
            String base = b.getText();
            if (base == null || base.isBlank()) continue;
            b.setText(shift ? base.toUpperCase() : base.toLowerCase());
        }
    }

    private void inserirTexto(String s) {
        if (target == null) return;
        target.requestFocus();
        int start = Math.min(target.getAnchor(), target.getCaretPosition());
        int end = Math.max(target.getAnchor(), target.getCaretPosition());
        if (start != end) {
            target.replaceText(start, end, s);
        } else {
            target.insertText(target.getCaretPosition(), s);
        }
    }

    private void apagar() {
        if (target == null) return;
        target.requestFocus();
        int start = Math.min(target.getAnchor(), target.getCaretPosition());
        int end = Math.max(target.getAnchor(), target.getCaretPosition());
        if (start != end) {
            target.deleteText(start, end);
            return;
        }
        int pos = target.getCaretPosition();
        if (pos > 0) {
            target.deleteText(pos - 1, pos);
        }
    }

    private void limpar() {
        if (target == null) return;
        target.requestFocus();
        target.clear();
    }

    /** Reproduz o Enter do teclado físico (dispara a acção do campo — ex.: adicionar artigo). */
    private void confirmar() {
        if (target == null) return;
        target.requestFocus();
        target.fireEvent(new ActionEvent());
    }
}
