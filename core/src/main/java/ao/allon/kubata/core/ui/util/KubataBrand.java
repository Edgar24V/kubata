package ao.allon.kubata.core.ui.util;

import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.stage.Stage;

import java.io.InputStream;
import java.util.List;

/**
 * Identidade visual centralizada do ecossistema Kubata.
 *
 * <p>Fornece o logótipo oficial e os ícones multi-resolução para todas as
 * aplicações JavaFX ({@code admin}, {@code faturacao}, {@code rh},
 * {@code kubata-pdv-ui} e {@code kubata-licenca}) a partir de uma única fonte.</p>
 */
public final class KubataBrand {

    public static final String LOGO_PATH = "/images/logo.png";
    public static final String LOGO_512_PATH = "/images/kubata-logo-512.png";
    private static final List<String> ICON_PATHS = List.of(
            "/images/kubata-icon-16.png",
            "/images/kubata-icon-32.png",
            "/images/kubata-icon-64.png",
            "/images/logo.png"
    );

    private KubataBrand() {
    }

    /** Aplica os ícones multi-resolução oficiais do Kubata a uma janela {@link Stage}. */
    public static void applyWindowIcons(Stage stage) {
        if (stage == null) {
            return;
        }
        stage.getIcons().clear();
        for (String path : ICON_PATHS) {
            Image img = loadImage(path);
            if (img != null) {
                stage.getIcons().add(img);
            }
        }
    }

    /** Cria um {@link ImageView} com o logótipo oficial Kubata (suave e proporcional). */
    public static ImageView createLogoView(double size) {
        Image img = loadImage(size > 128 ? LOGO_512_PATH : LOGO_PATH);
        ImageView view = img != null ? new ImageView(img) : new ImageView();
        view.setFitWidth(size);
        view.setFitHeight(size);
        view.setPreserveRatio(true);
        view.setSmooth(true);
        return view;
    }

    /** Carrega uma imagem do classpath de {@code kubata-core}; devolve {@code null} se ausente. */
    public static Image loadImage(String resourcePath) {
        try (InputStream is = KubataBrand.class.getResourceAsStream(resourcePath)) {
            if (is == null) {
                return null;
            }
            return new Image(is);
        } catch (Exception ignored) {
            return null;
        }
    }
}
