package ao.allon.kubata.licenca;

/**
 * Ponto de entrada simples para evitar o erro "JavaFX runtime components are missing"
 * quando a aplicação é arrancada via {@code mvn spring-boot:run -pl kubata-licenca}
 * ou {@code java -jar} em classpath não modular.
 */
public final class KubataLicencaLauncher {

    private KubataLicencaLauncher() {
    }

    public static void main(String[] args) {
        KubataLicencaApp.main(args);
    }
}
