package ao.allon.kubata.pdvservice.perifericos.tpa;

import ao.allon.kubata.pdvservice.perifericos.PdvPerifericosConfig;
import ao.allon.kubata.pdvservice.service.PdvTpaService;

import java.math.BigDecimal;

/**
 * Driver manual: não comunica com hardware.
 *
 * <p>Devolve a transação como não aprovada e instrui o operador a introduzir a
 * referência de autorização impressa no talão do terminal externo — o
 * comportamento legado do modo {@code EXTERNO}.</p>
 */
public class TpaDriverManual implements TpaDriver {

    @Override
    public String getModo() {
        return PdvPerifericosConfig.TPA_MANUAL;
    }

    @Override
    public boolean requerReferenciaManual() {
        return true;
    }

    @Override
    public PdvTpaService.Transacao autorizar(BigDecimal valor, String bandeira) {
        return TpaProtocolo.recusada(valor, bandeira,
                "Introduza a referência de autorização impressa no talão do TPA.");
    }
}
