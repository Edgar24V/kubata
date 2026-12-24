package ao.allon.kubata.core.license;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Utilitário de linha de comandos (lado do fornecedor) para o sistema de
 * licenciamento assimétrico Kubata ({@code KB2}, Ed25519).
 *
 * <p>Subcomandos:</p>
 * <ul>
 *   <li>{@code gerar-chaves} — cria um novo par de chaves Ed25519 (privada + pública)</li>
 *   <li>{@code fingerprint} — mostra o identificador da máquina local</li>
 *   <li>{@code gerar <EDICAO> <TITULAR> <VALIDADE|-> [opções]} — assina uma licença KB2</li>
 *   <li>{@code verificar <CHAVE_OU_FICHEIRO.lic> [CHAVE_PUBLICA]} — verifica uma licença KB2</li>
 * </ul>
 *
 * <p>Opções para {@code gerar}:</p>
 * <ul>
 *   <li>{@code --private-key=<b64>} (ou variável {@code KUBATA_LICENCA_PRIVATE_KEY})</li>
 *   <li>{@code --nif=<nif>}</li>
 *   <li>{@code --modulos=VENDAS,POS,STOCK}</li>
 *   <li>{@code --empresas=<n>}</li>
 *   <li>{@code --utilizadores=<n>}</li>
 *   <li>{@code --fingerprint=<XXXX-XXXX-XXXX-XXXX>}</li>
 *   <li>{@code --out=<ficheiro.lic>}</li>
 * </ul>
 */
public final class LicencaChaveV2Cli {

    private LicencaChaveV2Cli() {
    }

    public static void main(String[] args) throws IOException {
        if (args.length == 0) {
            imprimirUso();
            System.exit(1);
        }

        String comando = args[0].trim().toLowerCase(Locale.ROOT);
        switch (comando) {
            case "gerar-chaves" -> gerarChaves();
            case "fingerprint" -> System.out.println("Fingerprint local: " + LicencaChaveV2.fingerprintMaquina());
            case "gerar" -> gerarLicenca(args);
            case "verificar" -> verificarLicenca(args);
            default -> {
                System.err.println("Comando desconhecido: " + comando);
                imprimirUso();
                System.exit(1);
            }
        }
    }

    private static void gerarChaves() {
        KeyPair par = LicencaChaveV2.gerarParDeChaves();
        System.out.println("=== Par de chaves Ed25519 (Kubata KB2) ===");
        System.out.println("CHAVE PRIVADA (guardar EM SEGREDO no fornecedor — NUNCA incluir na app!):");
        System.out.println(LicencaChaveV2.codificarChavePrivada(par.getPrivate()));
        System.out.println();
        System.out.println("CHAVE PÚBLICA (configurar em kubata.licenca.public-key / KUBATA_LICENCA_PUBLIC_KEY):");
        System.out.println(LicencaChaveV2.codificarChavePublica(par.getPublic()));
    }

