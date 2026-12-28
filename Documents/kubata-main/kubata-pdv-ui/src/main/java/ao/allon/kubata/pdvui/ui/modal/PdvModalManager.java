package ao.allon.kubata.pdvui.ui.modal;

import ao.allon.kubata.pdvui.ui.util.PdvIconUtils;
import javafx.animation.FadeTransition;
import javafx.animation.ScaleTransition;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.TextArea;
import javafx.scene.control.TitledPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.kordamp.ikonli.feather.Feather;
import org.springframework.stereotype.Service;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Gestor central de modais do Kubata PDV — mesma arquitectura, classes CSS
 * ({@code kubata-modal-*}) e experiência visual do Kubata Administrator.
 */
@Service
public class PdvModalManager {

    private static final String DEFAULT_DIALOG_CLASS = "card-container";
    private static final String TITLE_CLASS = "label-title";
    private static final Insets DEFAULT_MARGIN = new Insets(20);
    private static final Insets DEFAULT_PADDING = new Insets(20);

    private final Deque<ModalFrame> modalStack = new ArrayDeque<>();
    private final List<JMetroModalPane> modalPanes = new ArrayList<>();
    private final FlowPane minimizedDock = new FlowPane(Orientation.HORIZONTAL, 8, 8);

    private StackPane attachedRoot;
    private Node keyboardOverlay;
    private Pane keyboardHome;
    private int keyboardHomeIndex = -1;
    private boolean persistent = false;

    public enum ModalType {
        DEFAULT, TOP, TOPMOST
    }

    public enum ModalTone {
        DEFAULT, INFO, SUCCESS, WARNING, DANGER
    }

    public static class ModalConfig {
        private String title = "";
        private String subtitle = "";
        private boolean scrollable = false;
        private boolean resizable = true;
        private boolean closeOnOverlayClick = true;
        private boolean closeOnEscape = true;
        private int width = (int) Region.USE_PREF_SIZE;
        private int height = (int) Region.USE_PREF_SIZE;
        private int minWidth = -1;
        private int minHeight = -1;
        private int maxWidth = -1;
        private int maxHeight = -1;
        private boolean showConfirmButtons = false;
        private String confirmText = "Confirmar";
        private String cancelText = "Cancelar";
        private String confirmStyleClass = "button-primary";
        private String cancelStyleClass = "button-outlined";
        private Feather headerIcon = null;
        private ModalTone tone = ModalTone.DEFAULT;
        private boolean showFooterDivider = true;
        private String footerHint = "";
        private Runnable onConfirm = () -> {};
        private Runnable onCancel = () -> {};
        private ModalType modalType = ModalType.DEFAULT;
        private boolean showWindowControls = true;
        private boolean minimizable = true;
        private boolean maximizable = true;
        private java.util.function.BooleanSupplier beforeConfirm = () -> true;

