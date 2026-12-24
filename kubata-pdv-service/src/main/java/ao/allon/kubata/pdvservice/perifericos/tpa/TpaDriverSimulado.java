package ao.allon.kubata.pdvservice.perifericos.tpa;

import ao.allon.kubata.pdvservice.perifericos.PdvPerifericosConfig;
import ao.allon.kubata.pdvservice.service.PdvTpaService;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Driver simulado: aprova o pagamento localmente, sem hardware ligado.
 *
 * <p>Pensado para lojas piloto, formação e testes — mantém toda a venda
 * registada e auditada.</p>
 */
public class TpaDriverSimulado implements TpaDriver {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyMMddHHmmss");

    @Override
    public String getModo() {
        return PdvPerifericosConfig.TPA_SIMULADO;
    }

    @Override
    public PdvTpaService.Transacao autorizar(BigDecimal valor, String bandeira) {
        String autorizacao = "A" + ThreadLocalRandom.current().nextInt(100000, 999999);
        String nsu = LocalDateTime.now().format(STAMP)
                + String.format("%03d", ThreadLocalRandom.current().nextInt(0, 1000));
        return new PdvTpaService.Transacao(autorizacao, nsu, bandeira, valor, true,
                "Pagamento aprovado (modo simulado).");
    }
}
