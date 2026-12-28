package ao.allon.kubata.pdvservice.perifericos;

import com.fazecast.jSerialComm.SerialPort;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * Leitura em tempo real de uma balança ligada por porta série.
 *
 * <p>Abre a porta e mantém uma thread de leitura; cada trama válida é publicada
 * para os ouvintes registados (ex.: a frente de caixa) e guardada como peso
 * actual. Não estando configurada uma balança série, permanece inactivo e o
 * operador continua a usar a leitura de etiquetas EAN-13.</p>
 */
@Service
public class PdvBalancaSerialService {

    private static final Logger log = LoggerFactory.getLogger(PdvBalancaSerialService.class);

    private final AtomicReference<BigDecimal> pesoAtual = new AtomicReference<>(null);
    private final List<Consumer<BigDecimal>> ouvintes = new CopyOnWriteArrayList<>();

    private volatile SerialPort porta;
    private volatile Thread leitor;
    private volatile boolean ligada;

    /** Abre a porta série da balança (fecha qualquer leitura anterior). */
    public synchronized void abrir(PdvPerifericosConfig cfg) {
        fechar();
        if (cfg == null || !cfg.balancaSerial()) {
            return;
        }
        String portaNome = cfg.balancaPorta();
        if (portaNome == null || portaNome.isBlank()) {
            log.warn("Balança em modo SERIAL sem porta configurada — leitura desactivada.");
            return;
        }
        SerialPort p = SerialPort.getCommPort(portaNome);
        p.setComPortParameters(cfg.balancaBaud(), 8, SerialPort.ONE_STOP_BIT, SerialPort.NO_PARITY);
        p.setComPortTimeouts(SerialPort.TIMEOUT_READ_SEMI_BLOCKING, 1000, 0);
        if (!p.openPort()) {
            log.warn("Não foi possível abrir a porta série {} da balança.", portaNome);
            return;
        }
        this.porta = p;
        this.ligada = true;
        this.leitor = new Thread(this::lerLoop, "pdv-balanca-serial");
        this.leitor.setDaemon(true);
        this.leitor.start();
        log.info("Balança série ligada em {} @ {} baud.", portaNome, cfg.balancaBaud());
    }

    /** Fecha a porta série e termina a thread de leitura. */
    public synchronized void fechar() {
        ligada = false;
        Thread t = leitor;
        if (t != null) {
            t.interrupt();
            leitor = null;
        }
        SerialPort p = porta;
        if (p != null) {
            try {
                p.closePort();
            } catch (Exception e) {
                log.debug("Falha ao fechar a porta da balança: {}", e.getMessage());
            }
            porta = null;
        }
    }

    @PreDestroy
    public void shutdown() {
        fechar();
    }

    public boolean isLigada() {
        return ligada;
    }

    public Optional<BigDecimal> lerPesoAtual() {
        return Optional.ofNullable(pesoAtual.get());
    }

    /** Regista um ouvinte para cada leitura de peso válida. */
    public void onPeso(Consumer<BigDecimal> ouvinte) {
        if (ouvinte != null) ouvintes().add(ouvinte);
    }

    private List<Consumer<BigDecimal>> ouvintes() {
        return ouvintes;
    }

    private void lerLoop() {
        SerialPort p = porta;
        if (p == null) return;
        try (InputStream in = p.getInputStream();
             BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.ISO_8859_1))) {
            String linha;
            while (ligada && (linha = br.readLine()) != null) {
                PdvBalancaProtocolo.interpretar(linha).ifPresent(this::publicar);
            }
        } catch (Exception e) {
            if (ligada) log.warn("Leitura da balança série interrompida: {}", e.getMessage());
        }
    }

    private void publicar(BigDecimal peso) {
        pesoAtual.set(peso);
        for (Consumer<BigDecimal> ouvinte : ouvintes) {
            try {
                ouvinte.accept(peso);
            } catch (Exception e) {
                log.debug("Ouvinte da balança falhou: {}", e.getMessage());
            }
        }
    }
}
