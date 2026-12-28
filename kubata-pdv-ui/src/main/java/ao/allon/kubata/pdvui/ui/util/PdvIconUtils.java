package ao.allon.kubata.pdvui.ui.util;

import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Utilitário de ícones Ikonli do Kubata PDV (alinhado com o Kubata Administrator).
 */
public final class PdvIconUtils {

    public static final int SIZE_SMALL = 14;
    public static final int SIZE_MEDIUM = 16;
    public static final int SIZE_LARGE = 22;
    public static final int SIZE_XLARGE = 32;

    private PdvIconUtils() {
    }

    public static FontIcon icon(Ikon code, int size) {
        FontIcon fi = new FontIcon(code);
        fi.setIconSize(size);
        return fi;
    }

    public static FontIcon icon(Ikon code, int size, String colorHex) {
        FontIcon fi = icon(code, size);
        fi.setIconColor(javafx.scene.paint.Color.web(colorHex));
        return fi;
    }
}
