package ao.allon.kubata.faturacao.ui.util;

import ao.allon.kubata.faturacao.ui.modal.ModalManager;
import ao.allon.kubata.faturacao.ui.modal.ModalService;
import atlantafx.base.theme.Styles;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.*;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;

public final class AlertUtils {

    private static final AtomicReference<ModalService> MODAL_SERVICE = new AtomicReference<>();
    private static final AtomicReference<ModalManager> MODAL_MANAGER = new AtomicReference<>();

    private AlertUtils() {
        throw new UnsupportedOperationException("Utility class");
    }
    public static void initialize(ModalManager modalManager) {
        MODAL_MANAGER.set(modalManager);
    }

    public static void initialize(ModalService modalService) {
        MODAL_SERVICE.set(modalService);
    }

    public static ModalManager getModalManager() {
        return MODAL_MANAGER.get();
    }

    private static ModalManager modalManagerOrNull() {
        return MODAL_MANAGER.get();
    }

    private static ModalService getModalServiceOrThrow() {
        ModalService ms = MODAL_SERVICE.get();
        if (ms == null) {
            throw new IllegalStateException("AlertUtils não foi inicializado. Chame AlertUtils.initialize(modalService) na inicialização da UI.");
        }
        return ms;
    }

    private static Node buildMessageContent(FontIcon icon, String header, String message, Node extra) {
        VBox root = new VBox(12);
        root.setPadding(new Insets(5, 0, 0, 0));

        HBox top = new HBox(10);
        top.setAlignment(Pos.TOP_LEFT);
        if (icon != null) {
            icon.setIconSize(22);
            top.getChildren().add(icon);
        }

        VBox texts = new VBox(6);
        if (header != null && !header.isBlank()) {
            Label lblHeader = new Label(header);
            lblHeader.getStyleClass().addAll(Styles.TITLE_4);
            lblHeader.setWrapText(true);
            texts.getChildren().add(lblHeader);
        }

        if (message != null && !message.isBlank()) {
            Label lblMsg = new Label(message);
            lblMsg.getStyleClass().addAll(Styles.TEXT_MUTED);
            lblMsg.setWrapText(true);
            texts.getChildren().add(lblMsg);
        }

        top.getChildren().add(texts);
        root.getChildren().add(top);

        if (extra != null) {
            root.getChildren().add(extra);
        }
        return root;
    }

    private static FontIcon icon(Feather feather, String styleClass) {
        FontIcon ic = new FontIcon(feather);
        if (styleClass != null && !styleClass.isBlank()) {
            ic.getStyleClass().add(styleClass);
        }
        return ic;
    }

    public static void showSuccess(String title, String message) {
        Platform.runLater(() -> {
            ModalManager mm = modalManagerOrNull();
            if (mm != null) {
                mm.success(title, message);
                return;
            }
            getModalServiceOrThrow().create()
                    .title(title)
                    .content(buildMessageContent(icon(Feather.CHECK_CIRCLE, Styles.SUCCESS), null, message, null))
                    .autoSize()
                    .withCloseButton()
                    .buildAndShow();
        });
    }

    public static void showError(String title, String message) {
        if (isPermissionMessage(title, message)) {
            showPermissionDenied(title, message);
            return;
        }
        Platform.runLater(() -> {
            ModalManager mm = modalManagerOrNull();
            if (mm != null) {
                mm.showErrorModal(title, message);
                return;
            }
            getModalServiceOrThrow().create()
                    .title(title)
                    .content(buildMessageContent(icon(Feather.X_CIRCLE, Styles.DANGER), "Erro Encontrado", message, null))
                    .autoSize()
                    .withCloseButton()
                    .buildAndShow();
        });
    }

    public static void showWarning(String title, String message) {
        if (isPermissionMessage(title, message)) {
            showPermissionDenied(title, message);
            return;
        }
        Platform.runLater(() -> {
            ModalManager mm = modalManagerOrNull();
            if (mm != null) {
                mm.warning(title, message);
                return;
            }
            getModalServiceOrThrow().create()
                    .title(title)
                    .content(buildMessageContent(icon(Feather.ALERT_TRIANGLE, Styles.WARNING), "Atenção", message, null))
                    .autoSize()
                    .withCloseButton()
                    .buildAndShow();
        });
    }

