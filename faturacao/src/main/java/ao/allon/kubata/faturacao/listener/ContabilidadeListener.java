package ao.allon.kubata.faturacao.listener;

import ao.allon.kubata.core.domain.PlanoConta;
import ao.allon.kubata.core.events.DespesaPagaEvent;
import ao.allon.kubata.core.events.FaturaEmitidaEvent;
import ao.allon.kubata.core.events.NotaCreditoEmitidaEvent;
import ao.allon.kubata.core.events.RecebimentoRegistadoEvent;
import ao.allon.kubata.core.license.ModuloLicencaService;
import ao.allon.kubata.core.repository.PlanoContaRepository;
import ao.allon.kubata.core.service.ContabilidadeService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Listener de integração automática do módulo de Contabilidade.
 *
 * <p>Gera os lançamentos de débito e crédito nos diários contabilísticos a
 * partir dos eventos de domínio publicados pelos módulos de Vendas e Recibos.
 * Substitui a chamada direta que o serviço de faturação fazia anteriormente
 * ({@code lancarNaContabilidade}), eliminando o acoplamento e restaurando a
 * atomicidade: qualquer falha no lançamento reverte a emissão.</p>
 *
 * <p>Contas utilizadas (PGC Angolano):</p>
 * <ul>
 *   <li>{@code 31.1} Clientes — conta corrente (débito na venda, crédito no recebimento)</li>
 *   <li>{@code 61.1} Vendas de mercadorias (crédito)</li>
 *   <li>{@code 34.5} IVA (crédito)</li>
 *   <li>{@code 45.1} Caixa geral (débito no recebimento)</li>
 * </ul>
 */
@Component
public class ContabilidadeListener {

    private static final Logger log = LoggerFactory.getLogger(ContabilidadeListener.class);

    /** Código do módulo de contabilidade na tabela de licenciamento. */
    private static final String MODULO_CONTABILIDADE = "CONTABILIDADE";

    private final ContabilidadeService contabilidadeService;
    private final PlanoContaRepository planoContaRepository;
    private final ModuloLicencaService moduloLicencaService;