        public ModalConfig title(String title) { this.title = title == null ? "" : title; return this; }
        public ModalConfig subtitle(String subtitle) { this.subtitle = subtitle == null ? "" : subtitle; return this; }
        public ModalConfig scrollable(boolean scrollable) { this.scrollable = scrollable; return this; }
        public ModalConfig resizable(boolean resizable) { this.resizable = resizable; return this; }
        public ModalConfig closeOnOverlayClick(boolean enabled) { this.closeOnOverlayClick = enabled; return this; }
        public ModalConfig closeOnEscape(boolean enabled) { this.closeOnEscape = enabled; return this; }
        public ModalConfig size(int width, int height) { this.width = width; this.height = height; return this; }
        public ModalConfig minSize(int width, int height) { this.minWidth = width; this.minHeight = height; return this; }
        public ModalConfig maxSize(int width, int height) { this.maxWidth = width; this.maxHeight = height; return this; }
        public ModalConfig withConfirmButtons(String confirmText, String cancelText) {
            this.showConfirmButtons = true;
            this.confirmText = confirmText == null ? "Confirmar" : confirmText;
            this.cancelText = cancelText == null ? "Cancelar" : cancelText;
            return this;
        }
        public ModalConfig singleButton(String text) {
            this.showConfirmButtons = true;
            this.confirmText = text == null ? "OK" : text;
            this.cancelText = "";
            return this;
        }
        public ModalConfig confirmStyle(String styleClass) {
            this.confirmStyleClass = styleClass == null ? "button-primary" : styleClass;
            return this;
        }
        public ModalConfig cancelStyle(String styleClass) {
            this.cancelStyleClass = styleClass == null ? "button-outlined" : styleClass;
            return this;
        }
        public ModalConfig icon(Feather icon) { this.headerIcon = icon; return this; }
        public ModalConfig tone(ModalTone tone) { this.tone = tone == null ? ModalTone.DEFAULT : tone; return this; }
        public ModalConfig footerHint(String hint) { this.footerHint = hint == null ? "" : hint; return this; }
        public ModalConfig footerDivider(boolean visible) { this.showFooterDivider = visible; return this; }
        public ModalConfig onConfirm(Runnable onConfirm) { this.onConfirm = onConfirm == null ? () -> {} : onConfirm; return this; }
        public ModalConfig onCancel(Runnable onCancel) { this.onCancel = onCancel == null ? () -> {} : onCancel; return this; }
        public ModalConfig beforeConfirm(java.util.function.BooleanSupplier check) {
            this.beforeConfirm = check == null ? () -> true : check;
            return this;
        }
        public ModalConfig windowControls(boolean enabled) { this.showWindowControls = enabled; return this; }
        public ModalConfig minimizable(boolean enabled) { this.minimizable = enabled; return this; }
        public ModalConfig maximizable(boolean enabled) { this.maximizable = enabled; return this; }
        public ModalConfig modalType(ModalType type) { this.modalType = type == null ? ModalType.DEFAULT : type; return this; }
    }

    public void setRoot(StackPane stackPane) {
        if (stackPane == null) return;
        if (attachedRoot != null && attachedRoot != stackPane) {
            restoreKeyboardOverlay();
            attachedRoot.getChildren().removeAll(modalPanes);
        }
        attachedRoot = stackPane;
        if (!stackPane.getChildren().contains(minimizedDock)) {
            StackPane.setAlignment(minimizedDock, Pos.BOTTOM_RIGHT);
            StackPane.setMargin(minimizedDock, new Insets(0, 18, 18, 18));
            minimizedDock.getStyleClass().add("kubata-modal-minimized-dock");
            stackPane.getChildren().add(minimizedDock);
        }
        for (JMetroModalPane pane : modalPanes) {
            if (!stackPane.getChildren().contains(pane)) {
                stackPane.getChildren().add(pane);
            }
        }
        updateMinimizedDock();
        bringTopModalToFront();
        refreshKeyboardOverlay();
    }

    public void setKeyboardOverlay(Node keyboard) {
        if (keyboardOverlay == keyboard) {
            refreshKeyboardOverlay();
            return;
        }
        restoreKeyboardOverlay();
        keyboardOverlay = keyboard;
        if (keyboard != null && keyboard.getParent() instanceof Pane parent) {
            keyboardHome = parent;
            keyboardHomeIndex = parent.getChildren().indexOf(keyboard);
        } else {
            keyboardHome = null;
            keyboardHomeIndex = -1;
        }
        refreshKeyboardOverlay();
    }

    public void refreshKeyboardOverlay() {
        boolean modalVisible = modalStack.stream().anyMatch(frame -> !frame.minimized);
        boolean shouldOverlay = attachedRoot != null
                && keyboardOverlay != null
                && keyboardOverlay.isVisible()
                && keyboardOverlay.isManaged()
                && modalVisible;
        if (!shouldOverlay) {
            restoreKeyboardOverlay();
            return;
        }

        detachKeyboardOverlay();
        attachedRoot.getChildren().add(keyboardOverlay);
        StackPane.setAlignment(keyboardOverlay, Pos.BOTTOM_CENTER);
        StackPane.setMargin(keyboardOverlay, new Insets(0, 12, 38, 12));
        keyboardOverlay.toFront();

        modalStack.stream()
                .filter(frame -> frame.dialog != null)
                .forEach(frame -> frame.dialog.setTranslateY(0));
        modalStack.stream()
                .filter(frame -> !frame.minimized && frame.dialog != null)
                .findFirst()
                .ifPresent(frame -> frame.dialog.setTranslateY(-110));
    }