    private static boolean isPermissionMessage(String title, String message) {
        String t = title == null ? "" : title.toLowerCase(java.util.Locale.ROOT);
        String m = message == null ? "" : message.toLowerCase(java.util.Locale.ROOT);
        return t.contains("acesso negado")
                || t.contains("sem permissão")
                || t.contains("sem permissao")
                || m.contains("não tem permissão")
                || m.contains("nao tem permissao")
                || m.contains("não está licenciado");
    }

    /**
     * Abre um modal estruturado explicando o porquê da recusa de permissão
     * e os passos exactos para resolver no Kubata Administrator.
     */
    public static void showPermissionDenied(String title, String message) {
        Platform.runLater(() -> {
            String raw = (message == null || message.isBlank())
                    ? "A sua conta não possui permissão para executar esta operação."
                    : message.trim();

            String reason;
            String resolution;
            String[] parts = raw.split("\\R\\R+", 2);
            if (parts.length == 2 && parts[1].toLowerCase(java.util.Locale.ROOT).contains("como resolver")) {
                reason = parts[0].trim();
                resolution = parts[1].replaceFirst("(?i)^como resolver:?\\s*", "").trim();
            } else {
                reason = raw;
                resolution = "1. Abra o Kubata Administrator.\n"
                        + "2. Verifique em Segurança → Licenças se a edição activa inclui este módulo.\n"
                        + "3. Verifique em Segurança → Perfis / Utilizadores se a sua conta tem a permissão necessária.\n"
                        + "4. Volte a iniciar sessão para aplicar as alterações.";
            }

            VBox whyBox = new VBox(4);
            whyBox.setPadding(new Insets(10, 12, 10, 12));
            whyBox.setStyle("-fx-background-color: #FEF2F2; -fx-border-color: #FECACA; -fx-border-radius: 6; -fx-background-radius: 6;");
            Label whyTitle = new Label("Porquê isto aconteceu?");
            whyTitle.setStyle("-fx-font-weight: bold; -fx-font-size: 12.5px; -fx-text-fill: #991B1B;");
            Label whyText = new Label(reason);
            whyText.setWrapText(true);
            whyText.setStyle("-fx-font-size: 12.5px; -fx-text-fill: #374151;");
            whyBox.getChildren().addAll(whyTitle, whyText);

            VBox howBox = new VBox(4);
            howBox.setPadding(new Insets(10, 12, 10, 12));
            howBox.setStyle("-fx-background-color: #F0FDF4; -fx-border-color: #BBF7D0; -fx-border-radius: 6; -fx-background-radius: 6;");
            Label howTitle = new Label("Como resolver");
            howTitle.setStyle("-fx-font-weight: bold; -fx-font-size: 12.5px; -fx-text-fill: #166534;");
            Label howText = new Label(resolution);
            howText.setWrapText(true);
            howText.setStyle("-fx-font-size: 12.5px; -fx-text-fill: #374151;");
            howBox.getChildren().addAll(howTitle, howText);

            VBox body = new VBox(12, whyBox, howBox);
            body.setPadding(new Insets(4, 0, 2, 0));

            String modalTitle = (title == null || title.isBlank()) ? "Permissão necessária" : title;

            ModalManager mm = modalManagerOrNull();
            if (mm != null) {
                mm.showModal(
                        body,
                        new ModalManager.ModalConfig()
                                .title(modalTitle)
                                .icon(Feather.SHIELD_OFF)
                                .tone(ModalManager.ModalTone.WARNING)
                                .size(540, 320)
                                .minSize(440, 260)
                                .singleButton("Entendido")
                );
                return;
            }
            getModalServiceOrThrow().create()
                    .title(modalTitle)
                    .content(buildMessageContent(icon(Feather.SHIELD_OFF, Styles.WARNING), "Acesso restringido", null, body))
                    .autoSize()
                    .withCloseButton()
                    .buildAndShow();
        });
    }

    /** Versão assíncrona baseada em callback (sem deadlock na thread JavaFX). */
    public static void showConfirm(String title, String message, Runnable onConfirm) {
        Platform.runLater(() -> {
            ModalManager mm = modalManagerOrNull();
            if (mm != null) {
                mm.showConfirm(title, message, onConfirm);
                return;
            }
            getModalServiceOrThrow().create()
                    .title(title)
                    .content(buildMessageContent(icon(Feather.HELP_CIRCLE, Styles.ACCENT), "Confirmação", message, null))
                    .autoSize()
                    .withCustomButton("Sim", onConfirm != null ? onConfirm : () -> {}, Styles.SUCCESS)
                    .withCancelButton("Não", () -> {})
                    .buildAndShow();
        });
    }

