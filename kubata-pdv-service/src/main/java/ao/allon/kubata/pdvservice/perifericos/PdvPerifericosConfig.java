package ao.allon.kubata.pdvservice.perifericos;

import ao.allon.kubata.pdvservice.domain.PostoPdv;

/**
 * Configuração dos periféricos (terminal de pagamento TPA e balança) resolvida
 * por posto de venda, com recurso a propriedades de sistema como fallback.
 *
 * <p>Precedência: valor do posto → propriedade de sistema → valor por defeito.
 * Permite configurar cada terminal de loja na UI do Administrator e, em último
 * recurso, no arranque da aplicação.</p>
 *
 * <p>Propriedades suportadas:
 * <ul>
 *   <li>{@code kubata.pdv.tpa.modo} (SIMULADO|SERIAL|TCP|MANUAL)</li>
 *   <li>{@code kubata.pdv.tpa.porta}, {@code kubata.pdv.tpa.baud}</li>
 *   <li>{@code kubata.pdv.tpa.host}, {@code kubata.pdv.tpa.portaTcp}, {@code kubata.pdv.tpa.timeoutMs}</li>
 *   <li>{@code kubata.pdv.balanca.modo} (OFF|SERIAL), {@code kubata.pdv.balanca.porta}, {@code kubata.pdv.balanca.baud}</li>
 * </ul>
 */
public record PdvPerifericosConfig(
        String tpaModo,
        String tpaPorta,
        int tpaBaud,
        String tpaHost,
        int tpaPortaTcp,
        int tpaTimeoutMs,
        String balancaModo,
        String balancaPorta,
        int balancaBaud) {

    public static final String TPA_SIMULADO = "SIMULADO";
    public static final String TPA_SERIAL = "SERIAL";
    public static final String TPA_TCP = "TCP";
    public static final String TPA_MANUAL = "MANUAL";
    public static final String BALANCA_OFF = "OFF";
    public static final String BALANCA_SERIAL = "SERIAL";

    /** Resolve a configuração a partir do posto (pode ser {@code null}). */
    public static PdvPerifericosConfig from(PostoPdv posto) {
        return new PdvPerifericosConfig(
                primeiro(posto == null ? null : posto.getTpaModo(),
                        System.getProperty("kubata.pdv.tpa.modo"), TPA_SIMULADO),
                primeiro(posto == null ? null : posto.getTpaPorta(),
                        System.getProperty("kubata.pdv.tpa.porta"), null),
                inteiro(posto == null ? null : posto.getTpaBaud(),
                        intProp("kubata.pdv.tpa.baud", 9600)),
                primeiro(posto == null ? null : posto.getTpaHost(),
                        System.getProperty("kubata.pdv.tpa.host"), null),
                inteiro(posto == null ? null : posto.getTpaPortaTcp(),
                        intProp("kubata.pdv.tpa.portaTcp", 9100)),
                inteiro(posto == null ? null : posto.getTpaTimeoutMs(),
                        intProp("kubata.pdv.tpa.timeoutMs", 15000)),
                primeiro(posto == null ? null : posto.getBalancaModo(),
                        System.getProperty("kubata.pdv.balanca.modo"), BALANCA_OFF),
                primeiro(posto == null ? null : posto.getBalancaPorta(),
                        System.getProperty("kubata.pdv.balanca.porta"), null),
                inteiro(posto == null ? null : posto.getBalancaBaud(),
                        intProp("kubata.pdv.balanca.baud", 9600)));
    }

    public boolean tpaSimulado() {
        return TPA_SIMULADO.equalsIgnoreCase(tpaModo);
    }

    /** {@code MANUAL} inclui o legado {@code EXTERNO} (referência introduzida pelo operador). */
    public boolean tpaManual() {
        return TPA_MANUAL.equalsIgnoreCase(tpaModo) || "EXTERNO".equalsIgnoreCase(tpaModo);
    }

    public boolean balancaSerial() {
        return BALANCA_SERIAL.equalsIgnoreCase(balancaModo);
    }

    private static String primeiro(String... valores) {
        for (String v : valores) {
            if (v != null && !v.isBlank()) return v.trim();
        }
        return null;
    }

    private static int inteiro(Integer doPosto, int fallback) {
        return doPosto != null && doPosto > 0 ? doPosto : fallback;
    }

    private static int intProp(String chave, int padrao) {
        try {
            return Integer.parseInt(System.getProperty(chave, String.valueOf(padrao)));
        } catch (NumberFormatException e) {
            return padrao;
        }
    }
}