    public ContabilidadeListener(ContabilidadeService contabilidadeService,
                                 PlanoContaRepository planoContaRepository,
                                 ModuloLicencaService moduloLicencaService) {
        this.contabilidadeService = contabilidadeService;
        this.planoContaRepository = planoContaRepository;
        this.moduloLicencaService = moduloLicencaService;
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onFaturaEmitida(FaturaEmitidaEvent event) {
        if (!moduloLicencaService.isAtivo(MODULO_CONTABILIDADE)) {
            log.debug("Módulo CONTABILIDADE inativo: lançamento ignorado para o documento {}.", event.numero());
            return;
        }
        lancarVenda(event.numero(), event.tipoDocumento(), event.total(),
                event.totalImposto(), event.dataEmissao());
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onNotaCreditoEmitida(NotaCreditoEmitidaEvent event) {
        if (!moduloLicencaService.isAtivo(MODULO_CONTABILIDADE)) {
            log.debug("Módulo CONTABILIDADE inativo: lançamento ignorado para o documento {}.", event.numero());
            return;
        }
        lancarVenda(event.numero(), "NOTA_CREDITO", event.total(),
                event.totalImposto(), event.dataEmissao());
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onRecebimentoRegistado(RecebimentoRegistadoEvent event) {
        if (!moduloLicencaService.isAtivo(MODULO_CONTABILIDADE)) {
            log.debug("Módulo CONTABILIDADE inativo: lançamento ignorado para o recebimento {}.", event.numero());
            return;
        }
        PlanoConta contaCaixa = planoContaRepository.findByCodigo("45.1").orElse(null);
        PlanoConta contaCliente = planoContaRepository.findByCodigo("31.1").orElse(null);
        if (contaCaixa == null || contaCliente == null) {
            log.warn("Contas contabilísticas padrão (45.1/31.1) não encontradas. Lançamento do recibo {} ignorado.",
                    event.numero());
            return;
        }
        contabilidadeService.lancar(
                event.data() != null ? event.data() : LocalDate.now(),
                contaCaixa,
                contaCliente,
                event.valor(),
                "Recebimento - Recibo " + event.numero(),
                event.numero(),
                "RECIBO",
                null);
    }

    /**
     * Lança a venda a débito do cliente e a crédito de vendas/IVA.
     *
     * <p>Replica o comportamento anterior do serviço de faturação: débito do
     * cliente pelo valor sem IVA (crédito em vendas) e, quando exista imposto,
     * débito do cliente a crédito de IVA.</p>
     */
    private void lancarVenda(String numero, String tipoDocumento, BigDecimal total,
                             BigDecimal totalImposto, LocalDate dataMovimento) {
        PlanoConta contaCliente = planoContaRepository.findByCodigo("31.1").orElse(null);
        PlanoConta contaVenda = planoContaRepository.findByCodigo("61.1").orElse(null);
        PlanoConta contaIva = planoContaRepository.findByCodigo("34.5").orElse(null);

        if (contaCliente == null || contaVenda == null) {
            log.warn("Contas contabilísticas padrão (31.1/61.1) não encontradas. Lançamento do documento {} ignorado.",
                    numero);
            return;
        }

        BigDecimal totalDocumento = total != null ? total : BigDecimal.ZERO;
        BigDecimal imposto = totalImposto != null ? totalImposto : BigDecimal.ZERO;
        LocalDate data = dataMovimento != null ? dataMovimento : LocalDate.now();

        BigDecimal valorSemIva = totalDocumento.subtract(imposto);
        contabilidadeService.lancar(
                data,
                contaCliente,
                contaVenda,
                valorSemIva,
                "Venda - Documento " + numero,
                numero,
                tipoDocumento,
                null);

        if (imposto.compareTo(BigDecimal.ZERO) > 0 && contaIva != null) {
            contabilidadeService.lancar(
                    data,
                    contaCliente,
                    contaIva,
                    imposto,
                    "IVA - Documento " + numero,
                    numero,
                    tipoDocumento,
                    null);
        }
    }

    /**
     * Lança o pagamento de uma despesa nos diários contabilísticos.
     *
     * <p>Substitui a chamada direta que o {@code DespesaService} fazia a
     * {@code lancarPagamentoContabilidade}, eliminando o acoplamento e
     * restaurando a atomicidade: qualquer falha no lançamento reverte o
     * pagamento da despesa.</p>
     *
     * <ul>
     *   <li>Débito: {@code 32.1} Fornecedores quando a despesa tem fornecedor;
     *       caso contrário {@code 75.1} Custos Gerais.</li>
     *   <li>Crédito: {@code 45.1} Caixa/Bancos.</li>
     * </ul>
     */
    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onDespesaPaga(DespesaPagaEvent event) {
        if (!moduloLicencaService.isAtivo(MODULO_CONTABILIDADE)) {
            log.debug("Módulo CONTABILIDADE inativo: lançamento ignorado para a despesa {}.", event.despesaId());
            return;
        }
        PlanoConta contaDebito = planoContaRepository
                .findByCodigo(event.fornecedorId() != null ? "32.1" : "75.1")
                .orElse(null);
        PlanoConta contaCredito = planoContaRepository.findByCodigo("45.1").orElse(null);
        if (contaDebito == null || contaCredito == null) {
            log.warn("Contas contabilísticas padrão (32.1/75.1/45.1) não encontradas. Lançamento da despesa {} ignorado.",
                    event.despesaId());
            return;
        }
        contabilidadeService.lancar(
                event.data() != null ? event.data() : LocalDate.now(),
                contaDebito,
                contaCredito,
                event.valor(),
                "Pagamento Despesa: " + event.descricao(),
                event.referencia(),
                "RECIBO",
                null);
    }
}
