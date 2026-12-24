package ao.allon.kubata.pdvservice.perifericos.tpa;

import ao.allon.kubata.pdvservice.service.PdvTpaService;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.Locale;

/**
 * Protocolo de texto genérico de comunicação com o TPA.
 *
 * <p>Formato por defeito (terminador {@code \n}):
 * <pre>
 *   pedido  →  VENDA;&lt;valor&gt;;&lt;bandeira&gt;
 *   resposta→  APROVADO;&lt;autorizacao&gt;;&lt;nsu&gt;;&lt;bandeira&gt;
 *              RECUSADO;&lt;motivo&gt;
 * </pre>
 *
 * <p>É um protocolo simples e configurável: os terminais reais (ou o middleware
 * do adquirente) podem ser adaptados ajustando a trama ou implementando um novo
 * {@link TpaDriver}.</p>
 */
public final class TpaProtocolo {

    public static final char TERMINADOR = '\n';
    private static final int LIMITE_RESPOSTA = 1024;

    private TpaProtocolo() {
    }

    /** Monta a trama de pedido de pagamento. */
    public static String montarPedido(BigDecimal valor, String bandeira) {
        BigDecimal v = valor.setScale(2, RoundingMode.HALF_UP);
        String b = (bandeira == null || bandeira.isBlank()) ? "MULTICAIXA" : bandeira.trim();
        return "VENDA;" + v.toPlainString() + ";" + b + TERMINADOR;
    }

    /** Lê da ligação até ao terminador (ou timeout), devolvendo a linha sem o terminador. */
    public static String lerAteTerminador(InputStream in, int timeoutMs) throws IOException {
        StringBuilder sb = new StringBuilder();
        long limite = System.currentTimeMillis() + Math.max(1000, timeoutMs);
        while (System.currentTimeMillis() < limite && sb.length() < LIMITE_RESPOSTA) {
            int c = in.read();
            if (c < 0) {
                if (sb.length() > 0) break;
                continue;
            }
            if (c == TERMINADOR || c == '\r') break;
            sb.append((char) c);
        }
        return sb.toString();
    }

    /** Interpreta a resposta do terminal numa {@link PdvTpaService.Transacao}. */
    public static PdvTpaService.Transacao interpretarResposta(String resposta, BigDecimal valor, String bandeira) {
        String linha = resposta == null ? "" : resposta.trim();
        if (linha.isEmpty()) {
            return recusada(valor, bandeira, "Sem resposta do terminal de cartão.");
        }
        String[] partes = linha.split(";");
        String estado = partes[0].trim().toUpperCase(Locale.ROOT);
        if (estado.equals("APROVADO") || estado.equals("APROVADA") || estado.equals("OK")) {
            String autorizacao = campo(partes, 1);
            String nsu = campo(partes, 2);
            String band = campo(partes, 3) != null ? campo(partes, 3) : bandeira;
            return new PdvTpaService.Transacao(autorizacao, nsu, band, valor, true,
                    "Pagamento aprovado pelo terminal.");
        }
        String motivo = partes.length > 1
                ? String.join(" ", Arrays.copyOfRange(partes, 1, partes.length)).trim()
                : "Transação recusada pelo terminal.";
        return recusada(valor, bandeira, motivo.isBlank() ? "Transação recusada pelo terminal." : motivo);
    }

    /** Cria uma transação não aprovada com o motivo indicado. */
    public static PdvTpaService.Transacao recusada(BigDecimal valor, String bandeira, String motivo) {
        return new PdvTpaService.Transacao(null, null, bandeira, valor, false, motivo);
    }

    private static String campo(String[] partes, int indice) {
        return partes.length > indice && !partes[indice].isBlank() ? partes[indice].trim() : null;
    }
}
