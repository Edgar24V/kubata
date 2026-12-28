package ao.allon.kubata.pdvui.ui.component;

import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;

/**
 * Teclado virtual (on-screen) do terminal PDV.
 *
 * <p>Pensado para postos com ecrã táctil (balcões de loja) ou sem teclado físico.
 * Escreve no {@link TextInputControl} que tiver o foco — o campo focado é
 * acompanhado pelo anfitrião (ver {@code PdvFrenteCaixaView}). Pode ser ligado ou
 * desligado tanto pela configuração de sistema ({@code kubata.pdv.teclado-virtual})
 * como em tempo de execução através da barra de acções.</p>
 *
 * <p>Tem dois modos, alternáveis pelo cabeçalho ou automaticamente consoante o
 * campo em foco:</p>
 * <ul>
 *   <li><b>ABC</b> — teclado QWERTY completo, com maiúsculas/minúsculas (Shift),
 *       acentuação portuguesa (ç, ã, õ, á, é, í, ó, ú, â, ê) e navegação do
 *       cursor (◀ ▶);</li>
 *   <li><b>123</b> — teclado numérico no estilo calculadora, prático para
 *       valores, quantidades e trocos, activado automaticamente quando o campo
 *       em foco tem a classe {@link #NUMERIC_FIELD_STYLE_CLASS}.</li>
 * </ul>
 */
public class PdvVirtualKeyboard {

    /** Classe de estilo a aplicar a campos numéricos para activar automaticamente o modo 123. */
    public static final String NUMERIC_FIELD_STYLE_CLASS = "pdv-keyboard-numeric-field";

    private enum Modo { TEXTO, NUMERICO }

    /** Número de meias-unidades de largura usadas pelo layout de texto (teclas de largura variável). */
    private static final int COLUNAS_TEXTO = 20;

    private static final String[] ACENTOS = {"ç", "ã", "õ", "á", "é", "í", "ó", "ú", "â", "ê"};

    private final VBox root = new VBox();
    private final VBox corpo = new VBox();
    private final List<Button> letras = new ArrayList<>();

    private final Button botaoShift;
    private final Button botaoAcentos;
    private final Button botaoModoAbc;
    private final Button botaoModo123;

    private TextInputControl target;
    private boolean shift;
    private boolean mostrarAcentos;
    private Modo modo = Modo.TEXTO;
    private Runnable onClose;

    public PdvVirtualKeyboard() {
        root.getStyleClass().add("pdv-keyboard");
        root.setMaxWidth(Double.MAX_VALUE);

        // ---------- Cabeçalho: título, selector de modo (ABC/123) e fechar ----------
        Label titulo = new Label("Teclado Virtual");
        titulo.getStyleClass().add("pdv-keyboard-title");

        Region spacerCabecalho = new Region();
        HBox.setHgrow(spacerCabecalho, Priority.ALWAYS);

        botaoModoAbc = new Button("ABC");
        botaoModoAbc.getStyleClass().addAll("pdv-seg-toggle", "pdv-seg-toggle-left");
        botaoModoAbc.setFocusTraversable(false);
        botaoModoAbc.setTooltip(new Tooltip("Letras e símbolos"));
        botaoModoAbc.setOnAction(e -> selecionarModo(Modo.TEXTO));

        botaoModo123 = new Button("123");
        botaoModo123.getStyleClass().addAll("pdv-seg-toggle", "pdv-seg-toggle-right");
        botaoModo123.setFocusTraversable(false);
        botaoModo123.setTooltip(new Tooltip("Teclado numérico"));
        botaoModo123.setOnAction(e -> selecionarModo(Modo.NUMERICO));

        HBox segmento = new HBox(botaoModoAbc, botaoModo123);
        segmento.getStyleClass().add("pdv-seg-group");

        Button botaoFechar = new Button("\u2715");
        botaoFechar.getStyleClass().add("pdv-keyboard-close");
        botaoFechar.setFocusTraversable(false);
        botaoFechar.setTooltip(new Tooltip("Ocultar teclado virtual"));
        botaoFechar.setOnAction(e -> {
            if (onClose != null) onClose.run();
        });

        HBox cabecalho = new HBox(10, titulo, spacerCabecalho, segmento, botaoFechar);
        cabecalho.getStyleClass().add("pdv-keyboard-header");
        cabecalho.setAlignment(Pos.CENTER_LEFT);
        cabecalho.setPadding(new Insets(6, 12, 6, 14));

        // Teclas persistentes entre reconstruções de layout (preservam o estado visual).
        botaoShift = tecla("\u21E7", "pdv-key-fn", this::alternarShift);
        botaoShift.setTooltip(new Tooltip("Maiúsculas (Shift)"));
        botaoAcentos = tecla("áçã", "pdv-key-fn", this::alternarAcentos);
        botaoAcentos.setTooltip(new Tooltip("Mostrar/ocultar acentuação portuguesa"));

        corpo.setPadding(new Insets(8, 12, 10, 12));
        corpo.setAlignment(Pos.CENTER);
        corpo.setSpacing(6);

        root.getChildren().addAll(cabecalho, corpo);
        selecionarModo(Modo.TEXTO);
    }

