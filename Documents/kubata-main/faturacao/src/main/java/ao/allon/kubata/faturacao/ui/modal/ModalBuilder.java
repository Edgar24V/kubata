package ao.allon.kubata.faturacao.ui.modal;

import javafx.scene.Node;
import javafx.scene.layout.Region;

public class ModalBuilder {

    private final ModalManager modalManager;
    private String title = "";
    private Node content = new javafx.scene.control.Label("");
    private double width = -1;
    private double height = -1;
    private Runnable onConfirm;
    private Runnable onCancel;
    private String confirmText;
    private String cancelText;
    private boolean showButtons;

    public ModalBuilder(ModalManager modalManager) {
        this.modalManager = modalManager;
    }

    public ModalBuilder title(String title) {
        this.title = title;
        return this;
    }

    public ModalBuilder content(Node content) {
        this.content = content;
        return this;
    }

    public ModalBuilder width(double width) {
        this.width = width;
        return this;
    }

    public ModalBuilder height(double height) {
        this.height = height;
        return this;
    }

    public ModalBuilder size(double width, double height) {
        this.width = width;
        this.height = height;
        return this;
    }

    public ModalBuilder autoSize() {
        this.width = -1;
        this.height = -1;
        return this;
    }

    public ModalBuilder dynamicSize() {
        return this;
    }

    public ModalBuilder withConfirmButton(String text, Runnable onConfirm) {
        showButtons = true;
        confirmText = text;
        this.onConfirm = onConfirm;
        return this;
    }

    public ModalBuilder withConfirmButton(String text, java.util.function.Supplier<Boolean> onConfirm) {
        showButtons = true;
        confirmText = text;
        this.onConfirm = () -> onConfirm.get();
        return this;
    }

    public ModalBuilder withCancelButton(String text) {
        showButtons = true;
        cancelText = text;
        return this;
    }

    public ModalBuilder withCancelButton(String text, Runnable onCancel) {
        showButtons = true;
        cancelText = text;
        this.onCancel = onCancel;
        return this;
    }

    public ModalBuilder withCancelButton() {
        return withCancelButton("Cancelar");
    }

    public ModalBuilder withCloseButton() {
        return withCancelButton("Fechar");
    }

    public ModalBuilder withCustomButton(String text, Runnable onAction, String styleClass) {
        showButtons = true;
        confirmText = text;
        onConfirm = onAction;
        return this;
    }

    public void buildAndShow() {
        ModalManager.ModalConfig config = new ModalManager.ModalConfig()
                .title(title)
                .autoSize();
        if (width > 0 || height > 0) {
            config.size(
                    width > 0 ? (int) width : (int) Region.USE_PREF_SIZE,
                    height > 0 ? (int) height : (int) Region.USE_PREF_SIZE
            );
        }
        if (showButtons) {
            if (confirmText != null) {
                config.withConfirmButtons(confirmText, cancelText == null ? "" : cancelText)
                        .onConfirm(onConfirm == null ? () -> {} : onConfirm)
                        .onCancel(onCancel == null ? () -> {} : onCancel);
            } else if (cancelText != null) {
                config.withConfirmButtons("Fechar", "")
                        .onConfirm(() -> {})
                        .onCancel(() -> {});
            }
        }
        modalManager.showModal(content, config);
    }
}