    public static boolean showConfirmation(String title, String message) {
        AtomicReference<Boolean> ref = new AtomicReference<>(false);
        CountDownLatch latch = new CountDownLatch(1);

        Platform.runLater(() -> getModalServiceOrThrow().create()
                .title(title)
                .content(buildMessageContent(icon(Feather.HELP_CIRCLE, Styles.ACCENT), "Confirmação", message, null))
                .autoSize()
                .withCustomButton("Sim", () -> {
                    ref.set(true);
                    latch.countDown();
                }, Styles.SUCCESS)
                .withCancelButton("Não", latch::countDown)
                .buildAndShow());

        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        return Boolean.TRUE.equals(ref.get());
    }

    public static void showInfoAlert(String title, String message) {
        Platform.runLater(() -> {
            ModalManager mm = modalManagerOrNull();
            if (mm != null) {
                mm.info(title, message);
                return;
            }
            showSuccess(title, message);
        });
    }

    public static void showErrorAlert(String title, String message) {
        showError(title, message);
    }

    public static void showSuccessNotification(String message) {
        showSuccess("Sucesso", message);
    }

    public static boolean showConfirmationAlert(String title, String message) {
        return showConfirmation(title, message);
    }

    public static void showWarningAlert(String title, String message) {
        showWarning(title, message);
    }

    public static void showExceptionAlert(String title, String header, Exception ex) {
        showException(title, header, ex);
    }

    public static void showExceptionAlert(String title, String header, Throwable ex) {
        if (ex instanceof Exception) {
            showException(title, header, (Exception) ex);
        } else {
            showException(title, header, new Exception(ex));
        }
    }

    /**
     * Verifica se a exceção (ou alguma causa encadeada) é um erro de impressora.
     */
    public static boolean isPrinterAccessDenied(Throwable ex) {
        Throwable cur = ex;
        while (cur != null) {
            String msg = cur.getMessage() == null ? "" : cur.getMessage().toLowerCase(java.util.Locale.ROOT);
            boolean isPrinter = cur instanceof java.awt.print.PrinterException
                    || cur.getClass().getSimpleName().toLowerCase(java.util.Locale.ROOT).contains("printer");
            if (isPrinter && (msg.contains("acesso negado") || msg.contains("access denied"))) {
                return true;
            }
            cur = cur.getCause();
        }
        return false;
    }

