package ao.allon.kubata.faturacao.service;

import ao.allon.kubata.core.events.RecebimentoRegistadoEvent;
import ao.allon.kubata.faturacao.domain.Fatura;
import ao.allon.kubata.faturacao.domain.Recibo;
import ao.allon.kubata.faturacao.domain.ReciboAlocacao;
import ao.allon.kubata.faturacao.domain.enums.MetodoPagamento;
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
        return registrar(faturaId, valor, MetodoPagamento.DINHEIRO, LocalDate.now(), referencia, observacoes);
    }

    @Transactional
    public Recibo registrar(Long faturaId, BigDecimal valor, MetodoPagamento metodoPagamento,
                            LocalDate dataRecebimento, String referencia, String observacoes) {
        return registrarMulti(
                faturaId,
                List.of(new AlocacaoItem(faturaId, valor)),
                metodoPagamento,
                dataRecebimento,
                referencia,
                observacoes
        );
    }

    @Transactional
    public Recibo registrarMulti(Long principalFaturaId, List<AlocacaoItem> alocacoes,
                                 String referencia, String observacoes) {
        return registrarMulti(principalFaturaId, alocacoes, MetodoPagamento.DINHEIRO,
                LocalDate.now(), referencia, observacoes);
    }

    @Transactional
    public Recibo registrarMulti(Long principalFaturaId, List<AlocacaoItem> alocacoes,
                                 MetodoPagamento metodoPagamento, LocalDate dataRecebimento,
                                 String referencia, String observacoes) {
        if (alocacoes == null || alocacoes.isEmpty()) {
            throw new IllegalArgumentException("Adicione pelo menos uma factura à alocação do recibo.");
        }

        BigDecimal total = BigDecimal.ZERO;
        List<Fatura> faturas = new ArrayList<>();
        for (AlocacaoItem it : alocacoes) {
            if (it == null || it.faturaId == null) {
                throw new IllegalArgumentException("Seleccione a factura de cada linha do recibo.");
            }
            if (it.valor == null || it.valor.compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("O valor de cada alocação deve ser superior a zero.");
            }

            Fatura f = faturaRepository.findById(it.faturaId)
                    .orElseThrow(() -> new IllegalArgumentException("Factura não encontrada: " + it.faturaId));
            if (f.getTipoDocumento() != null && !f.getTipoDocumento().permiteRecibo()) {
                throw new IllegalStateException(
                        "A emissão de Recibo (RC) não é permitida sobre "
                                + f.getTipoDocumento().getDescricao() + " (" + f.getTipoDocumento().getCodigo() + "). "
                                + "Apenas Facturas (FT) e Notas de Débito (ND) podem receber RC."
                );
            }
            if (f.getStatus() == ao.allon.kubata.faturacao.domain.enums.StatusFatura.CANCELADA
                    || f.getStatus() == ao.allon.kubata.faturacao.domain.enums.StatusFatura.NULA) {
                throw new IllegalStateException(
                        "Não é permitido emitir Recibo (RC) para o documento cancelado/anulado "
                                + f.getNumero() + "."
                );
            }

            // Impede recibos acima do saldo em aberto; evita que uma gravação
            // aparente sucesso mas deixe o saldo do cliente incoerente.
            if (f.getTotal() != null) {
                BigDecimal recebido = totalRecebidoFatura(f.getId());
                BigDecimal emAberto = f.getTotal().subtract(recebido);
                if (it.valor.compareTo(emAberto) > 0) {
                    throw new IllegalArgumentException(
                            "O valor do recibo (" + it.valor + ") excede o saldo em aberto da factura "
                                    + f.getNumero() + " (" + emAberto.max(BigDecimal.ZERO) + ")."
                    );
                }
            }

            faturas.add(f);
            total = total.add(it.valor);
        }

        Fatura principal = faturas.stream()
                .filter(f -> f.getId() != null && f.getId().equals(principalFaturaId))
                .findFirst()
                .orElse(faturas.get(0));

        Recibo r = new Recibo();
        r.setNumero(gerarNumeroRecibo());
        r.setFatura(principal);
        r.setValor(total);
        r.setMetodoPagamento(metodoPagamento != null ? metodoPagamento : MetodoPagamento.DINHEIRO);
        r.setDataRecebimento(dataRecebimento != null ? dataRecebimento : LocalDate.now());
        r.setReferencia(referencia != null ? referencia.trim() : null);
        r.setObservacoes(observacoes != null ? observacoes.trim() : null);
        Recibo salvo = reciboRepository.save(r);

        List<ReciboAlocacao> linhas = new ArrayList<>();
        for (int i = 0; i < alocacoes.size(); i++) {
            AlocacaoItem it = alocacoes.get(i);
            linhas.add(new ReciboAlocacao(salvo, faturas.get(i), it.valor));
        }
        reciboAlocacaoRepository.saveAll(linhas);

        // Publica o evento dentro da mesma transação: qualquer falha de Tesouraria
        // ou Contabilidade reverte o recibo e as respectivas alocações.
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
