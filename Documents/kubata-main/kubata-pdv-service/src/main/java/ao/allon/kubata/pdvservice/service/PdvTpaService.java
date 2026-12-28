package ao.allon.kubata.pdvservice.service;

import ao.allon.kubata.faturacao.domain.enums.MetodoPagamento;
import ao.allon.kubata.faturacao.service.AuditLogService;
import ao.allon.kubata.pdvservice.perifericos.PdvPerifericosConfig;
import ao.allon.kubata.pdvservice.perifericos.tpa.TpaDriver;
import ao.allon.kubata.pdvservice.perifericos.tpa.TpaDriverFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import java.util.Arrays;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Integração com o terminal de pagamento automático (TPA / PIN pad).
 *
 * <p>Delega a comunicação num {@link TpaDriver} selecionado pela
 * {@link TpaDriverFactory} conforme o modo configurado no posto:
 * <ul>
 *   <li>{@code SIMULADO} (por defeito) — aprova localmente, sem hardware;</li>
 *   <li>{@code SERIAL} — terminal ligado por porta série;</li>
 *   <li>{@code TCP} — terminal/middleware acessível por rede;</li>
 *   <li>{@code MANUAL} (legado {@code EXTERNO}) — referência introduzida pelo operador.</li>
 * </ul>
 *
 * <p>Sem configuração explícita recai em {@code SIMULADO}, garantindo que a venda
 * nunca fica bloqueada por ausência de hardware.</p>
 */
@Service
public class PdvTpaService {

    /** Resultado de uma solicitação de pagamento ao terminal. */
    public record Transacao(String autorizacao, String nsu, String bandeira,
                            BigDecimal valor, boolean aprovada, String mensagem) {}

    private final AuditLogService auditLogService;
    private final Environment environment;

    /** Construtor compatível com testes unitários e integrações fora do Spring. */
    public PdvTpaService(AuditLogService auditLogService) {
        this(auditLogService, null);
    }

    @Autowired
    public PdvTpaService(AuditLogService auditLogService, Environment environment) {
        this.auditLogService = auditLogService;
        this.environment = environment;
    }

    /** Indica se o modo resolvido pelas propriedades de sistema é {@code SIMULADO}. */
    public boolean modoSimulado() {
        return modoSimulado(PdvPerifericosConfig.from(null));
    }

    /** Indica se o modo da configuração indicada é {@code SIMULADO}. */
    public boolean modoSimulado(PdvPerifericosConfig cfg) {
        return cfg != null && cfg.tpaSimulado();
    }

    /**
     * Solicita o pagamento usando a configuração de periféricos das propriedades de sistema.
     *
     * @param valor   valor a cobrar (Kz)
     * @param bandeira bandeira/operador (opcional; default {@code MULTICAIXA})
     */
    public Transacao solicitarPagamento(BigDecimal valor, String bandeira) {
        return solicitarPagamento(valor, bandeira, PdvPerifericosConfig.from(null));
    }

    /**
     * Solicita o pagamento usando a configuração de periféricos do posto.
     *
     * @param cfg configuração por posto ({@code null} recai nas propriedades de sistema)
     */
    public Transacao solicitarPagamento(BigDecimal valor, String bandeira, PdvPerifericosConfig cfg) {
        if (valor == null || valor.signum() <= 0) {
            throw new IllegalArgumentException("O valor a cobrar no TPA deve ser positivo.");
        }
        String bandeiraEfetiva = (bandeira == null || bandeira.isBlank()) ? "MULTICAIXA" : bandeira.trim();
        BigDecimal valorArredondado = valor.setScale(2, RoundingMode.HALF_UP);

        PdvPerifericosConfig config = cfg != null ? cfg : PdvPerifericosConfig.from(null);
        validarModoDeProducao(config);
        TpaDriver driver = TpaDriverFactory.criar(config);
        Transacao transacao = driver.autorizar(valorArredondado, bandeiraEfetiva);

        auditLogService.log("PDV_TPA", "TPA " + bandeiraEfetiva + " | Valor: " + valorArredondado
                + " | Modo: " + driver.getModo()
                + " | Autorização: " + transacao.autorizacao()
                + " | NSU: " + transacao.nsu());
        return transacao;
    }

    /**
     * Em produção, pagamentos simulados ou modos desconhecidos nunca podem aprovar
     * uma transação. A venda falha em segurança até existir um TPA configurado.
     */
    private void validarModoDeProducao(PdvPerifericosConfig config) {
        if (environment == null || environment.getActiveProfiles() == null
                || Arrays.stream(environment.getActiveProfiles()).noneMatch("prod"::equalsIgnoreCase)) {
            return;
        }
        String modo = config == null || config.tpaModo() == null
                ? "" : config.tpaModo().trim().toUpperCase(java.util.Locale.ROOT);
        boolean modoSuportado = PdvPerifericosConfig.TPA_SERIAL.equals(modo)
                || PdvPerifericosConfig.TPA_TCP.equals(modo)
                || PdvPerifericosConfig.TPA_MANUAL.equals(modo)
                || "EXTERNO".equals(modo);
        if (!modoSuportado) {
            throw new IllegalStateException(
                    "TPA não configurado para produção. Configure SERIAL, TCP ou MANUAL; "
                            + "o modo SIMULADO é exclusivo de desenvolvimento e testes."
            );
        }
    }

    /** Atalho para pagamentos em cartão (método {@link MetodoPagamento#CARTAO_POS}). */
    public Transacao solicitarPagamentoCartao(BigDecimal valor) {
        return solicitarPagamento(valor, null);
    }
}
