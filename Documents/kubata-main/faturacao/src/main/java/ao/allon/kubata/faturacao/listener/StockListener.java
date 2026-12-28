package ao.allon.kubata.faturacao.listener;

import ao.allon.kubata.core.events.DocumentoLinha;
import ao.allon.kubata.core.events.FaturaEmitidaEvent;
import ao.allon.kubata.core.events.NotaCreditoEmitidaEvent;
import ao.allon.kubata.core.license.ModuloLicencaService;
import ao.allon.kubata.faturacao.service.ProdutoService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

/**
 * Listener de integração automática do módulo de Stock/Inventário.
 *
 * <p>Reage aos eventos de emissão publicados pelo módulo de Vendas/Faturação e
 * movimenta o stock dos artigos correspondentes. O {@code VendasService}
 * deixou de chamar diretamente o serviço de stock: toda a comunicação passa
 * por este listener, registado sobre o barramento de eventos do Spring.</p>
 *
 * <p>A propagação {@link Propagation#MANDATORY} garante que o listener só é
 * executado dentro da transação do documento de origem. Se a movimentação de
 * stock falhar, a emissão do documento é revertida integralmente (atomicidade).</p>
 */
@Component
public class StockListener {

    private static final Logger log = LoggerFactory.getLogger(StockListener.class);

    /** Documentos de venda que reduzem stock no armazém. */
    private static final Set<String> DOCUMENTOS_SAIDA =
            Set.of("FATURA", "FATURA_RECIBO", "GUIA_REMESSA");

    /** Código do módulo de stock na tabela de licenciamento. */
    private static final String MODULO_STOCK = "STOCK";

    private final ProdutoService produtoService;
    private final ModuloLicencaService moduloLicencaService;

    public StockListener(ProdutoService produtoService, ModuloLicencaService moduloLicencaService) {
        this.produtoService = produtoService;
        this.moduloLicencaService = moduloLicencaService;
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onFaturaEmitida(FaturaEmitidaEvent event) {
        if (!moduloLicencaService.isAtivo(MODULO_STOCK)) {
            log.debug("Módulo STOCK inativo: movimento de stock ignorado para o documento {}.",
                    event.numero());
            return;
        }
        if (!DOCUMENTOS_SAIDA.contains(event.tipoDocumento())) {
            return;
        }
        movimentarSaida(event.linhas(), "Emissão " + event.tipoDocumento() + " " + event.numero());
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onNotaCreditoEmitida(NotaCreditoEmitidaEvent event) {
        if (!moduloLicencaService.isAtivo(MODULO_STOCK)) {
            log.debug("Módulo STOCK inativo: reposição de stock ignorada para o documento {}.",
                    event.numero());
            return;
        }
        for (DocumentoLinha linha : event.linhas()) {
            if (linha.produtoId() == null || linha.quantidade() <= 0) {
                continue;
            }
            produtoService.registarEntrada(linha.produtoId(), linha.quantidade(),
                    "Emissão NOTA_CREDITO " + event.numero());
        }
    }

    private void movimentarSaida(List<DocumentoLinha> linhas, String observacao) {
        for (DocumentoLinha linha : linhas) {
            if (linha.produtoId() == null || linha.quantidade() <= 0) {
                continue;
            }
            produtoService.registarSaida(linha.produtoId(), linha.quantidade(), observacao);
        }
    }
}
