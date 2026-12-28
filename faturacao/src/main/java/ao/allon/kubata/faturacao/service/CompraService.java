package ao.allon.kubata.faturacao.service;

import ao.allon.kubata.core.events.CompraRegistadaEvent;
import ao.allon.kubata.core.events.DocumentoLinha;
import ao.allon.kubata.faturacao.domain.Compra;
import ao.allon.kubata.faturacao.domain.ItemCompra;
import ao.allon.kubata.faturacao.repository.CompraRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Serviço do módulo de Compras.
 *
 * <p>Persiste o documento de compra (fatura de fornecedor) e, no final da
 * transação, publica um {@link CompraRegistadaEvent} no barramento de eventos do
 * Spring. Nenhum outro módulo é chamado diretamente: a entrada de stock, a
 * atualização do custo médio e a criação da dívida na conta corrente do
 * fornecedor são tratadas pelos listeners registados, dentro da mesma
 * transação.</p>
 */
@Service
public class CompraService {

    private final CompraRepository compraRepository;
    private final ApplicationEventPublisher eventPublisher;

    public CompraService(CompraRepository compraRepository,
                         ApplicationEventPublisher eventPublisher) {
        this.compraRepository = compraRepository;
        this.eventPublisher = eventPublisher;
    }

    /**
     * Regista um documento de compra e publica o evento de domínio.
     *
     * @param compra documento a persistir, com as linhas já associadas
     * @return o documento persistido
     */
    @Transactional
    public Compra registar(Compra compra) {
        if (compra.getDataEmissao() == null) {
            compra.setDataEmissao(LocalDate.now());
        }
        compra.recalculateTotals();
        Compra salva = compraRepository.save(compra);
        publicarEvento(salva);
        return salva;
    }

    /**
     * Constrói e publica o {@link CompraRegistadaEvent} correspondente ao
     * documento registado. Os listeners reagem dentro da mesma transação.
     */
    private void publicarEvento(Compra compra) {
        List<DocumentoLinha> linhas = new ArrayList<>();
        for (ItemCompra item : compra.getItens()) {
            if (item.getProduto() == null || item.getQuantidade() == null) {
                continue;
            }
            linhas.add(new DocumentoLinha(
                    item.getProduto().getId(),
                    item.getDescricao(),
                    item.getQuantidade(),
                    item.getPrecoUnitario(),
                    item.getPercentualIva()
            ));
        }

        Long fornecedorId = compra.getFornecedor() != null ? compra.getFornecedor().getId() : null;

        eventPublisher.publishEvent(new CompraRegistadaEvent(
                compra.getId(),
                compra.getNumero(),
                fornecedorId,
                compra.getTotal(),
                compra.getTotalImposto(),
                compra.getDataEmissao(),
                linhas
        ));
    }
}
