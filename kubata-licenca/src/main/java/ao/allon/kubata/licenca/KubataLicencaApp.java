package ao.allon.kubata.licenca;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;

/**
 * Aplicação autónoma **Kubata Licença** (ferramenta interna do fornecedor).
 *
 * <p>Aplica o mesmo tema visual ({@code kubata.css} — paleta verde Kubata, Fluent Design)
 * e componentes do Kubata Administrator, sem depender do módulo {@code admin}, Spring Boot
 * ou base de dados.</p>
 *
 * <p>Execução no PowerShell:</p>
 * <pre>
 * mvn spring-boot:run -pl kubata-licenca
 * </pre>
 */
public class KubataLicencaApp extends Application {

    private static final String KUBATA_GREEN = "#217346";
    private static final String KUBATA_GREEN_LIGHT = "#66BB6A";
    private static final String KUBATA_CSS_PATH = "/ao/allon/kubata/core/ui/styles/kubata.css";

    @Override
    public void start(Stage stage) {
        String pubInicial = System.getenv("KUBATA_LICENCA_PUBLIC_KEY");
        GeradorLicencasView root = new GeradorLicencasView(pubInicial);
        Scene scene = new Scene(root, 960, 760);

        var css = KubataLicencaApp.class.getResource(KUBATA_CSS_PATH);
        if (css != null) {
            scene.getStylesheets().add(css.toExternalForm());
        } else {
            System.err.println("[KubataLicenca] CSS não encontrado: " + KUBATA_CSS_PATH);
        }

        scene.getRoot().setStyle(
                scene.getRoot().getStyle()
                        + " -fx-accent: " + KUBATA_GREEN + ";"
                        + " -fx-focus-color: " + KUBATA_GREEN_LIGHT + ";"
                        + " -fx-selection-bar: " + KUBATA_GREEN + ";"
        );

        ao.allon.kubata.core.ui.util.KubataBrand.applyWindowIcons(stage);
        stage.setTitle("Kubata Licença — Central do Fornecedor (KB2 · Ed25519)");
        stage.setMinWidth(780);
        stage.setMinHeight(620);
        stage.setScene(scene);
        stage.centerOnScreen();
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
