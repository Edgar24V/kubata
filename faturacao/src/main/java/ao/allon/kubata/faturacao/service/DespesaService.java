package ao.allon.kubata.faturacao.service;

import ao.allon.kubata.core.events.DespesaPagaEvent;
import ao.allon.kubata.faturacao.domain.Despesa;
import ao.allon.kubata.core.domain.Fornecedor;
import ao.allon.kubata.faturacao.domain.StatusDespesa;
import ao.allon.kubata.faturacao.repository.DespesaRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Service
public class DespesaService {

    private final DespesaRepository despesaRepository;
    private final ApplicationEventPublisher eventPublisher;

    public DespesaService(DespesaRepository despesaRepository, ApplicationEventPublisher eventPublisher) {
        this.despesaRepository = despesaRepository;
        this.eventPublisher = eventPublisher;
    }

    public List<Despesa> findAll() {
        return despesaRepository.findAll();
    }

    public List<Despesa> findByFornecedor(Fornecedor fornecedor) {
        return despesaRepository.findByFornecedor(fornecedor);
    }

    public List<Despesa> findByPeriodo(LocalDate inicio, LocalDate fim) {
        return despesaRepository.findByDataEmissaoBetween(inicio, fim);
    }

    public BigDecimal sumAberto() {
        BigDecimal total = despesaRepository.sumValorByStatus(StatusDespesa.ABERTA);
        return total != null ? total : BigDecimal.ZERO;
    }

    public BigDecimal sumPagoPeriodo(LocalDate inicio, LocalDate fim) {
        BigDecimal total = despesaRepository.sumPagoPorPeriodo(inicio, fim);
        return total != null ? total : BigDecimal.ZERO;
    }

    @Transactional
    public Despesa registrarPagamento(Long despesaId, BigDecimal valor, String referencia, String observacoes) {
        return registrarPagamento(despesaId, valor, referencia, observacoes, null);
    }

    @Transactional
    public Despesa registrarPagamento(Long despesaId, BigDecimal valor, String referencia, String observacoes, Long contaId) {
        if (valor == null || valor.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Valor inválido");
        }
        Despesa d = despesaRepository.findById(despesaId)
                .orElseThrow(() -> new IllegalArgumentException("Despesa não encontrada"));
        BigDecimal atualPago = d.getValorPago() != null ? d.getValorPago() : BigDecimal.ZERO;
        BigDecimal novoPago = atualPago.add(valor);

        if (novoPago.compareTo(d.getValor()) > 0) {
             throw new IllegalArgumentException("Valor do pagamento excede o saldo devedor.");
        }

        d.setValorPago(novoPago);
        if (novoPago.compareTo(d.getValor()) >= 0) {
            d.setStatus(StatusDespesa.PAGA);
        }

        String obs = d.getObservacoes();
        String extra = "Pagamento: " + valor + (referencia != null ? " (" + referencia + ")" : "");
        d.setObservacoes(obs == null || obs.isEmpty() ? extra : (obs + " | " + extra));

        Despesa saved = despesaRepository.save(d);

        // Publica o evento de domínio. Os módulos de Tesouraria e Contabilidade
        // reagem através dos respetivos listeners, dentro da mesma transação:
        // qualquer falha reverte o pagamento da despesa integralmente.
        eventPublisher.publishEvent(new DespesaPagaEvent(
                saved.getId(),
                saved.getDescricao(),
                referencia,
                valor,
                saved.getFornecedor() != null ? saved.getFornecedor().getId() : null,
                contaId,
                null,
                LocalDate.now()
        ));

        return saved;
    }

    @Transactional
    public Despesa registrarDespesaRapida(Despesa despesa, Long contaId) {
        if (despesa.getDataEmissao() == null) despesa.setDataEmissao(LocalDate.now());

        // Se houver conta selecionada, processar pagamento imediato
        if (contaId != null) {
            despesa.setValorPago(despesa.getValor());
            despesa.setStatus(StatusDespesa.PAGA);
            despesa = despesaRepository.save(despesa);

            // Publica o evento de domínio para débito em conta bancária e lançamento contabilístico.
            eventPublisher.publishEvent(new DespesaPagaEvent(
                    despesa.getId(),
                    despesa.getDescricao(),
                    despesa.getReferencia(),
                    despesa.getValor(),
                    despesa.getFornecedor() != null ? despesa.getFornecedor().getId() : null,
                    contaId,
                    despesa.getCategoria() != null ? despesa.getCategoria().getNome() : null,
                    LocalDate.now()
            ));

        } else {
            despesa.setStatus(StatusDespesa.ABERTA);
            despesa = despesaRepository.save(despesa);
        }

        return despesa;
    }

    @Transactional
    public Despesa salvar(Despesa d) {
        if (d.getDataEmissao() == null) d.setDataEmissao(LocalDate.now());
        if (d.getStatus() == null) d.setStatus(StatusDespesa.ABERTA);
        if (d.getValorPago() == null) d.setValorPago(BigDecimal.ZERO);
        return despesaRepository.save(d);
    }
}
