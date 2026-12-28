package ao.allon.kubata.pdvservice.perifericos;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Interpretação de etiquetas de balança (código de barras EAN-13 de medida variável).
 *
 * <p>Formato por defeito (configurável por propriedades de sistema):
 * <pre>
 *   [prefixo: 1 dígito, '2'] [PLU: 6 dígitos] [peso: 5 dígitos, em gramas] [controlo: 1 dígito]
 * </pre>
 *
 * <p>A maioria das balanças de retalho emite estas etiquetas com um prefixo {@code 2}
 * (indicador de medida variável) seguido do código interno do artigo (PLU) e do peso.
 * O último dígito é o dígito de controlo EAN e é ignorado na interpretação.
 *
 * <p>Propriedades suportadas:
 * <ul>
 *   <li>{@code kubata.pdv.balanca.prefixo} (default {@code 2})</li>
 *   <li>{@code kubata.pdv.balanca.pluDigitos} (default {@code 6})</li>
 *   <li>{@code kubata.pdv.balanca.pesoDigitos} (default {@code 5})</li>
 *   <li>{@code kubata.pdv.balanca.casasDecimais} (default {@code 3})</li>
 *   <li>{@code kubata.pdv.balanca.pesoEmGramas} (default {@code true})</li>
 * </ul>
 */
public final class PdvBalancaParser {

    /** Etiqueta interpretada: código do artigo (PLU) e quantidade (kg). */
    public record Etiqueta(String plu, BigDecimal quantidade) {}

    private static final String PREFIXO = System.getProperty("kubata.pdv.balanca.prefixo", "2");
    private static final int PLU_DIGITOS = intProp("kubata.pdv.balanca.pluDigitos", 6);
    private static final int PESO_DIGITOS = intProp("kubata.pdv.balanca.pesoDigitos", 5);
    private static final int CASAS = intProp("kubata.pdv.balanca.casasDecimais", 3);
    private static final boolean PESO_EM_GRAMAS =
            Boolean.parseBoolean(System.getProperty("kubata.pdv.balanca.pesoEmGramas", "true"));

    /** Comprimento esperado de uma etiqueta (prefixo + PLU + peso + dígito de controlo). */
    private static final int COMPRIMENTO = PREFIXO.length() + PLU_DIGITOS + PESO_DIGITOS + 1;

    private PdvBalancaParser() {
    }

    /** Verifica se o código tem a forma de uma etiqueta de balança de medida variável. */
    public static boolean pareceEtiquetaBalanca(String codigo) {
        if (codigo == null) return false;
        String c = codigo.trim();
        return c.length() == COMPRIMENTO && apenasDigitos(c) && c.startsWith(PREFIXO);
    }

    /**
     * Interpreta uma etiqueta de balança.
     *
     * @return a etiqueta (PLU + quantidade em kg) ou {@code null} se o código não for válido.
     */
    public static Etiqueta analisar(String codigo) {
        if (!pareceEtiquetaBalanca(codigo)) return null;
        String c = codigo.trim();
        int inicio = PREFIXO.length();
        String plu = c.substring(inicio, inicio + PLU_DIGITOS);
        String pesoStr = c.substring(inicio + PLU_DIGITOS, inicio + PLU_DIGITOS + PESO_DIGITOS);
        BigDecimal valor = new BigDecimal(pesoStr);
        BigDecimal quantidade = PESO_EM_GRAMAS
                ? valor.divide(BigDecimal.valueOf(1000), CASAS, RoundingMode.HALF_UP)
                : valor.setScale(CASAS, RoundingMode.HALF_UP);
        if (quantidade.signum() <= 0) return null;
        return new Etiqueta(plu, quantidade);
    }

    private static boolean apenasDigitos(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (!Character.isDigit(s.charAt(i))) return false;
        }
        return true;
    }

    private static int intProp(String chave, int padrao) {
        try {
            return Integer.parseInt(System.getProperty(chave, String.valueOf(padrao)));
        } catch (NumberFormatException e) {
            return padrao;
        }
    }
}