    private void restoreKeyboardOverlay() {
        if (keyboardOverlay == null) return;
        if (keyboardOverlay.getParent() != keyboardHome) {
            detachKeyboardOverlay();
        }
        StackPane.setAlignment(keyboardOverlay, null);
        StackPane.setMargin(keyboardOverlay, Insets.EMPTY);
        if (keyboardHome != null && !keyboardHome.getChildren().contains(keyboardOverlay)) {
            int index = keyboardHomeIndex < 0
                    ? keyboardHome.getChildren().size()
                    : Math.min(keyboardHomeIndex, keyboardHome.getChildren().size());
            keyboardHome.getChildren().add(index, keyboardOverlay);
        }
        modalStack.stream()
                .filter(frame -> frame.dialog != null)
                .forEach(frame -> frame.dialog.setTranslateY(0));
    }

    private void detachKeyboardOverlay() {
        if (keyboardOverlay != null && keyboardOverlay.getParent() instanceof Pane parent) {
            parent.getChildren().remove(keyboardOverlay);
        }
    }

    public void showModal(Node content, ModalConfig config) {
        if (content == null) {
            throw new IllegalArgumentException("O conteúdo do modal não pode ser nulo.");
        }
        ModalConfig safeConfig = config == null ? new ModalConfig() : config;
        JMetroModalPane targetPane = createModalPane(safeConfig.modalType);
        targetPane.setPersistent(persistent);

        VBox dialogContent = new VBox();
        dialogContent.setFillWidth(true);

        if (!safeConfig.title.isBlank() || !safeConfig.subtitle.isBlank() || safeConfig.headerIcon != null) {
            dialogContent.getChildren().add(createHeader(safeConfig, targetPane));
        }

        VBox contentWrapper = new VBox();
        contentWrapper.setPadding(DEFAULT_PADDING);
        contentWrapper.setFillWidth(true);
        if (content instanceof Region region) {
            region.setMaxWidth(Double.MAX_VALUE);
            region.setMaxHeight(Double.MAX_VALUE);
            VBox.setVgrow(region, Priority.ALWAYS);
            HBox.setHgrow(region, Priority.ALWAYS);
        }
        contentWrapper.getChildren().add(content);

        ScrollPane scrollPane = new ScrollPane(contentWrapper);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scrollPane.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scrollPane.setFitToHeight(false);
        scrollPane.setFitToWidth(true);
        scrollPane.setPannable(true);
        scrollPane.getStyleClass().add("kubata-modal-scroll");
        scrollPane.setMinHeight(0);
        scrollPane.setMinWidth(0);
        VBox.setVgrow(scrollPane, Priority.ALWAYS);
        dialogContent.getChildren().add(scrollPane);

        if (safeConfig.showConfirmButtons) {
            if (safeConfig.showFooterDivider) {
                Separator separator = new Separator();
                separator.getStyleClass().add("kubata-modal-separator");
                dialogContent.getChildren().add(separator);
            }
            VBox footer = new VBox(8);
            footer.getStyleClass().add("kubata-modal-footer");
            footer.setPadding(new Insets(12, 20, 16, 20));
            if (!safeConfig.footerHint.isBlank()) {
                Label hint = new Label(safeConfig.footerHint);
                hint.getStyleClass().add("text-muted");
                hint.setWrapText(true);
                footer.getChildren().add(hint);
            }
            footer.getChildren().add(createConfirmationButtons(safeConfig, targetPane));
            dialogContent.getChildren().add(footer);
        }

        targetPane.setCloseAction(() -> closeModalPane(targetPane));
        InternalModalBox dialog = new InternalModalBox(targetPane, safeConfig.closeOnEscape, true);
        dialog.setOnMouseClicked(event -> event.consume());
        StackPane.setMargin(dialog, DEFAULT_MARGIN);
        configureInternalDialogSize(dialog, safeConfig);
        dialog.addContent(dialogContent);

        ModalFrame frame = findFrame(targetPane);
        if (frame != null) {
            frame.dialog = dialog;
            frame.config = safeConfig;
            frame.title = safeConfig.title.isBlank() ? "Kubata PDV" : safeConfig.title;
            frame.normalWidth = dialog.getPrefWidth();
            frame.normalHeight = dialog.getPrefHeight();
        }

        targetPane.configureOverlayDismiss(safeConfig.closeOnOverlayClick);
        targetPane.show(dialog);
        animateIn(dialog);
        refreshKeyboardOverlay();
    }

