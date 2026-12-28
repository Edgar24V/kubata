package ao.allon.kubata.pdvservice.perifericos.tpa;

import ao.allon.kubata.pdvservice.perifericos.PdvPerifericosConfig;
import ao.allon.kubata.pdvservice.service.PdvTpaService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * Driver de TPA ligado por rede (socket TCP/IP).
 *
 * <p>Muitos terminais/middlewares expõem a captura de pagamento numa porta TCP
 * local. A trama é a mesma do driver série ({@link TpaProtocolo}).</p>
 */
public class TpaDriverTcp implements TpaDriver {

    private static final Logger log = LoggerFactory.getLogger(TpaDriverTcp.class);

    private final PdvPerifericosConfig cfg;

    public TpaDriverTcp(PdvPerifericosConfig cfg) {
        this.cfg = cfg;
    }

    @Override
    public String getModo() {
        return PdvPerifericosConfig.TPA_TCP;
    }

    @Override
    public PdvTpaService.Transacao autorizar(BigDecimal valor, String bandeira) {
        String host = cfg.tpaHost();
        if (host == null || host.isBlank()) {
            return TpaProtocolo.recusada(valor, bandeira, "Host do TPA (TCP) não configurado.");
        }
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, cfg.tpaPortaTcp()), cfg.tpaTimeoutMs());
            socket.setSoTimeout(Math.max(1000, cfg.tpaTimeoutMs()));
            try (OutputStream out = socket.getOutputStream(); InputStream in = socket.getInputStream()) {
                out.write(TpaProtocolo.montarPedido(valor, bandeira).getBytes(StandardCharsets.ISO_8859_1));
                out.flush();
                String resposta = TpaProtocolo.lerAteTerminador(in, cfg.tpaTimeoutMs());
                return TpaProtocolo.interpretarResposta(resposta, valor, bandeira);
            }
        } catch (Exception e) {
            log.warn("Falha de comunicação com o TPA (TCP {}:{}): {}", host, cfg.tpaPortaTcp(), e.getMessage());
            return TpaProtocolo.recusada(valor, bandeira, "Falha de comunicação com o TPA: " + e.getMessage());
        }
    }
}