    /**
     * Abre um modal explicativo amigável para erros de impressora (especialmente
     * {@code PrinterException: Acesso negado}) com as causas mais prováveis e os
     * passos exactos para resolver no Windows / PDV.
     */
    public static void showPrinterErrorModal(String title, String printerName, Throwable error) {
        Platform.runLater(() -> {
            boolean accessDenied = isPrinterAccessDenied(error);
            String printerLabel = (printerName == null || printerName.isBlank())
                    ? "Impressora predefinida do Windows"
                    : printerName;

            String causeText = accessDenied
                    ? "O Windows recusou o acesso à impressora \"" + printerLabel + "\" ao iniciar o trabalho de impressão (Acesso negado).\n\n"
                    + "Isto não é um erro na fatura — o documento foi gravado normalmente."
                    : "Não foi possível enviar o documento para a impressora \"" + printerLabel + "\".\n\n"
                    + (error != null && error.getMessage() != null ? error.getMessage() : "Erro de impressão desconhecido.");

            String stepsText = accessDenied
                    ? "1. Impressora virtual: No Windows (Definições → Impressoras e scanners), confirme se a impressora predefinida não é 'Microsoft Print to PDF', 'OneNote' ou 'XPS'. A impressão silenciosa do PDV exige uma impressora física/térmica.\n\n"
                    + "2. Permissões: Abra Propriedades da impressora → separador Segurança e garanta que o utilizador atual tem a permissão 'Imprimir' marcada como Permitir.\n\n"
                    + "3. Reiniciar o Spooler: Abra o PowerShell/CMD como Administrador e execute:\n"
                    + "   net stop spooler\n"
                    + "   del /Q /F %systemroot%\\System32\\spool\\PRINTERS\\*\n"
                    + "   net start spooler\n\n"
                    + "4. Alternativa imediata: Ative a opção de pré-visualização no PDV para abrir o talão no ecrã e imprimir manualmente."
                    : "1. Verifique se a impressora está ligada, com papel e online.\n"
                    + "2. Confirme se a impressora correta está selecionada nas definições do PDV.\n"
                    + "3. Faça uma página de teste nas Definições de Impressoras do Windows.\n"
                    + "4. Se necessário, ative a pré-visualização no PDV para imprimir manualmente.";

            VBox whyBox = new VBox(5);
            whyBox.setPadding(new Insets(10, 12, 10, 12));
            whyBox.setStyle("-fx-background-color: #FEF2F2; -fx-border-color: #FECACA; -fx-border-radius: 6; -fx-background-radius: 6;");
            Label whyTitle = new Label(accessDenied ? "O que aconteceu? (Acesso negado pela impressora)" : "O que aconteceu?");
            whyTitle.setStyle("-fx-font-weight: bold; -fx-font-size: 12.5px; -fx-text-fill: #991B1B;");
            Label whyText = new Label(causeText);
            whyText.setWrapText(true);
            whyText.setStyle("-fx-font-size: 12.5px; -fx-text-fill: #374151;");
            whyBox.getChildren().addAll(whyTitle, whyText);

            VBox howBox = new VBox(5);
            howBox.setPadding(new Insets(10, 12, 10, 12));
            howBox.setStyle("-fx-background-color: #F0FDF4; -fx-border-color: #BBF7D0; -fx-border-radius: 6; -fx-background-radius: 6;");
            Label howTitle = new Label("Como resolver");
            howTitle.setStyle("-fx-font-weight: bold; -fx-font-size: 12.5px; -fx-text-fill: #166534;");
            Label howText = new Label(stepsText);
            howText.setWrapText(true);
            howText.setStyle("-fx-font-size: 12px; -fx-text-fill: #374151;");
            howBox.getChildren().addAll(howTitle, howText);

            StringWriter sw = new StringWriter();
            if (error != null) {
                error.printStackTrace(new PrintWriter(sw));
            }
            String details = sw.toString();

            Button btnCopy = new Button("Copiar detalhes técnicos", IconUtils.icon(Feather.COPY, IconUtils.SIZE_SMALL));
            btnCopy.getStyleClass().addAll(Styles.BUTTON_OUTLINED);
            btnCopy.setOnAction(e -> {
                ClipboardContent content = new ClipboardContent();
                content.putString(details);
                Clipboard.getSystemClipboard().setContent(content);
                btnCopy.setText("Copiado!");
            });

            VBox body = new VBox(12, whyBox, howBox);
            if (!details.isBlank()) {
                body.getChildren().add(btnCopy);
            }
            body.setPadding(new Insets(4, 0, 2, 0));

            String modalTitle = (title == null || title.isBlank())
                    ? (accessDenied ? "Impressora: Acesso negado" : "Erro de impressão")
                    : title;

            ModalManager mm = modalManagerOrNull();
            if (mm != null) {
                mm.showModal(
                        body,
                        new ModalManager.ModalConfig()
                                .title(modalTitle)
                                .icon(Feather.PRINTER)
                                .tone(ModalManager.ModalTone.WARNING)
                                .size(600, 440)
                                .minSize(480, 320)
                                .scrollable(true)
                                .singleButton("Entendido")
                );
                return;
            }
            getModalServiceOrThrow().create()
                    .title(modalTitle)
                    .content(buildMessageContent(icon(Feather.PRINTER, Styles.WARNING),
                            accessDenied ? "Acesso negado à impressora" : "Erro de impressão", null, body))
                    .dynamicSize()
                    .withCloseButton()
                    .buildAndShow();
        });
    }

    public static void showException(String title, String header, Exception ex) {
        Platform.runLater(() -> {
            StringWriter sw = new StringWriter();
            PrintWriter pw = new PrintWriter(sw);
            ex.printStackTrace(pw);
            String exceptionText = sw.toString();

            TextArea ta = new TextArea(exceptionText);
            ta.setEditable(false);
            ta.setWrapText(false);

            ScrollPane sp = new ScrollPane(ta);
            sp.setFitToWidth(true);
            sp.setFitToHeight(true);
            sp.setPrefViewportHeight(260);
            sp.setPrefViewportWidth(720);

            Button btnCopy = new Button("Copiar Erro", IconUtils.icon(Feather.COPY, IconUtils.SIZE_SMALL));
            btnCopy.getStyleClass().addAll(Styles.BUTTON_OUTLINED);
            btnCopy.setOnAction(e -> {
                Clipboard clipboard = Clipboard.getSystemClipboard();
                ClipboardContent content = new ClipboardContent();
                content.putString(exceptionText);
                clipboard.setContent(content);
                btnCopy.setText("Copiado!");
            });

            VBox extra = new VBox(10, new Label("Detalhes do erro:"), sp, btnCopy);
            extra.setPadding(new Insets(10, 0, 0, 0));

            ModalManager mm = modalManagerOrNull();
            if (mm != null) {
                mm.showModal(
                        buildMessageContent(icon(Feather.X_CIRCLE, Styles.DANGER), header, "Ocorreu um erro inesperado.", extra),
                        new ModalManager.ModalConfig()
                                .title(title)
                                .icon(Feather.X_CIRCLE)
                                .tone(ModalManager.ModalTone.DANGER)
                                .size(760, 480)
                                .singleButton("Fechar")
                );
                return;
            }

            getModalServiceOrThrow().create()
                    .title(title)
                    .content(buildMessageContent(icon(Feather.X_CIRCLE, Styles.DANGER), header, "Ocorreu um erro inesperado.", extra))
                    .dynamicSize()
                    .withCloseButton()
                    .buildAndShow();
        });
    }

