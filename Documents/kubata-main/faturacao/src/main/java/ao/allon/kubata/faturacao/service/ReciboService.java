package ao.allon.kubata.faturacao.service;

import ao.allon.kubata.core.events.RecebimentoRegistadoEvent;
import ao.allon.kubata.faturacao.domain.Fatura;
import ao.allon.kubata.faturacao.domain.Recibo;
import ao.allon.kubata.faturacao.domain.ReciboAlocacao;
import ao.allon.kubata.faturacao.repository.FaturaRepository;
import ao.allon.kubata.faturacao.repository.ReciboAlocacaoRepository;
import ao.allon.kubata.faturacao.repository.ReciboRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
public class ReciboService {

    private final ReciboRepository reciboRepository;
    private final ReciboAlocacaoRepository reciboAlocacaoRepository;
    private final FaturaRepository faturaRepository;
    private final ApplicationEventPublisher eventPublisher;

    public ReciboService(ReciboRepository reciboRepository,
                         ReciboAlocacaoRepository reciboAlocacaoRepository,
                         FaturaRepository faturaRepository,
                         ApplicationEventPublisher eventPublisher) {
        this.reciboRepository = reciboRepository;
        this.reciboAlocacaoRepository = reciboAlocacaoRepository;
        this.faturaRepository = faturaRepository;
        this.eventPublisher = eventPublisher;
    }

    public static class AlocacaoItem {
        public final Long faturaId;
        public final BigDecimal valor;
        public AlocacaoItem(Long faturaId, BigDecimal valor) {
            this.faturaId = faturaId;
            this.valor = valor;
        }
    }

    public List<Recibo> findAll() {
        return reciboRepository.findAll();
    }

    public List<Recibo> findByPeriodo(LocalDate inicio, LocalDate fim) {
        return reciboRepository.findByDataRecebimentoBetween(inicio, fim);
    }

    public List<Recibo> findByFatura(Long faturaId) {
        Set<Long> ids = new LinkedHashSet<>();
        reciboRepository.findByFaturaId(faturaId).forEach(r -> ids.add(r.getId()));
        reciboAlocacaoRepository.findByFaturaId(faturaId).forEach(a -> ids.add(a.getRecibo().getId()));
        if (ids.isEmpty()) return List.of();
        List<Recibo> out = new ArrayList<>();
        for (Recibo r : reciboRepository.findAllById(ids)) out.add(r);
        return out;
    }

    public List<ReciboAlocacao> findAlocacoesByRecibo(Long reciboId) {
        return reciboAlocacaoRepository.findByReciboId(reciboId);
    }

    public BigDecimal totalRecebidoFatura(Long faturaId) {
        BigDecimal aloc = reciboAlocacaoRepository.sumValorByFaturaId(faturaId);
        if (aloc != null && aloc.compareTo(BigDecimal.ZERO) > 0) return aloc;
        BigDecimal legacy = reciboRepository.sumValorByFaturaId(faturaId);
        return legacy != null ? legacy : BigDecimal.ZERO;
    }

    @Transactional
    public Recibo registrar(Long faturaId, BigDecimal valor, String referencia, String observacoes) {
        return registrarMulti(faturaId, List.of(new AlocacaoItem(faturaId, valor)), referencia, observacoes);
    }

    @Transactional
    public Recibo registrarMulti(Long principalFaturaId, List<AlocacaoItem> alocacoes, String referencia, String observacoes) {
        if (alocacoes == null || alocacoes.isEmpty()) {
            throw new IllegalArgumentException("Nenhuma linha de alocação");
        }
        BigDecimal total = BigDecimal.ZERO;
        List<Fatura> faturas = new ArrayList<>();
        for (AlocacaoItem it : alocacoes) {
            if (it.valor == null || it.valor.compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("Valor inválido na alocação");
            }
            Fatura f = faturaRepository.findById(it.faturaId)
                    .orElseThrow(() -> new IllegalArgumentException("Fatura não encontrada: " + it.faturaId));
            if (f.getTipoDocumento() != null && !f.getTipoDocumento().permiteRecibo()) {
                throw new IllegalStateException(
                        "Conforme as normas da AGT, não é permitido emitir Recibo (RC) sobre "
                                + f.getTipoDocumento().getDescricao() + " (" + f.getTipoDocumento().getCodigo() + "). "
                                + "Apenas Faturas (FT) e Notas de Débito (ND) em aberto admitem emissão de Recibo."
                );
            }
            if (f.getStatus() == ao.allon.kubata.faturacao.domain.enums.StatusFatura.CANCELADA
                    || f.getStatus() == ao.allon.kubata.faturacao.domain.enums.StatusFatura.NULA) {
                throw new IllegalStateException(
                        "Não é permitido emitir Recibo (RC) para um documento cancelado ou anulado ("
                                + f.getNumero() + ")."
                );
            }
            faturas.add(f);
            total = total.add(it.valor);
        }
        Fatura principal = faturas.stream()
                .filter(f -> f.getId().equals(principalFaturaId))
                .findFirst()
                .orElse(faturas.get(0));

        Recibo r = new Recibo();
        r.setNumero(gerarNumeroRecibo());
        r.setFatura(principal);
        r.setValor(total);
        r.setReferencia(referencia);
        r.setObservacoes(observacoes);
        Recibo salvo = reciboRepository.save(r);

        List<ReciboAlocacao> linhas = new ArrayList<>();
        for (int i = 0; i < alocacoes.size(); i++) {
            AlocacaoItem it = alocacoes.get(i);
            linhas.add(new ReciboAlocacao(salvo, faturas.get(i), it.valor));
        }
        reciboAlocacaoRepository.saveAll(linhas);

        // Publica o evento de domínio. Os módulos de Tesouraria e Contabilidade
        // reagem através dos respetivos listeners, dentro da mesma transação:
        // qualquer falha reverte o registo do recibo integralmente.
        eventPublisher.publishEvent(new RecebimentoRegistadoEvent(
                salvo.getId(),
                salvo.getNumero(),
                principal.getCliente() != null ? principal.getCliente().getId() : null,
                salvo.getValor(),
                salvo.getMetodoPagamento() != null ? salvo.getMetodoPagamento().name() : null,
                salvo.getDataRecebimento()
        ));
        return salvo;
    }

    private String gerarNumeroRecibo() {
        int year = LocalDate.now().getYear();
        long count = reciboRepository.count();
        return String.format("RC%d%06d", year, count + 1);
    }
}