    public void info(String title, String message) {
        showMessageModal(title, message, ModalTone.INFO, Feather.INFO);
    }

    public void success(String title, String message) {
        showMessageModal(title, message, ModalTone.SUCCESS, Feather.CHECK_CIRCLE);
    }

    public void warning(String title, String message) {
        showMessageModal(title, message, ModalTone.WARNING, Feather.ALERT_TRIANGLE);
    }

    public void danger(String title, String message) {
        showMessageModal(title, message, ModalTone.DANGER, Feather.ALERT_OCTAGON);
    }

    public void showConfirm(String title, String message, Runnable onConfirm) {
        VBox content = new VBox(10);
        content.setPadding(new Insets(4, 0, 4, 0));
        Label messageLabel = new Label(message);
        messageLabel.setWrapText(true);
        messageLabel.setMaxWidth(480);
        messageLabel.getStyleClass().add("kubata-modal-message");
        content.getChildren().add(messageLabel);
        showModal(content, new ModalConfig()
                .title(title)
                .icon(Feather.HELP_CIRCLE)
                .withConfirmButtons("Confirmar", "Cancelar")
                .onConfirm(onConfirm));
    }

    public void showErrorModal(String title, String message, Throwable exception) {
        VBox content = new VBox(12);
        content.setPadding(new Insets(4, 0, 4, 0));
        Label messageLabel = new Label(message == null || message.isBlank() ? "Ocorreu um erro inesperado." : message);
        messageLabel.setWrapText(true);
        messageLabel.setMaxWidth(560);
        messageLabel.getStyleClass().add("kubata-modal-message");
        content.getChildren().add(messageLabel);

        if (exception != null) {
            TitledPane details = new TitledPane();
            details.setText("Ver detalhes técnicos");
            details.setExpanded(false);

            TextArea stackTrace = new TextArea(getStackTrace(exception));
            stackTrace.setEditable(false);
            stackTrace.setWrapText(false);
            stackTrace.setPrefRowCount(8);
            stackTrace.setPrefColumnCount(64);
            stackTrace.getStyleClass().add("kubata-modal-stacktrace");

            Button copy = new Button("Copiar detalhes", PdvIconUtils.icon(Feather.COPY, 12));
            copy.getStyleClass().add("button-outlined");
            copy.setOnAction(e -> {
                ClipboardContent clipboard = new ClipboardContent();
                clipboard.putString(stackTrace.getText());
                Clipboard.getSystemClipboard().setContent(clipboard);
            });

            details.setContent(new VBox(8, stackTrace, copy));
            content.getChildren().add(details);
        }

        showModal(content, new ModalConfig()
                .title(title)
                .icon(Feather.X_CIRCLE)
                .tone(ModalTone.DANGER)
                .singleButton("OK")
                .confirmStyle("button-danger"));
    }

    public void hideModal() {
        ModalFrame top = modalStack.stream()
                .filter(frame -> !frame.minimized)
                .findFirst()
                .orElse(modalStack.peek());
        if (top != null) {
            closeModalPane(top.pane);
        }
    }

