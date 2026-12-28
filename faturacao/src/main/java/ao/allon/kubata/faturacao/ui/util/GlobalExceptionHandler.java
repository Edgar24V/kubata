package ao.allon.kubata.faturacao.ui.util;

import ao.allon.kubata.core.exception.AppBusinessException;
import ao.allon.kubata.core.exception.ForbiddenActionException;
import ao.allon.kubata.core.exception.SessionExpiredException;
import javafx.application.Platform;
import ao.allon.kubata.faturacao.ui.util.AlertUtils;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.PrintWriter;
import java.io.StringWriter;

/**
 * Handler global para exceções não tratadas na UI JavaFX.
 */
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** Definida pelo MainController: devolver o utilizador ao ecrã de credenciais. */
    private static volatile Runnable aoExpirarSessao = () -> { };

    public static void definirAcçãoSessaoExpirada(Runnable accao) {
        if (accao != null) {
            aoExpirarSessao = accao;
        }
    }

    public static void setup() {
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> handleException(t, e));
    }

    private static void handleException(Thread thread, Throwable throwable) {
        log.error("Exceção não tratada na thread {}: ", thread.getName(), throwable);

        if (Platform.isFxApplicationThread()) {
            showErrorDialog(throwable);
        } else {
            Platform.runLater(() -> showErrorDialog(throwable));
        }
    }

    private static void showErrorDialog(Throwable throwable) {
        if (throwable instanceof SessionExpiredException
                || throwable.getCause() instanceof SessionExpiredException) {
            Throwable expirada = throwable instanceof SessionExpiredException
                    ? throwable : throwable.getCause();
            AlertUtils.showError("Sessão expirada", expirada.getMessage());
            aoExpirarSessao.run();
            return;
        }

        // Se for erro/aviso de permissão, abre modal explicativo (Porquê + Como resolver)
        if (throwable instanceof ForbiddenActionException
                || throwable.getCause() instanceof ForbiddenActionException
                || throwable instanceof SecurityException
                || throwable.getCause() instanceof SecurityException) {
            Throwable forbidden = (throwable instanceof ForbiddenActionException || throwable instanceof SecurityException)
                    ? throwable : throwable.getCause();
            AlertUtils.showPermissionDenied("Acesso negado", forbidden.getMessage());
            return;
        }

        // Se for uma exceção de negócio, mostra apenas a mensagem amigável
        if (throwable instanceof AppBusinessException || throwable.getCause() instanceof AppBusinessException) {
            Throwable business = (throwable instanceof AppBusinessException) ? throwable : throwable.getCause();
            AlertUtils.showError("Erro de Negócio", business.getMessage());
            return;
        }

        // Caso contrário, mostra o diálogo de erro fatal através do ModalManager (AlertUtils)
        AlertUtils.showException("Erro Inesperado", "Ocorreu um erro inesperado no sistema.",
                throwable instanceof Exception ex ? ex : new Exception(throwable));
    }
}
