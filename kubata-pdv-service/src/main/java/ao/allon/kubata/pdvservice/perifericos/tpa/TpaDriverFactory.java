package ao.allon.kubata.pdvservice.perifericos.tpa;

import ao.allon.kubata.pdvservice.perifericos.PdvPerifericosConfig;

import java.util.Locale;

/**
 * Seleciona o {@link TpaDriver} adequado ao modo configurado no posto.
 *
 * <p>Qualquer modo não reconhecido (ou ausência de configuração) recai em
 * {@code SIMULADO}, garantindo que a venda nunca fica bloqueada por falta de
 * hardware.</p>
 */
public final class TpaDriverFactory {

    private TpaDriverFactory() {
    }

    public static TpaDriver criar(PdvPerifericosConfig cfg) {
        if (cfg == null) {
            return new TpaDriverSimulado();
        }
        String modo = cfg.tpaModo() == null ? "" : cfg.tpaModo().trim().toUpperCase(Locale.ROOT);
        return switch (modo) {
            case PdvPerifericosConfig.TPA_SERIAL -> new TpaDriverSerial(cfg);
            case PdvPerifericosConfig.TPA_TCP -> new TpaDriverTcp(cfg);
            case PdvPerifericosConfig.TPA_MANUAL, "EXTERNO" -> new TpaDriverManual();
            default -> new TpaDriverSimulado();
        };
    }
}
