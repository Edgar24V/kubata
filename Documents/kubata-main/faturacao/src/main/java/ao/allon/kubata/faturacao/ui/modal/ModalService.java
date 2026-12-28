package ao.allon.kubata.faturacao.ui.modal;

import javafx.scene.layout.StackPane;
import org.springframework.stereotype.Service;

@Service
public class ModalService {

    private ModalManager modalManager;

    public void initialize(StackPane rootPane) {
        if (modalManager == null) {
            modalManager = new ModalManager();
        }
        modalManager.setRoot(rootPane);
    }

    public void initialize(StackPane rootPane, ModalManager modalManager) {
        this.modalManager = modalManager;
        this.modalManager.setRoot(rootPane);
    }

    public ModalBuilder create() {
        if (modalManager == null) {
            throw new IllegalStateException("ModalService não foi inicializado.");
        }
        return new ModalBuilder(modalManager);
    }

    public void hideModal() {
        if (modalManager == null) {
            throw new IllegalStateException("ModalService não foi inicializado.");
        }
        modalManager.hideModal();
    }
}