    public void hideAllModals() {
        for (ModalFrame frame : new ArrayList<>(modalStack)) {
            frame.pane.hide();
            if (attachedRoot != null) {
                attachedRoot.getChildren().remove(frame.pane);
            }
        }
        modalStack.clear();
        modalPanes.clear();
        minimizedDock.getChildren().clear();
        updateMinimizedDock();
        refreshKeyboardOverlay();
    }

    public void showLoadingModal(String title, String message, Task<?> task) {
        JMetroModalPane targetPane = createModalPane(ModalType.TOP);
        targetPane.setPersistent(true);

        VBox content = new VBox(14);
        content.setPadding(new Insets(18, 6, 6, 6));
        content.setAlignment(Pos.CENTER);

        Label icon = new Label("", PdvIconUtils.icon(Feather.LOADER, 26));
        Label titleLabel = new Label(title == null || title.isBlank() ? "A processar..." : title);
        titleLabel.getStyleClass().add(TITLE_CLASS);
        Label messageLabel = new Label(message == null || message.isBlank() ? "Aguarde..." : message);
        messageLabel.setWrapText(true);
        messageLabel.getStyleClass().add("text-muted");

        ProgressBar bar = new ProgressBar();
        bar.setPrefWidth(320);
        if (task != null) bar.progressProperty().bind(task.progressProperty());
        else bar.setProgress(ProgressBar.INDETERMINATE_PROGRESS);

        content.getChildren().addAll(icon, titleLabel, messageLabel, bar);

        targetPane.setCloseAction(() -> closeModalPane(targetPane));
        InternalModalBox box = new InternalModalBox(targetPane, false, true);
        box.setPrefSize(400, 210);
        box.addContent(content);
        targetPane.show(box);
        animateIn(box);
        refreshKeyboardOverlay();
    }

    private void showMessageModal(String title, String message, ModalTone tone, Feather icon) {
        VBox content = new VBox(12);
        content.setPadding(new Insets(4, 0, 4, 0));
        Label messageLabel = new Label(message == null ? "" : message);
        messageLabel.setWrapText(true);
        messageLabel.setMaxWidth(540);
        messageLabel.getStyleClass().add("kubata-modal-message");
        content.getChildren().add(messageLabel);
        showModal(content, new ModalConfig()
                .title(title)
                .icon(icon)
                .tone(tone)
                .singleButton("OK")
                .confirmStyle(tone == ModalTone.DANGER ? "button-danger" : "button-primary"));
    }

    private JMetroModalPane createModalPane(ModalType type) {
        JMetroModalPane pane = new JMetroModalPane();
        String layer = type == null ? "default" : type.name().toLowerCase();
        pane.setId("pdvModalPane-" + (modalPanes.size() + 1));
        pane.getStyleClass().add("kubata-modal-layer-" + layer);
        pane.setPersistent(persistent);
        modalPanes.add(pane);
        modalStack.push(new ModalFrame(pane));
        if (attachedRoot != null && !attachedRoot.getChildren().contains(pane)) {
            attachedRoot.getChildren().add(pane);
        }
        return pane;
    }

    private void closeModalPane(JMetroModalPane pane) {
        if (pane == null) return;
        ModalFrame frame = findFrame(pane);
        pane.hide();
        if (frame != null) {
            modalStack.remove(frame);
            removeMinimizedFrame(frame);
        }
        modalPanes.remove(pane);
        if (attachedRoot != null) {
            attachedRoot.getChildren().remove(pane);
        }
        updateMinimizedDock();
        bringTopModalToFront();
        refreshKeyboardOverlay();
    }

    private void bringTopModalToFront() {
        modalStack.stream()
                .filter(frame -> !frame.minimized)
                .findFirst()
                .ifPresent(top -> {
                    top.pane.setMouseTransparent(false);
                    top.pane.setVisible(true);
                    top.pane.setManaged(true);
                    top.pane.toFront();
                });
        refreshKeyboardOverlay();
    }