    private static void gerarLicenca(String[] args) throws IOException {
        if (args.length < 4) {
            System.err.println("Uso: LicencaChaveV2Cli gerar <EDICAO> <TITULAR> <VALIDADE|-> [opções]");
            System.exit(1);
        }
        String edicao = args[1].trim().toUpperCase(Locale.ROOT);
        String titular = args[2].trim();
        LocalDate validade = parseValidade(args[3].trim());

        String privateKeyB64 = System.getenv("KUBATA_LICENCA_PRIVATE_KEY");
        String nif = null;
        String fingerprint = null;
        Integer limiteEmpresas = null;
        Integer limiteUtilizadores = null;
        List<String> modulos = new ArrayList<>();
        String outFile = null;

        for (int i = 4; i < args.length; i++) {
            String opt = args[i];
            if (opt.startsWith("--private-key=")) {
                privateKeyB64 = opt.substring("--private-key=".length()).trim();
            } else if (opt.startsWith("--nif=")) {
                nif = opt.substring("--nif=".length()).trim();
            } else if (opt.startsWith("--modulos=")) {
                String raw = opt.substring("--modulos=".length()).trim();
                if (!raw.isBlank()) {
                    Arrays.stream(raw.split(","))
                            .map(String::trim)
                            .filter(s -> !s.isBlank())
                            .forEach(modulos::add);
                }
            } else if (opt.startsWith("--empresas=")) {
                limiteEmpresas = Integer.parseInt(opt.substring("--empresas=".length()).trim());
            } else if (opt.startsWith("--utilizadores=")) {
                limiteUtilizadores = Integer.parseInt(opt.substring("--utilizadores=".length()).trim());
            } else if (opt.startsWith("--fingerprint=")) {
                fingerprint = opt.substring("--fingerprint=".length()).trim();
            } else if (opt.startsWith("--out=")) {
                outFile = opt.substring("--out=".length()).trim();
            }
        }

        if (privateKeyB64 == null || privateKeyB64.isBlank()) {
            System.err.println("ERRO: chave privada não fornecida (--private-key=... ou KUBATA_LICENCA_PRIVATE_KEY).");
            System.exit(1);
        }

        PrivateKey privateKey = LicencaChaveV2.carregarChavePrivada(privateKeyB64);
        LicencaChaveV2.LicencaPayload payload = new LicencaChaveV2.LicencaPayload(
                null,
                edicao,
                titular,
                nif,
                validade == null ? LicencaChaveV2.TIPO_PERPETUA : LicencaChaveV2.TIPO_SUBSCRICAO,
                LocalDate.now(),
                validade,
                modulos,
                limiteEmpresas,
                limiteUtilizadores,
                fingerprint
        );

        String token = LicencaChaveV2.gerar(payload, privateKey);
        if (outFile != null && !outFile.isBlank()) {
            Files.writeString(Path.of(outFile), token + System.lineSeparator(), StandardCharsets.UTF_8);
            System.out.println("Ficheiro de licença gravado em: " + outFile);
        }
        System.out.println("ID       : " + payload.id());
        System.out.println("Edição   : " + payload.edicao());
        System.out.println("Titular  : " + payload.titular());
        System.out.println("Tipo     : " + payload.tipo());
        System.out.println("Validade : " + (validade == null ? "sem expiração" : validade));
        if (!payload.modulos().isEmpty()) {
            System.out.println("Módulos  : " + String.join(", ", payload.modulos()));
        }
        if (fingerprint != null) {
            System.out.println("Máquina  : " + fingerprint);
        }
        System.out.println();
        System.out.println(token);
    }

    private static void verificarLicenca(String[] args) throws IOException {
        if (args.length < 2) {
            System.err.println("Uso: LicencaChaveV2Cli verificar <CHAVE_OU_FICHEIRO.lic> [CHAVE_PUBLICA]");
            System.exit(1);
        }
        String input = args[1].trim();
        Path possivelFicheiro = Path.of(input);
        String chave = Files.isRegularFile(possivelFicheiro)
                ? Files.readString(possivelFicheiro, StandardCharsets.UTF_8).trim()
                : input;

        String publicKeyB64 = args.length >= 3
                ? args[2].trim()
                : System.getenv("KUBATA_LICENCA_PUBLIC_KEY");
        if (publicKeyB64 == null || publicKeyB64.isBlank()) {
            System.err.println("ERRO: chave pública não fornecida (arg ou KUBATA_LICENCA_PUBLIC_KEY).");
            System.exit(1);
        }

        PublicKey publicKey = LicencaChaveV2.carregarChavePublica(publicKeyB64);
        LicencaChaveV2.ResultadoValidacao res = LicencaChaveV2.validar(
                chave, publicKey, LocalDate.now(), LicencaChaveV2.fingerprintMaquina());
        System.out.println("Válida  : " + res.valida());
        System.out.println("Estado  : " + res.estado());
        System.out.println("Motivo  : " + res.motivo());
        if (res.payload() != null) {
            System.out.println("Edição  : " + res.payload().edicao());
            System.out.println("Titular : " + res.payload().titular());
            System.out.println("Validade: " + (res.payload().validade() == null ? "sem expiração" : res.payload().validade()));
            if (!res.payload().modulos().isEmpty()) {
                System.out.println("Módulos : " + String.join(", ", res.payload().modulos()));
            }
        }
    }

    private static LocalDate parseValidade(String arg) {
        if ("-".equals(arg) || arg.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(arg);
        } catch (DateTimeParseException e) {
            System.err.println("Data inválida: " + arg + " (esperado yyyy-MM-dd ou -)");
            System.exit(1);
            return null;
        }
    }

    private static void imprimirUso() {
        System.err.println("Uso: LicencaChaveV2Cli <gerar-chaves|fingerprint|gerar|verificar> ...");
    }
}
