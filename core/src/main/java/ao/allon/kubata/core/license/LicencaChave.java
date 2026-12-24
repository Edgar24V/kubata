package ao.allon.kubata.core.license;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.Base64;
import java.util.Locale;
import java.util.Optional;

/**
 * Codificação e verificação de chaves de licença assinadas (formato {@code KB1}).
 *
 * <p>Uma chave tem o formato {@code KB1.<payload>.<assinatura>}:</p>
 * <ul>
 *   <li>{@code payload} = Base64URL({@code EDICAO~titular~validade}) — validade em ISO-8601
 *       ({@code yyyy-MM-dd}) ou vazio para licença sem expiração;</li>
 *   <li>{@code assinatura} = Base64URL(HMAC-SHA256(payload, segredo)).</li>
 * </ul>
 *
 * <p>O segredo é partilhado entre o gerador (fornecedor) e a aplicação, configurável por
 * {@code kubata.licenca.secret} / variável de ambiente {@code KUBATA_LICENCA_SECRET}.
 * A verificação é feita localmente (offline), sem dependência de servidor externo.</p>
 */
public final class LicencaChave {

    public static final String PREFIXO = "KB1";

    private static final String SEPARADOR = "~";
    private static final char DELIMITADOR = '.';
    private static final String ALGORITMO = "HmacSHA256";

    private LicencaChave() {
    }

    /** Conteúdo validado de uma chave de licença. */
    public record Conteudo(String edicao, String titular, LocalDate validade) {
    }

    /**
     * Gera uma chave de licença assinada.
     *
     * @param edicao   edição do produto (STARTER / POS / PROFESSIONAL)
     * @param titular  nome do titular (opcional)
     * @param validade data de expiração (opcional; {@code null} = sem expiração)
     * @param segredo  segredo partilhado para assinatura
     */
    public static String gerar(String edicao, String titular, LocalDate validade, String segredo) {
        String edicaoNormalizada = edicao == null ? "" : edicao.trim().toUpperCase(Locale.ROOT);
        String titularNormalizado = titular == null ? "" : titular.trim().replace(SEPARADOR, " ");
        String payload = edicaoNormalizada + SEPARADOR + titularNormalizado + SEPARADOR
                + (validade == null ? "" : validade.toString());
        Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
        return PREFIXO + DELIMITADOR
                + encoder.encodeToString(payload.getBytes(StandardCharsets.UTF_8)) + DELIMITADOR
                + encoder.encodeToString(assinar(payload, segredo));
    }

    /**
     * Valida uma chave de licença e devolve o seu conteúdo.
     *
     * @param chave   chave a validar
     * @param segredo segredo partilhado para assinatura
     * @param hoje    data considerada "hoje" para verificar a expiração
     * @return conteúdo validado, ou {@link Optional#empty()} se a chave for inválida/ilegível/expirada
     */
    public static Optional<Conteudo> validar(String chave, String segredo, LocalDate hoje) {
        if (chave == null || chave.isBlank()) {
            return Optional.empty();
        }
        String[] partes = chave.trim().split("\\" + DELIMITADOR);
        if (partes.length != 3 || !PREFIXO.equals(partes[0])) {
            return Optional.empty();
        }

        Base64.Decoder decoder = Base64.getUrlDecoder();
        String payload;
        byte[] assinaturaLida;
        try {
            payload = new String(decoder.decode(partes[1]), StandardCharsets.UTF_8);
            assinaturaLida = decoder.decode(partes[2]);
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }

        if (!MessageDigest.isEqual(assinar(payload, segredo), assinaturaLida)) {
            return Optional.empty();
        }

        String[] campos = payload.split(SEPARADOR, -1);
        if (campos.length != 3 || campos[0].isBlank()) {
            return Optional.empty();
        }

        LocalDate validade;
        try {
            validade = campos[2].isBlank() ? null : LocalDate.parse(campos[2]);
        } catch (RuntimeException e) {
            return Optional.empty();
        }
        if (validade != null && validade.isBefore(hoje)) {
            return Optional.empty();
        }
        return Optional.of(new Conteudo(campos[0], campos[1], validade));
    }

    private static byte[] assinar(String payload, String segredo) {
        try {
            Mac mac = Mac.getInstance(ALGORITMO);
            mac.init(new SecretKeySpec(
                    (segredo == null ? "" : segredo).getBytes(StandardCharsets.UTF_8), ALGORITMO));
            return mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException("Falha ao assinar a chave de licença", e);
        }
    }
}