    /** Nó JavaFX a colocar na interface. */
    public Node getNode() {
        return root;
    }

    /**
     * Define o campo de texto que recebe a digitação do teclado virtual.
     * Muda automaticamente para o modo numérico (123) quando o campo tiver a
     * classe {@link #NUMERIC_FIELD_STYLE_CLASS}, ou para o modo de texto (ABC)
     * caso contrário.
     */
    public void setTarget(TextInputControl target) {
        this.target = target;
        if (target != null) {
            Modo detectado = target.getStyleClass().contains(NUMERIC_FIELD_STYLE_CLASS)
                    ? Modo.NUMERICO : Modo.TEXTO;
            if (detectado != modo) {
                selecionarModo(detectado);
            }
        }
    }

    public TextInputControl getTarget() {
        return target;
    }

    /** Chamado quando o utilizador prime o botão de fechar no cabeçalho do teclado. */
    public void setOnClose(Runnable onClose) {
        this.onClose = onClose;
    }

    // ---------- Construção dos layouts ----------

    private void selecionarModo(Modo novoModo) {
        modo = novoModo;
        botaoModoAbc.getStyleClass().remove("pdv-seg-toggle-active");
        botaoModo123.getStyleClass().remove("pdv-seg-toggle-active");
        if (modo == Modo.TEXTO) {
            botaoModoAbc.getStyleClass().add("pdv-seg-toggle-active");
        } else {
            botaoModo123.getStyleClass().add("pdv-seg-toggle-active");
        }
        corpo.getChildren().setAll(modo == Modo.TEXTO ? construirTexto() : construirNumerico());
    }

    /** Teclado QWERTY completo: dígitos, letras (com Shift), acentos opcionais e navegação. */
    private Node construirTexto() {
        letras.clear();
        GridPane grid = new GridPane();
        grid.getStyleClass().add("pdv-keyboard-grid");
        grid.setHgap(6);
        grid.setVgap(6);
        for (int i = 0; i < COLUNAS_TEXTO; i++) {
            ColumnConstraints cc = new ColumnConstraints();
            cc.setPercentWidth(100.0 / COLUNAS_TEXTO);
            grid.getColumnConstraints().add(cc);
        }

        int row = 0;
        // Linha 0: dígitos
        int col = 0;
        for (String d : "1234567890".split("")) {
            if (d.isBlank()) continue;
            grid.add(tecla(d, null, () -> inserirTexto(d)), col, row, 2, 1);
            col += 2;
        }

        // Linha 1: QWERTYUIOP
        row++;
        col = 0;
        for (String l : "QWERTYUIOP".split("")) {
            grid.add(teclaLetra(l.toLowerCase()), col, row, 2, 1);
            col += 2;
        }

        // Linha 2: ASDFGHJKL (com meia-tecla de recuo a cada lado)
        row++;
        grid.add(espacador(), 0, row, 1, 1);
        col = 1;
        for (String l : "ASDFGHJKL".split("")) {
            grid.add(teclaLetra(l.toLowerCase()), col, row, 2, 1);
            col += 2;
        }
        grid.add(espacador(), COLUNAS_TEXTO - 1, row, 1, 1);

        // Linha 3: Shift + ZXCVBNM + Backspace
        row++;
        grid.add(botaoShift, 0, row, 3, 1);
        col = 3;
        for (String l : "ZXCVBNM".split("")) {
            grid.add(teclaLetra(l.toLowerCase()), col, row, 2, 1);
            col += 2;
        }
        grid.add(tecla("\u232B", "pdv-key-fn", this::apagar), COLUNAS_TEXTO - 3, row, 3, 1);

        // Linha 4 (opcional): acentuação portuguesa, mostrada/ocultada pelo botão "áçã"
        row++;
        if (mostrarAcentos) {
            col = 0;
            for (String a : ACENTOS) {
                grid.add(teclaLetra(a), col, row, 2, 1);
                col += 2;
            }
            row++;
        }

        // Linha final: acentos (toggle) + vírgula + espaço + ponto + navegação + Enter
        grid.add(botaoAcentos, 0, row, 2, 1);
        grid.add(tecla(",", null, () -> inserirTexto(",")), 2, row, 2, 1);
        Button espaco = tecla("Espaço", "pdv-key-space", () -> inserirTexto(" "));
        grid.add(espaco, 4, row, 6, 1);
        grid.add(tecla(".", null, () -> inserirTexto(".")), 10, row, 2, 1);
        Button esquerda = tecla("\u25C0", "pdv-key-fn", () -> moverCursor(-1));
        esquerda.setTooltip(new Tooltip("Mover cursor para a esquerda"));
        grid.add(esquerda, 12, row, 2, 1);
        Button direita = tecla("\u25B6", "pdv-key-fn", () -> moverCursor(1));
        direita.setTooltip(new Tooltip("Mover cursor para a direita"));
        grid.add(direita, 14, row, 2, 1);
        grid.add(tecla("Enter", "pdv-key-accent", this::confirmar), 16, row, 4, 1);

        return grid;
    }

