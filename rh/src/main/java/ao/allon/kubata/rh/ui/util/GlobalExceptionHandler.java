package ao.allon.kubata.rh.ui.util;

import java.util.logging.Level;
import java.util.logging.Logger;

public class GlobalExceptionHandler {
    private static final Logger LOGGER = Logger.getLogger(GlobalExceptionHandler.class.getName());

    public static void setup() {
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            LOGGER.log(Level.SEVERE, "Uncaught exception in thread " + thread.getName(), throwable);
            
            // Mostra diálogo de erro/aviso de permissão em JavaFX se disponível
            javafx.application.Platform.runLater(() -> {
                try {
                    Throwable cause = (throwable instanceof ao.allon.kubata.core.exception.ForbiddenActionException
                            || throwable instanceof SecurityException)
                            ? throwable
                            : (throwable.getCause() instanceof ao.allon.kubata.core.exception.ForbiddenActionException
                                    || throwable.getCause() instanceof SecurityException)
                                    ? throwable.getCause()
                                    : null;

                    if (cause != null) {
                        String msg = cause.getMessage() == null || cause.getMessage().isBlank()
                                ? "A sua conta não possui permissão para executar esta acção no RH."
                                : cause.getMessage();
                        if (!msg.toLowerCase(java.util.Locale.ROOT).contains("como resolver")) {
                            msg = msg + "\n\nComo resolver:\n"
                                    + "1. Abra o Kubata Administrator.\n"
                                    + "2. Verifique em Segurança → Licenças se o módulo RH está activo na edição.\n"
                                    + "3. Verifique em Segurança → Perfis / Utilizadores a permissão da sua conta.";
                        }
                        javafx.scene.control.Alert alert = new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.WARNING);
                        alert.setTitle("Permissão necessária");
                        alert.setHeaderText("Acesso restringido — Porquê e como resolver");
                        alert.setContentText(msg);
                        alert.showAndWait();
                        return;
                    }

                    javafx.scene.control.Alert alert = new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.ERROR);
                    alert.setTitle("Erro Inesperado");
                    alert.setHeaderText("Ocorreu um erro inesperado");
                    alert.setContentText("Detalhes: " + throwable.getMessage());
                    alert.showAndWait();
                } catch (Exception e) {
                    // Se JavaFX não estiver disponível, apenas loga
                    LOGGER.log(Level.SEVERE, "Failed to show error dialog", e);
                }
            });
        });
    }
}