    /** Mostra um diálogo informativo modal e encerra a aplicação quando o utilizador fechar. */
    public static void showModalMessageAndExit(String header, String message) {
        Platform.runLater(() -> {
            Runnable exitAction = () -> {
                Platform.exit();
                System.exit(0);
            };
            ModalManager mm = modalManagerOrNull();
            if (mm != null) {
                mm.showModal(
                        buildMessageContent(icon(Feather.CHECK_CIRCLE, Styles.SUCCESS), header, message, null),
                        new ModalManager.ModalConfig()
                                .title("Sucesso")
                                .icon(Feather.CHECK_CIRCLE)
                                .tone(ModalManager.ModalTone.SUCCESS)
                                .autoSize()
                                .closeOnEscape(false)
                                .closeOnOverlayClick(false)
                                .singleButton("Fechar e reiniciar")
                                .onConfirm(exitAction)
                );
                return;
            }
            getModalServiceOrThrow().create()
                    .title("Sucesso")
                    .content(buildMessageContent(icon(Feather.CHECK_CIRCLE, Styles.SUCCESS), header, message, null))
                    .autoSize()
                    .withCustomButton("Fechar e reiniciar", exitAction, Styles.SUCCESS)
                    .buildAndShow();
        });
    }

    /** Abre um conteúdo arbitrário dentro do {@link ModalManager} unificado. */
    public static void showModalContent(String title, String subtitle, Node content, int width, int height) {
        Platform.runLater(() -> {
            ModalManager mm = modalManagerOrNull();
            if (mm != null) {
                mm.showModal(
                        content,
                        new ModalManager.ModalConfig()
                                .title(title)
                                .subtitle(subtitle)
                                .size(width, height)
                                .scrollable(true)
                                .singleButton("Fechar")
                );
                return;
            }
            getModalServiceOrThrow().create()
                    .title(title)
                    .content(content)
                    .dynamicSize()
                    .withCloseButton()
                    .buildAndShow();
        });
    }

    /**
     * Mostra alerta de erro com opção de copiar a mensagem.
     * @param title Título do alerta
     * @param message Mensagem de erro
     */
    public static void showErrorWithCopy(String title, String message) {
        Platform.runLater(() -> {
            Button btnCopy = new Button("Copiar Mensagem", IconUtils.icon(Feather.COPY, IconUtils.SIZE_SMALL));
            btnCopy.getStyleClass().addAll(Styles.BUTTON_OUTLINED);
            btnCopy.setOnAction(e -> {
                Clipboard clipboard = Clipboard.getSystemClipboard();
                ClipboardContent content = new ClipboardContent();
                content.putString(message);
                clipboard.setContent(content);
                btnCopy.setText("Copiado!");
            });

            VBox extra = new VBox(10, btnCopy);
            extra.setPadding(new Insets(10, 0, 0, 0));

            ModalManager mm = modalManagerOrNull();
            if (mm != null) {
                mm.showModal(
                        buildMessageContent(icon(Feather.X_CIRCLE, Styles.DANGER), "Erro", message, extra),
                        new ModalManager.ModalConfig()
                                .title(title)
                                .icon(Feather.X_CIRCLE)
                                .tone(ModalManager.ModalTone.DANGER)
                                .autoSize()
                                .singleButton("Fechar")
                );
                return;
            }

            getModalServiceOrThrow().create()
                    .title(title)
                    .content(buildMessageContent(icon(Feather.X_CIRCLE, Styles.DANGER), "Erro", message, extra))
                    .autoSize()
                    .withCloseButton()
                    .buildAndShow();
        });
    }
}