    /** Teclado numérico no estilo calculadora — prático para valores, trocos e quantidades. */
    private Node construirNumerico() {
        GridPane grid = new GridPane();
        grid.getStyleClass().addAll("pdv-keyboard-grid", "pdv-keyboard-grid-numeric");
        grid.setHgap(8);
        grid.setVgap(8);
        for (int i = 0; i < 4; i++) {
            ColumnConstraints cc = new ColumnConstraints();
            cc.setPercentWidth(25);
            grid.getColumnConstraints().add(cc);
        }

        grid.add(teclaNumerica("7"), 0, 0);
        grid.add(teclaNumerica("8"), 1, 0);
        grid.add(teclaNumerica("9"), 2, 0);
        Button backspace = tecla("\u232B", "pdv-key-fn", this::apagar);
        backspace.setTooltip(new Tooltip("Apagar"));
        grid.add(backspace, 3, 0);

        grid.add(teclaNumerica("4"), 0, 1);
        grid.add(teclaNumerica("5"), 1, 1);
        grid.add(teclaNumerica("6"), 2, 1);
        Button limpar = tecla("C", "pdv-key-fn", this::limpar);
        limpar.setTooltip(new Tooltip("Limpar campo"));
        grid.add(limpar, 3, 1);

        grid.add(teclaNumerica("1"), 0, 2);
        grid.add(teclaNumerica("2"), 1, 2);
        grid.add(teclaNumerica("3"), 2, 2);
        grid.add(tecla(",", "pdv-key-fn", () -> inserirTexto(",")), 3, 2);

        grid.add(teclaNumerica("0"), 0, 3, 2, 1);
        grid.add(tecla("Enter", "pdv-key-accent", this::confirmar), 2, 3, 2, 1);

        for (Node n : grid.getChildren()) {
            if (n instanceof Button b) {
                b.setPrefHeight(56);
            }
        }
        return grid;
    }

    /** Nó JavaFX a colocar na interface. */
    private Button teclaNumerica(String digito) {
        return tecla(digito, "pdv-key-numeric", () -> inserirTexto(digito));
    }

    private Button teclaLetra(String baseMinuscula) {
        String inicial = shift ? baseMinuscula.toUpperCase() : baseMinuscula;
        Button b = tecla(inicial, null, null);
        letras.add(b);
        b.setOnAction(e -> inserirTexto(shift ? baseMinuscula.toUpperCase() : baseMinuscula));
        return b;
    }

    private Button tecla(String texto, String estiloExtra, Runnable acao) {
        Button b = new Button(texto);
        b.setFocusTraversable(false);
        b.setMaxWidth(Double.MAX_VALUE);
        b.setPrefHeight(36);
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
        if (shift) {
            if (!botaoShift.getStyleClass().contains("pdv-key-active")) {
                botaoShift.getStyleClass().add("pdv-key-active");
            }
        } else {
            botaoShift.getStyleClass().remove("pdv-key-active");
        }
        for (Button b : letras) {
            String atual = b.getText();
            if (atual == null || atual.isBlank()) continue;
            b.setText(shift ? atual.toUpperCase() : atual.toLowerCase());
        }
    }

    private void alternarAcentos() {
        mostrarAcentos = !mostrarAcentos;
        if (mostrarAcentos) {
            if (!botaoAcentos.getStyleClass().contains("pdv-key-active")) {
                botaoAcentos.getStyleClass().add("pdv-key-active");
            }
        } else {
            botaoAcentos.getStyleClass().remove("pdv-key-active");
        }
        // Reconstrói para incluir/retirar a linha de acentuação.
        corpo.getChildren().setAll(construirTexto());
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

    /** Move o cursor de texto sem alterar o conteúdo (navegação ◀ ▶). */
    private void moverCursor(int delta) {
        if (target == null) return;
        target.requestFocus();
        int pos = target.getCaretPosition();
        int novaPos = Math.max(0, Math.min(target.getLength(), pos + delta));
        target.positionCaret(novaPos);
    }

    /** Reproduz o Enter do teclado físico (dispara a acção do campo — ex.: adicionar artigo). */
    private void confirmar() {
        if (target == null) return;
        target.requestFocus();
        target.fireEvent(new ActionEvent());
    }
}
