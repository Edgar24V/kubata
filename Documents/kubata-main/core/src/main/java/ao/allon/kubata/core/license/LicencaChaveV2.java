package ao.allon.kubata.core.license;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.LocalDate;
import java.util.*;

/**
 * Motor de licenciamento assimétrico offline do Kubata (formato {@code KB2}).
 *
 * <p>Uma licença tem o formato {@code KB2.<payloadJsonBase64Url>.<assinaturaEd25519Base64Url>}:</p>
 * <ul>
 *   <li>Assinatura <b>Ed25519</b> (suportada nativamente pelo Java 21): a chave privada
 *       fica apenas no gerador do fornecedor; a aplicação embute/configura apenas a
 *       chave pública ({@code kubata.licenca.public-key} / {@code KUBATA_LICENCA_PUBLIC_KEY}).</li>
 *   <li>Payload JSON versionado com edição, módulos, limites (empresas/utilizadores),
 *       NIF, titular, tipo (perpétua/subscrição), emissão, validade e fingerprint opcional
 *       da máquina.</li>
 * </ul>
 *
 * <p>Mantém compatibilidade de leitura com o formato legado {@code KB1} (HMAC-SHA256)
 * através de {@link #validarComFallback(String, PublicKey, String, LocalDate, String)}.</p>
 */
public final class LicencaChaveV2 {

    public static final String PREFIXO = "KB2";
    public static final String ALGORITMO = "Ed25519";
    public static final String TIPO_PERPETUA = "PERPETUA";
    public static final String TIPO_SUBSCRICAO = "SUBSCRICAO";

    private static final char DELIMITADOR = '.';
    private static final ObjectMapper MAPPER = new ObjectMapper()
            .setSerializationInclusion(JsonInclude.Include.NON_NULL);

    private LicencaChaveV2() {
    }

    /** Estado resultante da validação de uma licença. */
    public enum EstadoLicenca {
        VALIDA,
        A_EXPIRAR,
        EXPIRADA,
        FINGERPRINT_INVALIDO,
        CHAVE_PUBLICA_AUSENTE,
        INVALIDA,
        SEM_LICENCA
    }

    /** Payload estruturado da licença KB2. */
    public record LicencaPayload(
            String id,
            String edicao,
            String titular,
            String nif,
            String tipo,
            LocalDate emissao,
            LocalDate validade,
            List<String> modulos,
            Integer limiteEmpresas,
            Integer limiteUtilizadores,
            String fingerprint
    ) {
        public LicencaPayload {
            id = (id == null || id.isBlank()) ? UUID.randomUUID().toString() : id.trim();
            edicao = edicao == null ? "" : edicao.trim().toUpperCase(Locale.ROOT);
            titular = titular == null ? "" : titular.trim();
            nif = (nif == null || nif.isBlank()) ? null : nif.trim();
            tipo = (tipo == null || tipo.isBlank())
                    ? (validade == null ? TIPO_PERPETUA : TIPO_SUBSCRICAO)
                    : tipo.trim().toUpperCase(Locale.ROOT);
            emissao = emissao == null ? LocalDate.now() : emissao;
            modulos = normalizarModulos(modulos);
            fingerprint = (fingerprint == null || fingerprint.isBlank())
                    ? null
                    : fingerprint.trim().toUpperCase(Locale.ROOT);
        }

        private static List<String> normalizarModulos(List<String> origem) {
            if (origem == null || origem.isEmpty()) {
                return List.of();
            }
            Set<String> unicos = new LinkedHashSet<>();
            for (String m : origem) {
                if (m != null && !m.isBlank()) {
                    unicos.add(m.trim().toUpperCase(Locale.ROOT));
                }
            }
            return List.copyOf(unicos);
        }
    }

    /** Resultado completo da validação de uma chave KB2 ou KB1. */
    public record ResultadoValidacao(
            boolean valida,
            String formato,
            EstadoLicenca estado,
            String motivo,
            LicencaPayload payload
    ) {
        public static ResultadoValidacao invalida(String formato, String motivo) {
            return new ResultadoValidacao(false, formato, EstadoLicenca.INVALIDA, motivo, null);
        }
    }

    /** DTO JSON interno sem depender de módulos Jackson para java.time. */
    private record PayloadJson(
            int v,
            String id,
            String edicao,
            String titular,
            String nif,
            String tipo,
            String emissao,
            String validade,
            List<String> modulos,
            Integer limiteEmpresas,
            Integer limiteUtilizadores,
            String fingerprint
    ) {
    }

    /** Gera um novo par de chaves Ed25519 (uso do fornecedor). */
    public static KeyPair gerarParDeChaves() {
        try {
            KeyPairGenerator gen = KeyPairGenerator.getInstance(ALGORITMO);
            return gen.generateKeyPair();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Algoritmo Ed25519 não disponível neste JVM", e);
        }
    }

