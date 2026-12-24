package ao.allon.kubata.faturacao.ui.modal;

import javafx.scene.layout.StackPane;
import org.springframework.stereotype.Service;

import java.util.Objects;

@Service
public class ModalService {

    private StackPane rootPane;

    public void initialize(StackPane rootPane) {
        this.rootPane = rootPane;
    }

    public ModalBuilder create() {
        if (rootPane == null) {
            throw new IllegalStateException("ModalService não foi inicializado. Chame initialize(rootPane) primeiro.");
        }
        return new ModalBuilder(this, rootPane);
    }

    void show(CustomModal modal) {
        if (!rootPane.getChildren().contains(modal)) {
            ao.allon.kubata.faturacao.ui.util.ThemeManager.applyTheme(modal);
            rootPane.getChildren().add(modal);
        }
        modal.show();
    }
}
