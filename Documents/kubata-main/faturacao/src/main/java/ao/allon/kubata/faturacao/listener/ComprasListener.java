package ao.allon.kubata.faturacao.listener;

import ao.allon.kubata.core.domain.ContaCorrente;
import ao.allon.kubata.core.domain.MovimentoContaCorrente;
import ao.allon.kubata.core.events.CompraRegistadaEvent;
import ao.allon.kubata.core.events.DocumentoLinha;
import ao.allon.kubata.core.license.ModuloLicencaService;
import ao.allon.kubata.core.service.ContaCorrenteService;
import ao.allon.kubata.faturacao.service.ProdutoService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Listener de integração automática do fluxo de Compras.
 *
 * <p>Reage ao {@link CompraRegistadaEvent} publicado pelo {@code CompraService}
 * e replica o comportamento integrado do Cegid Primavera:</p>
 * <ul>
 *   <li><b>Stock</b> — dá entrada das quantidades compradas.</li>
 *   <li><b>Custo médio</b> — atualiza o {@code precoCompra} ponderado do produto.</li>
 *   <li><b>Tesouraria</b> — lança a dívida ao fornecedor na conta corrente
 *       ({@link ContaCorrente.TipoContaCorrente#FORNECEDOR}).</li>
 * </ul>
 *
 * <p>A propagação {@link Propagation#MANDATORY} garante que o listener só é
 * executado dentro da transação do documento de compra: qualquer falha reverte
 * o registo da compra integralmente (atomicidade). A verificação de licença
 * permite ativar/desativar cada módulo e os respetivos efeitos sem alterar
 * código.</p>
 */
@Component
public class ComprasListener {

    private static final Logger log = LoggerFactory.getLogger(ComprasListener.class);

    /** Código do módulo de compras na tabela de licenciamento. */
    private static final String MODULO_COMPRAS = "COMPRAS";

    /** Código do módulo de stock/inventário na tabela de licenciamento. */
    private static final String MODULO_STOCK = "STOCK";

    /** Código do módulo financeiro na tabela de licenciamento. */
    private static final String MODULO_FINANCEIRO = "FINANCEIRO";

    private final ProdutoService produtoService;
    private final ContaCorrenteService contaCorrenteService;
    private final ModuloLicencaService moduloLicencaService;

    public ComprasListener(ProdutoService produtoService,
                           ContaCorrenteService contaCorrenteService,
                           ModuloLicencaService moduloLicencaService) {
        this.produtoService = produtoService;
        this.contaCorrenteService = contaCorrenteService;
        this.moduloLicencaService = moduloLicencaService;
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onCompraRegistada(CompraRegistadaEvent event) {
        if (!moduloLicencaService.isAtivo(MODULO_COMPRAS)) {
            log.debug("Módulo COMPRAS inativo: integração ignorada para o documento {}.",
                    event.numero());
            return;
        }

        atualizarStockECusto(event);

        lancarDividaFornecedor(event);
    }

    /** Entrada de stock e atualização do custo médio ponderado de cada produto. */
    private void atualizarStockECusto(CompraRegistadaEvent event) {
        if (!moduloLicencaService.isAtivo(MODULO_STOCK)) {
            log.debug("Módulo STOCK inativo: entrada de stock ignorada para o documento {}.",
                    event.numero());
            return;
        }
        for (DocumentoLinha linha : event.linhas()) {
            if (linha.produtoId() == null || linha.quantidade() <= 0) {
                continue;
            }
            produtoService.registarEntradaComCusto(linha.produtoId(), linha.quantidade(),
                    linha.precoUnitario(), "Compra " + event.numero());
        }
    }

    /** Lança a dívida ao fornecedor na conta corrente (a pagar). */
    private void lancarDividaFornecedor(CompraRegistadaEvent event) {
        if (event.fornecedorId() == null) {
            return;
        }
        if (!moduloLicencaService.isAtivo(MODULO_FINANCEIRO)) {
            log.debug("Módulo FINANCEIRO inativo: dívida do documento {} não lançada na conta corrente.",
                    event.numero());
            return;
        }
        contaCorrenteService.lancar(
                null,
                ContaCorrente.TipoContaCorrente.FORNECEDOR,
                event.fornecedorId(),
                MovimentoContaCorrente.TipoMovimentoContaCorrente.DEBITO,
                event.total(),
                event.numero(),
                "COMPRA",
                "Compra " + event.numero(),
                event.dataEmissao(),
                null);
    }
}
