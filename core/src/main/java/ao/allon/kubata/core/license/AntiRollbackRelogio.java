package ao.allon.kubata.core.license;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.HexFormat;

/**
 * Proteção básica contra retrocesso (rollback) do relógio do sistema.
 *
 * <p>Mantém a maior data observada num ficheiro local leve com checksum SHA-256.
 * Se a data atual do sistema recuar mais de {@link #TOLERANCIA_DIAS} dia(s) face
 * à última data vista, sinaliza potencial adulteração do relógio — sem exigir
 * migrações de base de dados nem bloquear o arranque se o caminho não for gravável.</p>
 */
@Component
public class AntiRollbackRelogio {

    /** Tolerância para ajustes de fuso horário ou horário de verão. */
    public static final int TOLERANCIA_DIAS = 1;
    private static final String SEPARADOR = "|";
    private static final String SALT = "kubata-clock-v1";

    private final Path ficheiroEstado;

    /** Resultado da verificação de integridade do relógio. */
    public record Resultado(boolean valido, boolean relogioRecuado, LocalDate ultimaDataVista, String mensagem) {
    }

    @Autowired
    public AntiRollbackRelogio(
            @Value("${kubata.licenca.clock-state-path:${user.home}/.kubata/license-clock.state}") String caminho) {
        this(Path.of(caminho));
    }

    public AntiRollbackRelogio(Path ficheiroEstado) {
        this.ficheiroEstado = ficheiroEstado;
    }

    /**
     * Verifica se {@code hoje} não recuou face à última data observada e, se avançou,
     * atualiza o registo persistido.
     */
    public synchronized Resultado verificarERegistar(LocalDate hoje) {
        LocalDate referencia = hoje == null ? LocalDate.now() : hoje;
        LocalDate ultima = lerUltimaData();

        if (ultima == null) {
            gravarUltimaData(referencia);
            return new Resultado(true, false, referencia, "Relógio registado.");
        }

        if (referencia.isBefore(ultima.minusDays(TOLERANCIA_DIAS))) {
            return new Resultado(
                    false,
                    true,
                    ultima,
                    "Possível retrocesso do relógio detectado (data atual " + referencia
                            + " anterior à última data vista " + ultima + ")."
            );
        }

        if (referencia.isAfter(ultima)) {
            gravarUltimaData(referencia);
            return new Resultado(true, false, referencia, "Relógio verificado.");
        }

        return new Resultado(true, false, ultima, "Relógio verificado.");
    }

    /** Consulta apenas a última data registada, sem alterar o ficheiro. */
    public synchronized LocalDate lerUltimaData() {
        try {
            if (ficheiroEstado == null || !Files.isRegularFile(ficheiroEstado)) {
                return null;
            }
            String conteudo = Files.readString(ficheiroEstado, StandardCharsets.UTF_8).trim();
            int idx = conteudo.indexOf(SEPARADOR);
            if (idx <= 0) {
                return null;
            }
            String dataStr = conteudo.substring(0, idx).trim();
            String hashLido = conteudo.substring(idx + 1).trim();
            if (!calcularHash(dataStr).equalsIgnoreCase(hashLido)) {
                return null;
            }
            return LocalDate.parse(dataStr);
        } catch (Exception e) {
            return null;
        }
    }

    private void gravarUltimaData(LocalDate data) {
        try {
            if (ficheiroEstado == null) {
                return;
            }
            Path dir = ficheiroEstado.getParent();
            if (dir != null && !Files.exists(dir)) {
                Files.createDirectories(dir);
            }
            String dataStr = data.toString();
            String linha = dataStr + SEPARADOR + calcularHash(dataStr);
            Files.writeString(ficheiroEstado, linha, StandardCharsets.UTF_8);
        } catch (Exception ignored) {
            // Ambiente restrito (ex.: sandbox ou sistema de ficheiros só leitura): não falha o arranque.
        }
    }

    private String calcularHash(String dataStr) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest((dataStr + ":" + SALT).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 não disponível", e);
        }
    }
}