    private HBox createHeader(ModalConfig config, JMetroModalPane targetPane) {
        HBox header = new HBox(10);
        header.getStyleClass().add("kubata-modal-header");
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(12, 16, 12, 16));

        header.getChildren().add(createHeaderIcon(config));

        VBox titles = new VBox(2);
        titles.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(titles, Priority.ALWAYS);
        if (!config.title.isBlank()) {
            Label titleLabel = new Label(config.title);
            titleLabel.getStyleClass().addAll(TITLE_CLASS, "kubata-modal-title");
            titles.getChildren().add(titleLabel);
        }
        if (!config.subtitle.isBlank()) {
            Label subtitle = new Label(config.subtitle);
            subtitle.getStyleClass().add("kubata-modal-subtitle");
            subtitle.setWrapText(true);
            titles.getChildren().add(subtitle);
        }
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        header.getChildren().addAll(titles, spacer);

        if (config.showWindowControls) {
            if (config.minimizable) {
                header.getChildren().add(createWindowControl(
                        Feather.MINUS, "Minimizar", "kubata-modal-window-control",
                        () -> minimizeModal(targetPane)));
            }
            if (config.maximizable) {
                Button maxBtn = createWindowControl(
                        Feather.MAXIMIZE_2, "Maximizar", "kubata-modal-window-control",
                        () -> toggleMaximizeModal(targetPane));
                header.getChildren().add(maxBtn);
                ModalFrame frame = findFrame(targetPane);
                if (frame != null) frame.maximizeButton = maxBtn;
            }
            header.getChildren().add(createWindowControl(
                    Feather.X, "Fechar", "kubata-modal-window-control-danger",
                    () -> closeModalPane(targetPane)));
        }
        return header;
    }

    private Button createWindowControl(Feather icon, String text, String styleClass, Runnable action) {
        Button button = new Button("", PdvIconUtils.icon(icon, 13));
        button.setAccessibleText(text);
        button.setFocusTraversable(false);
        button.getStyleClass().addAll("button-icon", "flat", styleClass);
        button.setOnAction(e -> { action.run(); e.consume(); });
        return button;
    }

    private Node createHeaderIcon(ModalConfig config) {
        Feather icon = config.headerIcon != null ? config.headerIcon : switch (config.tone) {
            case INFO -> Feather.INFO;
            case SUCCESS -> Feather.CHECK_CIRCLE;
            case WARNING -> Feather.ALERT_TRIANGLE;
            case DANGER -> Feather.ALERT_OCTAGON;
            default -> Feather.LAYERS;
        };
        String toneClass = switch (config.tone) {
            case INFO -> "kubata-modal-icon-info";
            case SUCCESS -> "kubata-modal-icon-success";
            case WARNING -> "kubata-modal-icon-warning";
            case DANGER -> "kubata-modal-icon-danger";
            default -> "kubata-modal-icon-default";
        };
        Label wrapper = new Label("", PdvIconUtils.icon(icon, 15));
        wrapper.getStyleClass().addAll("kubata-modal-icon", toneClass);
        return wrapper;
    }

    private void configureInternalDialogSize(InternalModalBox dialog, ModalConfig config) {
        if (config.width > 0 && config.height > 0) dialog.setPrefSize(config.width, config.height);
        if (config.minWidth > 0) dialog.setMinWidth(config.minWidth);
        if (config.minHeight > 0) dialog.setMinHeight(config.minHeight);
        dialog.setMaxWidth(config.maxWidth > 0 ? config.maxWidth : Region.USE_PREF_SIZE);
        dialog.setMaxHeight(config.maxHeight > 0 ? config.maxHeight : Region.USE_PREF_SIZE);
    }

    private HBox createConfirmationButtons(ModalConfig config, JMetroModalPane targetPane) {
        HBox box = new HBox(8);
        box.setAlignment(Pos.CENTER_RIGHT);

        if (config.cancelText != null && !config.cancelText.isBlank()) {
            Button cancel = new Button(config.cancelText, PdvIconUtils.icon(Feather.X, 12));
            cancel.getStyleClass().add(config.cancelStyleClass);
            cancel.setOnAction(e -> {
                config.onCancel.run();
                closeModalPane(targetPane);
            });
            box.getChildren().add(cancel);
        }

        Button confirm = new Button(config.confirmText,
                PdvIconUtils.icon(config.tone == ModalTone.DANGER ? Feather.TRASH_2 : Feather.CHECK, 12));
        confirm.getStyleClass().add(config.confirmStyleClass);
        confirm.setDefaultButton(true);
        confirm.setOnAction(e -> {
            if (!config.beforeConfirm.getAsBoolean()) {
                return;
            }
            closeModalPane(targetPane);
            try {
                config.onConfirm.run();
            } catch (Exception ex) {
                Platform.runLater(() -> showErrorModal("Erro inesperado", ex.getMessage(), ex));
            }
        });
        box.getChildren().add(confirm);
        return box;
    }

    private ModalFrame findFrame(JMetroModalPane pane) {
        return modalStack.stream().filter(f -> f.pane == pane).findFirst().orElse(null);
    }

    private void minimizeModal(JMetroModalPane pane) {
        ModalFrame frame = findFrame(pane);
        if (frame == null || frame.minimized) return;
        frame.minimized = true;
        pane.setVisible(false);
        pane.setManaged(false);
        pane.setMouseTransparent(true);
        if (frame.dockItem == null) {
            HBox item = new HBox(4);
            item.setAlignment(Pos.CENTER_LEFT);
            item.getStyleClass().add("kubata-modal-minimized-item");
            Button restore = new Button(frame.title, PdvIconUtils.icon(Feather.MAXIMIZE_2, 11));
            restore.getStyleClass().addAll("button-icon", "flat", "kubata-modal-minimized-restore");
            restore.setOnAction(e -> restoreModal(frame.pane));
            Button close = new Button("", PdvIconUtils.icon(Feather.X, 11));
            close.getStyleClass().addAll("button-icon", "flat", "kubata-modal-minimized-close");
            close.setOnAction(e -> closeModalPane(frame.pane));
            item.getChildren().addAll(restore, close);
            frame.dockItem = item;
            minimizedDock.getChildren().add(item);
        }
        updateMinimizedDock();
        bringTopModalToFront();
    }

    private void restoreModal(JMetroModalPane pane) {
        ModalFrame frame = findFrame(pane);
        if (frame == null) return;
        frame.minimized = false;
        pane.setMouseTransparent(false);
        pane.setVisible(true);
        pane.setManaged(true);
        removeMinimizedFrame(frame);
        updateMinimizedDock();
        pane.toFront();
    }

    private void toggleMaximizeModal(JMetroModalPane pane) {
        ModalFrame frame = findFrame(pane);
        if (frame == null || frame.dialog == null || attachedRoot == null) return;
        if (frame.maximized) {
            frame.dialog.getStyleClass().remove("kubata-modal-dialog-maximized");
            if (frame.config != null) configureInternalDialogSize(frame.dialog, frame.config);
            if (frame.normalWidth > 0) frame.dialog.setPrefWidth(frame.normalWidth);
            if (frame.normalHeight > 0) frame.dialog.setPrefHeight(frame.normalHeight);
            frame.maximized = false;
        } else {
            double width = Math.max(520, attachedRoot.getLayoutBounds().getWidth() - 48);
            double height = Math.max(320, attachedRoot.getLayoutBounds().getHeight() - 48);
            frame.normalWidth = frame.dialog.getWidth();
            frame.normalHeight = frame.dialog.getHeight();
            frame.dialog.getStyleClass().add("kubata-modal-dialog-maximized");
            frame.dialog.setPrefSize(width, height);
            frame.dialog.setMaxSize(width, height);
            frame.maximized = true;
        }
        if (frame.maximizeButton != null) {
            frame.maximizeButton.setGraphic(PdvIconUtils.icon(frame.maximized ? Feather.MINIMIZE_2 : Feather.MAXIMIZE_2, 13));
        }
    }

    private void removeMinimizedFrame(ModalFrame frame) {
        if (frame != null && frame.dockItem != null) {
            minimizedDock.getChildren().remove(frame.dockItem);
            frame.dockItem = null;
        }
    }

    private void updateMinimizedDock() {
        boolean visible = !minimizedDock.getChildren().isEmpty();
        minimizedDock.setManaged(visible);
        minimizedDock.setVisible(visible);
    }

    private String getStackTrace(Throwable throwable) {
        java.io.StringWriter sw = new java.io.StringWriter();
        throwable.printStackTrace(new java.io.PrintWriter(sw));
        return sw.toString();
    }

    private void animateIn(Node node) {
        node.setOpacity(0);
        node.setScaleX(0.98);
        node.setScaleY(0.98);
        FadeTransition fade = new FadeTransition(Duration.millis(150), node);
        fade.setFromValue(0);
        fade.setToValue(1);
        ScaleTransition scale = new ScaleTransition(Duration.millis(150), node);
        scale.setFromX(0.98);
        scale.setFromY(0.98);
        scale.setToX(1);
        scale.setToY(1);
        fade.play();
        scale.play();
    }

    private static class JMetroModalPane extends StackPane {
        private final BooleanProperty display = new SimpleBooleanProperty(false);
        private boolean persistent = false;
        private boolean overlayDismissEnabled = true;
        private Runnable closeAction;

        JMetroModalPane() {
            setVisible(false);
            setManaged(false);
            setAlignment(Pos.CENTER);
            getStyleClass().add("kubata-modal-overlay");
            setOnMouseClicked(e -> {
                if (overlayDismissEnabled && !persistent && e.getTarget() == this) {
                    if (closeAction != null) closeAction.run();
                    else hide();
                }
            });
        }

        void setPersistent(boolean persistent) { this.persistent = persistent; }
        void configureOverlayDismiss(boolean enabled) { this.overlayDismissEnabled = enabled; }
        void setCloseAction(Runnable closeAction) { this.closeAction = closeAction; }
        BooleanProperty displayProperty() { return display; }

        void show(Node node) {
            getChildren().setAll(node);
            setVisible(true);
            setManaged(true);
            display.set(true);
            toFront();
        }

        void hide() {
            setVisible(false);
            setManaged(false);
            getChildren().clear();
            display.set(false);
        }

        private void closeFromKeyboard() {
            if (closeAction != null) closeAction.run();
        }
    }

    private static class ModalFrame {
        private final JMetroModalPane pane;
        private InternalModalBox dialog;
        private ModalConfig config;
        private String title = "Kubata PDV";
        private double normalWidth = -1;
        private double normalHeight = -1;
        private boolean minimized;
        private boolean maximized;
        private Button maximizeButton;
        private HBox dockItem;

        private ModalFrame(JMetroModalPane pane) { this.pane = pane; }
    }

    private static class InternalModalBox extends StackPane {
        private final VBox container = new VBox();

        InternalModalBox(JMetroModalPane parent, boolean closeOnEscape, boolean focusOnShow) {
            getChildren().add(container);
            getStyleClass().addAll(DEFAULT_DIALOG_CLASS, "kubata-modal-dialog");
            if (closeOnEscape) {
                addEventHandler(KeyEvent.KEY_PRESSED, event -> {
                    if (event.getCode() == KeyCode.ESCAPE) {
                        parent.closeFromKeyboard();
                        event.consume();
                    }
                });
            }
            if (focusOnShow) {
                parent.displayProperty().addListener((obs, oldValue, visible) -> {
                    if (visible) Platform.runLater(this::requestFocus);
                });
            }
            setFocusTraversable(true);
            container.setMaxWidth(Double.MAX_VALUE);
            container.setMaxHeight(Double.MAX_VALUE);
        }

        void addContent(Node content) {
            container.getChildren().add(content);
            VBox.setVgrow(content, Priority.ALWAYS);
        }
    }
}