    public static String codificarChavePrivada(PrivateKey privateKey) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(privateKey.getEncoded());
    }

    public static String codificarChavePublica(PublicKey publicKey) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(publicKey.getEncoded());
    }

    public static PrivateKey carregarChavePrivada(String base64Url) {
        try {
            byte[] bytes = Base64.getUrlDecoder().decode(base64Url.trim());
            KeyFactory kf = KeyFactory.getInstance(ALGORITMO);
            return kf.generatePrivate(new PKCS8EncodedKeySpec(bytes));
        } catch (Exception e) {
            throw new IllegalArgumentException("Chave privada Ed25519 inválida.", e);
        }
    }

    public static PublicKey carregarChavePublica(String base64Url) {
        try {
            byte[] bytes = Base64.getUrlDecoder().decode(base64Url.trim());
            KeyFactory kf = KeyFactory.getInstance(ALGORITMO);
            return kf.generatePublic(new X509EncodedKeySpec(bytes));
        } catch (Exception e) {
            throw new IllegalArgumentException("Chave pública Ed25519 inválida.", e);
        }
    }

    /** Assina e gera uma chave de licença no formato {@code KB2}. */
    public static String gerar(LicencaPayload payload, PrivateKey privateKey) {
        Objects.requireNonNull(payload, "Payload da licença é obrigatório");
        Objects.requireNonNull(privateKey, "Chave privada é obrigatória");
        if (payload.edicao().isBlank()) {
            throw new IllegalArgumentException("Edição da licença é obrigatória.");
        }

        PayloadJson dto = new PayloadJson(
                2,
                payload.id(),
                payload.edicao(),
                payload.titular(),
                payload.nif(),
                payload.tipo(),
                payload.emissao() == null ? null : payload.emissao().toString(),
                payload.validade() == null ? null : payload.validade().toString(),
                payload.modulos().isEmpty() ? null : payload.modulos(),
                payload.limiteEmpresas(),
                payload.limiteUtilizadores(),
                payload.fingerprint()
        );

        try {
            byte[] payloadBytes = MAPPER.writeValueAsBytes(dto);
            byte[] assinatura = assinar(payloadBytes, privateKey);
            Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
            return PREFIXO + DELIMITADOR
                    + encoder.encodeToString(payloadBytes) + DELIMITADOR
                    + encoder.encodeToString(assinatura);
        } catch (Exception e) {
            throw new IllegalStateException("Falha ao gerar licença KB2", e);
        }
    }

    /** Valida uma chave {@code KB2} com chave pública Ed25519. */
    public static ResultadoValidacao validar(String chave,
                                             PublicKey publicKey,
                                             LocalDate hoje,
                                             String fingerprintLocal) {
        if (chave == null || chave.isBlank()) {
            return new ResultadoValidacao(false, null, EstadoLicenca.SEM_LICENCA, "Nenhuma chave fornecida.", null);
        }
        String[] partes = chave.trim().split("\\" + DELIMITADOR);
        if (partes.length != 3 || !PREFIXO.equals(partes[0])) {
            return ResultadoValidacao.invalida(partes[0], "Formato de chave KB2 inválido.");
        }
        if (publicKey == null) {
            return new ResultadoValidacao(false, PREFIXO, EstadoLicenca.CHAVE_PUBLICA_AUSENTE,
                    "Chave pública Ed25519 não configurada (kubata.licenca.public-key).", null);
        }

        Base64.Decoder decoder = Base64.getUrlDecoder();
        byte[] payloadBytes;
        byte[] assinaturaBytes;
        try {
            payloadBytes = decoder.decode(partes[1]);
            assinaturaBytes = decoder.decode(partes[2]);
        } catch (IllegalArgumentException e) {
            return ResultadoValidacao.invalida(PREFIXO, "Conteúdo Base64URL corrompido.");
        }

        if (!verificar(payloadBytes, assinaturaBytes, publicKey)) {
            return ResultadoValidacao.invalida(PREFIXO, "Assinatura digital Ed25519 inválida.");
        }

        LicencaPayload payload;
        try {
            PayloadJson dto = MAPPER.readValue(payloadBytes, PayloadJson.class);
            if (dto.edicao() == null || dto.edicao().isBlank()) {
                return ResultadoValidacao.invalida(PREFIXO, "Payload sem edição definida.");
            }
            LocalDate emissao = (dto.emissao() == null || dto.emissao().isBlank())
                    ? null
                    : LocalDate.parse(dto.emissao());
            LocalDate validade = (dto.validade() == null || dto.validade().isBlank())
                    ? null
                    : LocalDate.parse(dto.validade());
            payload = new LicencaPayload(
                    dto.id(),
                    dto.edicao(),
                    dto.titular(),
                    dto.nif(),
                    dto.tipo(),
                    emissao,
                    validade,
                    dto.modulos(),
                    dto.limiteEmpresas(),
                    dto.limiteUtilizadores(),
                    dto.fingerprint()
            );
        } catch (Exception e) {
            return ResultadoValidacao.invalida(PREFIXO, "Payload JSON inválido ou corrompido.");
        }

        LocalDate referencia = hoje == null ? LocalDate.now() : hoje;
        if (payload.validade() != null && payload.validade().isBefore(referencia)) {
            return new ResultadoValidacao(false, PREFIXO, EstadoLicenca.EXPIRADA,
                    "Licença expirada em " + payload.validade() + ".", payload);
        }

        if (payload.fingerprint() != null && fingerprintLocal != null && !fingerprintLocal.isBlank()) {
            if (!payload.fingerprint().equalsIgnoreCase(fingerprintLocal.trim())) {
                return new ResultadoValidacao(false, PREFIXO, EstadoLicenca.FINGERPRINT_INVALIDO,
                        "Licença vinculada a outra máquina (" + payload.fingerprint() + ").", payload);
            }
        }

        EstadoLicenca estado = (payload.validade() != null && !payload.validade().isAfter(referencia.plusDays(30)))
                ? EstadoLicenca.A_EXPIRAR
                : EstadoLicenca.VALIDA;
        return new ResultadoValidacao(true, PREFIXO, estado, "Licença KB2 válida.", payload);
    }

    /**
     * Valida uma chave aceitando {@code KB2} (Ed25519) e mantendo compatibilidade
     * com o formato legado {@code KB1} (HMAC-SHA256).
     */
    public static ResultadoValidacao validarComFallback(String chave,
                                                        PublicKey publicKey,
                                                        String segredoLegacyKb1,
                                                        LocalDate hoje,
                                                        String fingerprintLocal) {
        if (chave == null || chave.isBlank()) {
            return new ResultadoValidacao(false, null, EstadoLicenca.SEM_LICENCA, "Nenhuma chave fornecida.", null);
        }
        String limpa = chave.trim();
        if (limpa.startsWith(PREFIXO + DELIMITADOR)) {
            return validar(limpa, publicKey, hoje, fingerprintLocal);
        }
        if (limpa.startsWith(LicencaChave.PREFIXO + DELIMITADOR)) {
            Optional<LicencaChave.Conteudo> legado = LicencaChave.validar(limpa, segredoLegacyKb1, hoje);
            if (legado.isEmpty()) {
                return ResultadoValidacao.invalida(LicencaChave.PREFIXO,
                        "Chave legada KB1 inválida ou expirada.");
            }
            LicencaChave.Conteudo c = legado.get();
            LicencaPayload payload = new LicencaPayload(
                    null,
                    c.edicao(),
                    c.titular(),
                    null,
                    c.validade() == null ? TIPO_PERPETUA : TIPO_SUBSCRICAO,
                    null,
                    c.validade(),
                    List.of(),
                    null,
                    null,
                    null
            );
            LocalDate referencia = hoje == null ? LocalDate.now() : hoje;
            EstadoLicenca estado = (c.validade() != null && !c.validade().isAfter(referencia.plusDays(30)))
                    ? EstadoLicenca.A_EXPIRAR
                    : EstadoLicenca.VALIDA;
            return new ResultadoValidacao(true, LicencaChave.PREFIXO, estado,
                    "Chave legada KB1 válida (recomendado migrar para KB2 Ed25519).", payload);
        }
        return ResultadoValidacao.invalida("DESCONHECIDO", "Prefixo de chave não reconhecido (esperado KB2 ou KB1).");
    }

    /**
     * Calcula um identificador estável e legível da máquina local
     * no formato {@code XXXX-XXXX-XXXX-XXXX} (SHA-256 truncado).
     */
    public static String fingerprintMaquina() {
        try {
            String host = "";
            try {
                host = java.net.InetAddress.getLocalHost().getHostName();
            } catch (Exception ignored) {
                host = System.getenv().getOrDefault("COMPUTERNAME",
                        System.getenv().getOrDefault("HOSTNAME", "unknown"));
            }
            String raw = host + "|"
                    + System.getProperty("os.name", "") + "|"
                    + System.getProperty("os.arch", "") + "|"
                    + System.getProperty("user.name", "");
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(raw.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(16);
            for (int i = 0; i < 8; i++) {
                hex.append(String.format("%02X", digest[i]));
            }
            return hex.substring(0, 4) + "-" + hex.substring(4, 8) + "-"
                    + hex.substring(8, 12) + "-" + hex.substring(12, 16);
        } catch (Exception e) {
            return "0000-0000-0000-0000";
        }
    }

    private static byte[] assinar(byte[] dados, PrivateKey privateKey) throws GeneralSecurityException {
        Signature sig = Signature.getInstance(ALGORITMO);
        sig.initSign(privateKey);
        sig.update(dados);
        return sig.sign();
    }

    private static boolean verificar(byte[] dados, byte[] assinatura, PublicKey publicKey) {
        try {
            Signature sig = Signature.getInstance(ALGORITMO);
            sig.initVerify(publicKey);
            sig.update(dados);
            return sig.verify(assinatura);
        } catch (GeneralSecurityException e) {
            return false;
        }
    }
}
