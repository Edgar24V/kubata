package ao.allon.kubata.pdvservice.perifericos;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Interpretação de tramas de texto emitidas por balanças ligadas por porta série.
 *
 * <p>Formato por defeito: extrai o último token numérico da linha (o peso).
 * Muitas balanças emitem linhas como {@code "ST,GS,+  1.250kg"} ou
 * {@code "1.250"} terminadas em {@code \n}.</p>
 *
 * <p>Propriedade opcional {@code kubata.pdv.balanca.regex}: quando definida, é
 * usada para extrair o peso do primeiro grupo de captura (ponto ou vírgula como
 * separador decimal).</p>
 */
public final class PdvBalancaProtocolo {

    private static final Pattern NUMEROS = Pattern.compile("-?\\d+(?:[.,]\\d+)?");

    private PdvBalancaProtocolo() {
    }

    /** Extrai o peso (kg) de uma linha, ou {@link Optional#empty()} se não houver leitura válida. */
    public static Optional<BigDecimal> interpretar(String linha) {
        if (linha == null) return Optional.empty();
        String s = linha.trim();
        if (s.isEmpty()) return Optional.empty();

        String regex = System.getProperty("kubata.pdv.balanca.regex");
        if (regex != null && !regex.isBlank()) {
            Matcher m = Pattern.compile(regex).matcher(s);
            if (m.find()) {
                BigDecimal v = converter(m.group(m.groupCount() >= 1 ? 1 : 0));
                if (v != null && v.signum() > 0) return Optional.of(v);
            }
            return Optional.empty();
        }

        // Por defeito: último token numérico da linha é o peso.
        Matcher m = NUMEROS.matcher(s);
        BigDecimal ultimo = null;
        while (m.find()) {
            BigDecimal v = converter(m.group());
            if (v != null) ultimo = v;
        }
        if (ultimo != null && ultimo.signum() > 0) return Optional.of(ultimo);
        return Optional.empty();
    }

    private static BigDecimal converter(String token) {
        if (token == null) return null;
        try {
            return new BigDecimal(token.trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
