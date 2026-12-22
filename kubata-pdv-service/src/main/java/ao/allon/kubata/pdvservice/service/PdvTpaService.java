package ao.allon.kubata.pdvservice.service;

import ao.allon.kubata.faturacao.domain.enums.MetodoPagamento;
import ao.allon.kubata.faturacao.service.AuditLogService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Integração com o terminal de pagamento automático (TPA / PIN pad).
 *
 * <p>Abstrai a comunicação com o terminal de cartão. O modo de funcionamento é
 * configurável pela propriedade de sistema {@code kubata.pdv.tpa.modo}:
 * <ul>
 *   <li>{@code SIMULADO} (por defeito) — o pagamento é aprovado localmente com uma
 *       referência de autorização gerada, permitindo operar sem hardware ligado
 *       (loja piloto/formação) e mantendo toda a venda registada e auditada.</li>
 *   <li>{@code EXTERNO} — reservado para o driver/protocolo do terminal real;
 *       devolve a referência a introduzir manualmente pelo operador.</li>
 * </ul>
 */
@Service
public class PdvTpaService {

    /** Resultado de uma solicitação de pagamento ao terminal. */
    public record Transacao(String autorizacao, String nsu, String bandeira,
                            BigDecimal valor, boolean aprovada, String mensagem) {}

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyMMddHHmmss");

    private final AuditLogService auditLogService;

    public PdvTpaService(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    public boolean modoSimulado() {
        return !"EXTERNO".equalsIgnoreCase(System.getProperty("kubata.pdv.tpa.modo", "SIMULADO"));
    }

    /**
     * Solicita o pagamento de um valor no terminal de cartão.
     *
     * @param valor   valor a cobrar (Kz)
     * @param bandeira bandeira/operador (opcional; default {@code MULTICAIXA})
     */
    public Transacao solicitarPagamento(BigDecimal valor, String bandeira) {
        if (valor == null || valor.signum() <= 0) {
            throw new IllegalArgumentException("O valor a cobrar no TPA deve ser positivo.");
        }
        String bandeiraEfetiva = (bandeira == null || bandeira.isBlank()) ? "MULTICAIXA" : bandeira.trim();
        BigDecimal valorArredondado = valor.setScale(2, RoundingMode.HALF_UP);

        Transacao transacao;
        if (modoSimulado()) {
            String autorizacao = "A" + ThreadLocalRandom.current().nextInt(100000, 999999);
            String nsu = LocalDateTime.now().format(STAMP)
                    + String.format("%03d", ThreadLocalRandom.current().nextInt(0, 1000));
            transacao = new Transacao(autorizacao, nsu, bandeiraEfetiva, valorArredondado, true,
                    "Pagamento aprovado (modo simulado).");
        } else {
            transacao = new Transacao(null, null, bandeiraEfetiva, valorArredondado, false,
                    "Introduza a referência de autorização impressa no talão do TPA.");
        }

        auditLogService.log("PDV_TPA", "TPA " + bandeiraEfetiva + " | Valor: " + valorArredondado
                + " | Modo: " + (modoSimulado() ? "SIMULADO" : "EXTERNO")
                + " | Autorização: " + transacao.autorizacao()
                + " | NSU: " + transacao.nsu());
        return transacao;
    }

    /** Atalho para pagamentos em cartão (método {@link MetodoPagamento#CARTAO_POS}). */
    public Transacao solicitarPagamentoCartao(BigDecimal valor) {
        return solicitarPagamento(valor, null);
    }
}
