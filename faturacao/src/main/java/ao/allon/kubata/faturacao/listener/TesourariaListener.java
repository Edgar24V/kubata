package ao.allon.kubata.faturacao.listener;

import ao.allon.kubata.core.domain.ContaCorrente;
import ao.allon.kubata.core.domain.MovimentoContaCorrente;
import ao.allon.kubata.core.events.DespesaPagaEvent;
import ao.allon.kubata.core.events.FaturaEmitidaEvent;
import ao.allon.kubata.core.events.NotaCreditoEmitidaEvent;
import ao.allon.kubata.core.events.RecebimentoRegistadoEvent;
import ao.allon.kubata.core.license.ModuloLicencaService;
import ao.allon.kubata.core.service.ContaCorrenteService;
import ao.allon.kubata.faturacao.domain.enums.MetodoPagamento;
import ao.allon.kubata.faturacao.service.CaixaService;
import ao.allon.kubata.faturacao.service.ContaBancariaService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

/**
 * Listener de integração automática do módulo de Tesouraria/Financeiro.
 *
 * <p>Reage aos eventos de emissão e de recebimento publicados pelo módulo de
 * Vendas, atualizando a conta corrente do cliente e/ou registando a entrada
 * imediata em caixa. Nenhum serviço de vendas é chamado diretamente: toda a
 * comunicação é feita pelo barramento de eventos do Spring.</p>
 *
 * <p>Comportamento por tipo de documento:</p>
 * <ul>
 *   <li>Faturas e notas de débito ({@code FT}, {@code ND}, {@code AF}) — o valor
 *       é lançado a débito na conta corrente do cliente (a receber).</li>
 *   <li>Faturas-recibo e vendas a dinheiro ({@code FR}, {@code VD}) — entrada
 *       imediata em caixa/banco, sem movimentar a conta corrente.</li>
 *   <li>Notas de crédito ({@code NC}) — o valor é lançado a crédito na conta
 *       corrente do cliente (redução do saldo a receber).</li>
 * </ul>
 *
 * <p>A propagação {@link Propagation#MANDATORY} garante que o listener só corre
 * dentro da transação do documento de origem: qualquer falha reverte a emissão
 * integralmente (atomicidade).</p>
 */
@Component
public class TesourariaListener {

    private static final Logger log = LoggerFactory.getLogger(TesourariaListener.class);

    /** Código do módulo financeiro na tabela de licenciamento. */
    private static final String MODULO_FINANCEIRO = "FINANCEIRO";

    /** Documentos que lançam a débito na conta corrente do cliente. */
    private static final Set<String> DOCUMENTOS_CONTA_CORRENTE =
            Set.of("FATURA", "NOTA_DEBITO", "AUTO_FATURA");

    /** Documentos com entrada imediata em caixa/banco. */
    private static final Set<String> DOCUMENTOS_ENTRADA_IMEDIATA =
            Set.of("FATURA_RECIBO", "VENDA_A_DINHEIRO");

    private final ContaCorrenteService contaCorrenteService;
    private final CaixaService caixaService;
    private final ContaBancariaService contaBancariaService;
    private final ModuloLicencaService moduloLicencaService;

    public TesourariaListener(ContaCorrenteService contaCorrenteService,
                              CaixaService caixaService,
                              ContaBancariaService contaBancariaService,
                              ModuloLicencaService moduloLicencaService) {
        this.contaCorrenteService = contaCorrenteService;
        this.caixaService = caixaService;
        this.contaBancariaService = contaBancariaService;
        this.moduloLicencaService = moduloLicencaService;
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onFaturaEmitida(FaturaEmitidaEvent event) {
        if (!moduloLicencaService.isAtivo(MODULO_FINANCEIRO)) {
            log.debug("Módulo FINANCEIRO inativo: movimento de tesouraria ignorado para o documento {}.",
                    event.numero());
            return;
        }
        if (event.clienteId() == null) {
            return;
        }
        String tipo = event.tipoDocumento();
        if (DOCUMENTOS_CONTA_CORRENTE.contains(tipo)) {
            contaCorrenteService.lancar(
                    null,
                    ContaCorrente.TipoContaCorrente.CLIENTE,
                    event.clienteId(),
                    MovimentoContaCorrente.TipoMovimentoContaCorrente.DEBITO,
                    event.total(),
                    event.numero(),
                    tipo,
                    "Emissão " + tipo + " " + event.numero(),
                    event.dataEmissao(),
                    null);
        } else if (DOCUMENTOS_ENTRADA_IMEDIATA.contains(tipo)) {
            boolean registado = caixaService.registrarVendaSeCaixaAberto(event.total(), MetodoPagamento.DINHEIRO);
            if (!registado) {
                log.debug("Sem caixa aberto: entrada imediata do documento {} não registada em caixa.",
                        event.numero());
            }
        }
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onNotaCreditoEmitida(NotaCreditoEmitidaEvent event) {
        if (!moduloLicencaService.isAtivo(MODULO_FINANCEIRO)) {
            log.debug("Módulo FINANCEIRO inativo: movimento de tesouraria ignorado para o documento {}.",
                    event.numero());
            return;
        }
        if (event.clienteId() == null) {
            return;
        }
        contaCorrenteService.lancar(
                null,
                ContaCorrente.TipoContaCorrente.CLIENTE,
                event.clienteId(),
                MovimentoContaCorrente.TipoMovimentoContaCorrente.CREDITO,
                event.total(),
                event.numero(),
                "NOTA_CREDITO",
                "Emissão NOTA_CREDITO " + event.numero(),
                event.dataEmissao(),
                null);
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onRecebimentoRegistado(RecebimentoRegistadoEvent event) {
        if (!moduloLicencaService.isAtivo(MODULO_FINANCEIRO)) {
            log.debug("Módulo FINANCEIRO inativo: movimento de tesouraria ignorado para o recebimento {}.",
                    event.numero());
            return;
        }
        if (event.clienteId() == null) {
            return;
        }
        contaCorrenteService.lancar(
                null,
                ContaCorrente.TipoContaCorrente.CLIENTE,
                event.clienteId(),
                MovimentoContaCorrente.TipoMovimentoContaCorrente.CREDITO,
                event.valor(),
                event.numero(),
                "RECIBO",
                "Recebimento " + event.numero(),
                event.data(),
                null);
    }

    /**
     * Regista o débito em conta bancária quando uma despesa é paga.
     *
     * <p>Substitui a chamada direta que o {@code DespesaService} fazia ao
     * serviço de contas bancárias, eliminando o acoplamento.</p>
     */
    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onDespesaPaga(DespesaPagaEvent event) {
        if (!moduloLicencaService.isAtivo(MODULO_FINANCEIRO)) {
            log.debug("Módulo FINANCEIRO inativo: movimento bancário ignorado para a despesa {}.",
                    event.despesaId());
            return;
        }
        if (event.contaBancariaId() == null) {
            return;
        }
        String categoria = event.categoriaNome() != null ? event.categoriaNome() : "Pagamento Fornecedor";
        contaBancariaService.registrarDebito(
                event.contaBancariaId(),
                event.valor(),
                "Pagamento Despesa: " + event.descricao(),
                categoria,
                event.referencia());
    }
}
