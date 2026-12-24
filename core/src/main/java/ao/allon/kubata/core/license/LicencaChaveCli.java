package ao.allon.kubata.core.license;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Optional;

/**
 * Utilitário de linha de comandos (lado do fornecedor) para gerar chaves de licença
 * assinadas offline (HMAC-SHA256, formato {@code KB1.<payload>.<assinatura>}).
 *
 * <p>Uso:
 * <pre>
 *   java -cp core/target/classes ao.allon.kubata.core.license.LicencaChaveCli \
 *        &lt;EDICAO&gt; &lt;TITULAR&gt; &lt;VALIDADE|-&gt; [SEGREDO]
 * </pre>
 *
 * <ul>
 *   <li><b>EDICAO</b>   — STARTER | POS | PROFESSIONAL</li>
 *   <li><b>TITULAR</b>  — nome do cliente/entidade</li>
 *   <li><b>VALIDADE</b> — data ISO ({@code yyyy-MM-dd}) ou {@code -} para licença sem expiração</li>
 *   <li><b>SEGREDO</b>  — opcional; se omitido usa a variável de ambiente
 *       {@code KUBATA_LICENCA_SECRET} ou o valor de desenvolvimento</li>
 * </ul>
 *
 * <p>O segredo tem de ser igual ao configurado nas aplicações (propriedade
 * {@code kubata.licenca.secret}), caso contrário a chave não valida.
 */
public final class LicencaChaveCli {

    private static final String SEGREDO_DESENVOLVIMENTO = "kubata-licenca-desenvolvimento";

    private LicencaChaveCli() {
    }

    public static void main(String[] args) {
        if (args.length < 3) {
            System.err.println("Uso: LicencaChaveCli <EDICAO> <TITULAR> <VALIDADE|-> [SEGREDO]");
            System.err.println("  EDICAO   : STARTER | POS | PROFESSIONAL");
            System.err.println("  TITULAR  : nome do cliente");
            System.err.println("  VALIDADE : yyyy-MM-dd  (use - para licença sem expiração)");
            System.err.println("  SEGREDO  : opcional (senão KUBATA_LICENCA_SECRET ou valor de desenvolvimento)");
            System.exit(1);
        }

        String edicao = args[0].trim().toUpperCase();
        String titular = args[1].trim();
        String validadeArg = args[2].trim();
        String segredo = (args.length >= 4 && !args[3].isBlank()) ? args[3].trim() : segredoSistema();

        LocalDate validade = null;
        if (!"-".equals(validadeArg) && !validadeArg.isBlank()) {
            try {
                validade = LocalDate.parse(validadeArg);
            } catch (DateTimeParseException e) {
                System.err.println("Data inválida: " + validadeArg + " (esperado yyyy-MM-dd)");
                System.exit(1);
            }
        }

        String chave = LicencaChave.gerar(edicao, titular, validade, segredo);

        System.out.println("Edição   : " + edicao);
        System.out.println("Titular  : " + titular);
        System.out.println("Validade : " + (validade == null ? "sem expiração" : validade));
        System.out.println();
        System.out.println(chave);

        Optional<LicencaChave.Conteudo> verificacao = LicencaChave.validar(chave, segredo, LocalDate.now());
        System.out.println();
        System.out.println(verificacao
                .map(c -> "Chave válida: " + c.edicao() + " / " + c.titular())
                .orElse("ERRO: a chave gerada não validou."));
    }

    private static String segredoSistema() {
        String env = System.getenv("KUBATA_LICENCA_SECRET");
        return (env != null && !env.isBlank()) ? env : SEGREDO_DESENVOLVIMENTO;
    }
}
