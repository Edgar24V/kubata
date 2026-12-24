package ao.allon.kubata.pdvservice.perifericos.tpa;

import ao.allon.kubata.pdvservice.perifericos.PdvPerifericosConfig;
import ao.allon.kubata.pdvservice.service.PdvTpaService;
import com.fazecast.jSerialComm.SerialPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

/**
 * Driver de TPA ligado por porta série (COM/ttyUSB).
 *
 * <p>Abre a porta por transação (mais robusto contra quedas do terminal),
 * envia a trama de pedido, aguarda a resposta até ao terminador e fecha.</p>
 */
public class TpaDriverSerial implements TpaDriver {

    private static final Logger log = LoggerFactory.getLogger(TpaDriverSerial.class);

    private final PdvPerifericosConfig cfg;

    public TpaDriverSerial(PdvPerifericosConfig cfg) {
        this.cfg = cfg;
    }

    @Override
    public String getModo() {
        return PdvPerifericosConfig.TPA_SERIAL;
    }

    @Override
    public PdvTpaService.Transacao autorizar(BigDecimal valor, String bandeira) {
        String portaNome = cfg.tpaPorta();
        if (portaNome == null || portaNome.isBlank()) {
            return TpaProtocolo.recusada(valor, bandeira, "Porta série do TPA não configurada.");
        }
        SerialPort porta = SerialPort.getCommPort(portaNome);
        porta.setComPortParameters(cfg.tpaBaud(), 8, SerialPort.ONE_STOP_BIT, SerialPort.NO_PARITY);
        porta.setComPortTimeouts(SerialPort.TIMEOUT_READ_SEMI_BLOCKING, cfg.tpaTimeoutMs(), cfg.tpaTimeoutMs());
        if (!porta.openPort()) {
            return TpaProtocolo.recusada(valor, bandeira,
                    "Não foi possível abrir a porta série " + portaNome + " do TPA.");
        }
        try (OutputStream out = porta.getOutputStream(); InputStream in = porta.getInputStream()) {
            out.write(TpaProtocolo.montarPedido(valor, bandeira).getBytes(StandardCharsets.ISO_8859_1));
            out.flush();
            String resposta = TpaProtocolo.lerAteTerminador(in, cfg.tpaTimeoutMs());
            return TpaProtocolo.interpretarResposta(resposta, valor, bandeira);
        } catch (Exception e) {
            log.warn("Falha de comunicação com o TPA (série {}): {}", portaNome, e.getMessage());
            return TpaProtocolo.recusada(valor, bandeira, "Falha de comunicação com o TPA: " + e.getMessage());
        } finally {
            porta.closePort();
        }
    }
}
