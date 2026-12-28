package ao.allon.kubata.faturacao.util;

import java.util.Locale;

/**
 * Validação de NIF e telefone segundo as normas actuais de Angola (AGT).
 *
 * <p>Formatos aceites:</p>
 * <ul>
 *   <li><b>Consumidor Final:</b> {@code 999999999} (9 dígitos).</li>
 *   <li><b>Pessoa Colectiva (Empresa):</b> 10 dígitos numéricos (ex.: {@code 5419999991}, {@code 5000123456}).</li>
 *   <li><b>Pessoa Singular (BI / NIF pessoal):</b> 14 caracteres no formato do BI angolano
 *       ({@code 9 dígitos + 2 letras + 3 dígitos}, ex.: {@code 001234567LA042})
 *       ou 10 dígitos numéricos.</li>
 * </ul>
 */
public class AngolaValidationUtils {

    public static final String CONSUMIDOR_FINAL_NIF = "999999999";

    /** Padrão oficial do Bilhete de Identidade de Angola (usado como NIF de pessoa singular). */
    private static final String REGEX_BI_SINGULAR = "^\\d{9}[A-Z]{2}\\d{3}$";

    /** Padrão de NIF numérico de 10 dígitos (empresa ou singular). */
    private static final String REGEX_NIF_10_DIGITOS = "^\\d{10}$";

    /** Padrão de NIF empresarial legado (9 dígitos, desde que não seja tudo igual excepto 999999999). */
    private static final String REGEX_NIF_9_DIGITOS = "^\\d{9}$";

    public enum TipoNif {
        CONSUMIDOR_FINAL("Consumidor Final"),
        EMPRESA("Pessoa Colectiva (Empresa)"),
        PESSOA_SINGULAR("Pessoa Singular (BI/NIF)"),
        INVALIDO("Inválido");

        private final String descricao;

        TipoNif(String descricao) {
            this.descricao = descricao;
        }

        public String getDescricao() {
            return descricao;
        }
    }

    public static boolean isValidNif(String nif) {
        return validateNifMessage(nif) == null;
    }

    /** Valida especificamente NIF de empresa (pessoa colectiva). */
    public static boolean isValidEmpresaNif(String nif) {
        return validateEmpresaNifMessage(nif) == null;
    }

    /** Valida especificamente NIF de pessoa singular (BI de 14 caracteres ou 10 dígitos). */
    public static boolean isValidPessoaSingularNif(String nif) {
        return validatePessoaSingularNifMessage(nif) == null;
    }

    public static String validateEmpresaNifMessage(String nif) {
        String clean = cleanNif(nif);
        if (clean == null || clean.isEmpty()) {
            return "NIF da empresa é obrigatório.";
        }
        if (clean.matches(REGEX_NIF_10_DIGITOS) && !isAllSameDigit(clean)) {
            return null;
        }
        if (clean.matches(REGEX_NIF_9_DIGITOS) && !isAllSameDigit(clean)) {
            return null;
        }
        return "NIF de empresa inválido. Deve conter 10 dígitos numéricos (ex.: 5419999991).";
    }

    public static String validatePessoaSingularNifMessage(String nif) {
        String clean = cleanNif(nif);
        if (clean == null || clean.isEmpty()) {
            return "NIF / BI da pessoa singular é obrigatório.";
        }
        if (CONSUMIDOR_FINAL_NIF.equals(clean)) {
            return null;
        }
        if (clean.matches(REGEX_BI_SINGULAR)) {
            return null;
        }
        if (clean.matches(REGEX_NIF_10_DIGITOS) && !isAllSameDigit(clean)) {
            return null;
        }
        return "NIF de pessoa singular inválido. Use o n.º do BI (14 caracteres, ex.: 001234567LA042) ou 10 dígitos numéricos.";
    }

    public static String validateNifMessage(String nif) {
        String clean = cleanNif(nif);
        if (clean == null || clean.isEmpty()) {
            return "NIF é obrigatório.";
        }
        if (CONSUMIDOR_FINAL_NIF.equals(clean)) {
            return null;
        }
        if (clean.matches(REGEX_BI_SINGULAR)) {
            return null;
        }
        if (clean.matches(REGEX_NIF_10_DIGITOS)) {
            if (isAllSameDigit(clean)) {
                return "NIF inválido: não pode conter apenas o mesmo algarismo repetido.";
            }
            return null;
        }
        if (clean.matches(REGEX_NIF_9_DIGITOS) && !isAllSameDigit(clean)) {
            return null;
        }
        return "NIF inválido segundo as normas angolanas (AGT). "
                + "Use 10 dígitos numéricos (empresa/singular), BI de 14 caracteres (ex.: 001234567LA042) ou 999999999 (Consumidor Final).";
    }

    public static TipoNif classificarNif(String nif) {
        String clean = cleanNif(nif);
        if (clean == null || clean.isEmpty()) {
            return TipoNif.INVALIDO;
        }
        if (CONSUMIDOR_FINAL_NIF.equals(clean)) {
            return TipoNif.CONSUMIDOR_FINAL;
        }
        if (clean.matches(REGEX_BI_SINGULAR)) {
            return TipoNif.PESSOA_SINGULAR;
        }
        if ((clean.matches(REGEX_NIF_10_DIGITOS) || clean.matches(REGEX_NIF_9_DIGITOS)) && !isAllSameDigit(clean)) {
            return clean.startsWith("5") ? TipoNif.EMPRESA : TipoNif.PESSOA_SINGULAR;
        }
        return TipoNif.INVALIDO;
    }

    /** Remove espaços, pontos, hífens e barras, preservando letras (BI) em maiúsculas. */
    public static String cleanNif(String nif) {
        if (nif == null) {
            return null;
        }
        String cleaned = nif.trim().toUpperCase(Locale.ROOT).replaceAll("[\\s.\\-\\/]", "");
        return cleaned.isEmpty() ? null : cleaned;
    }

    public static String normalizeNif(String nif) {
        return cleanNif(nif);
    }

    public static String formatNif(String nif) {
        String clean = cleanNif(nif);
        if (clean == null) {
            return nif;
        }
        if (clean.length() == 10 && clean.matches("\\d{10}")) {
            return clean.substring(0, 3) + " " + clean.substring(3, 6) + " " + clean.substring(6);
        }
        return clean;
    }

    private static boolean isAllSameDigit(String s) {
        if (s == null || s.isEmpty()) {
            return true;
        }
        char first = s.charAt(0);
        for (int i = 1; i < s.length(); i++) {
            if (s.charAt(i) != first) {
                return false;
            }
        }
        return true;
    }

    public static boolean isValidTelefone(String telefone) {
        if (telefone == null || telefone.trim().isEmpty()) return false;
        String clean = telefone.replaceAll("\\D", "");
        return clean.length() == 9 && clean.startsWith("9");
    }
}
