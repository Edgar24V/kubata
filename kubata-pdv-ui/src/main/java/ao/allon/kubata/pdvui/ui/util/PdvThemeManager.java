package ao.allon.kubata.pdvui.ui.util;

import javafx.scene.Scene;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

/**
 * Gestor de tema do Kubata PDV — aplica a mesma paleta e stylesheets do Kubata Administrator.
 */
public final class PdvThemeManager {

    public static final String KUBATA_GREEN_DARK   = "#1A5C35";
    public static final String KUBATA_GREEN        = "#217346";
    public static final String KUBATA_GREEN_MEDIUM = "#217346";
    public static final String KUBATA_GREEN_LIGHT  = "#66BB6A";
    public static final String KUBATA_GREEN_PALE   = "#E8F5E9";
    public static final String KUBATA_GREEN_BORDER = "#A5D6A7";

    private static final String CORE_KUBATA_CSS =
            "/ao/allon/kubata/core/ui/styles/kubata.css";

    private static final String RIBBON_CSS_PATH =
            "/ao/allon/kubata/pdvui/styles/ribbon-modern.css";

    private static final String RIBBON_BUTTONS_CSS_PATH =
            "/ao/allon/kubata/pdvui/styles/ribbon-buttons.css";

    private static final String PDV_CSS_PATH =
            "/ao/allon/kubata/pdvui/styles/pdv.css";

    private PdvThemeManager() {
    }

    /**
     * Aplica o tema completo (kubata.css + ribbon-modern.css + ribbon-buttons.css + pdv.css).
     */
    public static void applyTheme(Scene scene) {
        loadStylesheet(scene, CORE_KUBATA_CSS);
        loadStylesheet(scene, RIBBON_CSS_PATH);
        loadStylesheet(scene, RIBBON_BUTTONS_CSS_PATH);
        loadStylesheet(scene, PDV_CSS_PATH);

        String existing = scene.getRoot().getStyle();
        scene.getRoot().setStyle((existing == null ? "" : existing) +
                " -fx-accent: " + KUBATA_GREEN + ";" +
                " -fx-focus-color: " + KUBATA_GREEN_LIGHT + ";" +
                " -fx-selection-bar: " + KUBATA_GREEN + ";");
    }

    /**
     * Aplica o tema partilhado do ecrã de login (kubata.css).
     */
    public static void applyLoginTheme(Scene scene) {
        loadStylesheet(scene, CORE_KUBATA_CSS);
    }

    /**
     * Configura o Stage para barra de título personalizada (mesmo estilo do Administrator).
     */
    public static void setupCustomTitleBar(Stage stage) {
        stage.initStyle(StageStyle.TRANSPARENT);
    }

    public static boolean isReducedMotion() {
        return Boolean.parseBoolean(System.getProperty("kubata.reducedMotion", "false"));
    }

    private static void loadStylesheet(Scene scene, String path) {
        var resource = PdvThemeManager.class.getResource(path);
        if (resource != null) {
            String url = resource.toExternalForm();
            if (!scene.getStylesheets().contains(url)) {
                scene.getStylesheets().add(url);
            }
        } else {
            System.err.println("[PdvThemeManager] CSS não encontrado: " + path);
        }
    }
}
