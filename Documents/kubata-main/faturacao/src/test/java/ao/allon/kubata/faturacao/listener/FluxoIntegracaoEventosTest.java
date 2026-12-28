package ao.allon.kubata.faturacao.listener;

import ao.allon.kubata.core.domain.ContaCorrente;
import ao.allon.kubata.core.domain.MovimentoContaCorrente;
import ao.allon.kubata.core.domain.PlanoConta;
import ao.allon.kubata.core.events.DocumentoLinha;
import ao.allon.kubata.core.events.FaturaEmitidaEvent;
import ao.allon.kubata.core.license.ModuloLicencaService;
import ao.allon.kubata.core.repository.PlanoContaRepository;
import ao.allon.kubata.core.service.ContabilidadeService;
import ao.allon.kubata.core.service.ContaCorrenteService;
import ao.allon.kubata.faturacao.domain.enums.MetodoPagamento;
import ao.allon.kubata.faturacao.service.CaixaService;
import ao.allon.kubata.faturacao.service.ContaBancariaService;
import ao.allon.kubata.faturacao.service.ProdutoService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Teste de integração do fluxo automático orientado a eventos.
 *
 * <p>Arranca um contexto Spring real (com gestão de transações ativa) que
 * registra os três listeners de integração — {@link StockListener},
 * {@link TesourariaListener} e {@link ContabilidadeListener} — e publica um
 * {@link FaturaEmitidaEvent} através do barramento de eventos interno.</p>
 *
 * <p>Valida o comportamento pedido: uma única emissão de fatura despoleta
 * automaticamente o movimento de stock, o lançamento na conta corrente e o
 * lançamento contabilístico, tudo dentro da mesma transação; e qualquer falha
 * num listener reverte a transação integralmente (atomicidade).</p>
 */
class FluxoIntegracaoEventosTest {

    private static ProdutoService produtoService;
    private static ContaCorrenteService contaCorrenteService;
    private static CaixaService caixaService;
    private static ContaBancariaService contaBancariaService;
    private static ContabilidadeService contabilidadeService;
    private static PlanoContaRepository planoContaRepository;
    private static ModuloLicencaService moduloLicencaService;

    private AnnotationConfigApplicationContext context;
    private InMemoryTransactionManager txManager;

    @BeforeEach
    void setUp() {
        produtoService = mock(ProdutoService.class);
        contaCorrenteService = mock(ContaCorrenteService.class);
        caixaService = mock(CaixaService.class);
        contaBancariaService = mock(ContaBancariaService.class);
        contabilidadeService = mock(ContabilidadeService.class);
        planoContaRepository = mock(PlanoContaRepository.class);
        moduloLicencaService = mock(ModuloLicencaService.class);

        // Por omissão todos os módulos estão licenciados/ativos.
        when(moduloLicencaService.isAtivo(anyString())).thenReturn(true);
        // Contas contabilísticas padrão disponíveis.
        when(planoContaRepository.findByCodigo(anyString()))
                .thenAnswer(inv -> Optional.of(mock(PlanoConta.class)));

        context = new AnnotationConfigApplicationContext(TestConfig.class);
        txManager = context.getBean(InMemoryTransactionManager.class);
    }

    @AfterEach
    void tearDown() {
        context.close();
    }

    @Test
    void emissaoDeFaturaDespoletaStockTesourariaEContabilidade() {
        publicarEmTransacao(fatura("FATURA"));

        // Stock: saída dos artigos do documento.
        verify(produtoService).registarSaida(eq(5L), eq(2), anyString());

        // Tesouraria: débito do valor na conta corrente do cliente.
        verify(contaCorrenteService).lancar(
                isNull(),
                eq(ContaCorrente.TipoContaCorrente.CLIENTE),
                eq(10L),
                eq(MovimentoContaCorrente.TipoMovimentoContaCorrente.DEBITO),
                eq(new BigDecimal("1000.00")),
                eq("FT 2026/1"),
                eq("FATURA"),
                anyString(),
                eq(LocalDate.of(2026, 12, 23)),
                isNull());

        // Contabilidade: lançamento da venda (valor sem IVA) e do IVA.
        verify(contabilidadeService, times(2))
                .lancar(any(), any(), any(), any(), any(), any(), any(), any());

        // Uma fatura normal não movimenta caixa diretamente.
        verify(caixaService, never()).registrarVendaSeCaixaAberto(any(), any());
        assertFalse(txManager.rollbackExecutado, "Nenhum rollback esperado num fluxo bem-sucedido");
    }

    @Test
    void faturaReciboRegistaEntradaImediataEmCaixaSemContaCorrente() {
        when(caixaService.registrarVendaSeCaixaAberto(any(), any())).thenReturn(true);

        publicarEmTransacao(fatura("FATURA_RECIBO"));

        verify(caixaService).registrarVendaSeCaixaAberto(
                eq(new BigDecimal("1000.00")), eq(MetodoPagamento.DINHEIRO));
        verify(contaCorrenteService, never())
                .lancar(any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
        assertFalse(txManager.rollbackExecutado);
    }

    @Test
    void moduloInativoNaLicencaNaoProcessaOEvento() {
        when(moduloLicencaService.isAtivo("FINANCEIRO")).thenReturn(false);

        publicarEmTransacao(fatura("FATURA"));

        // O módulo financeiro está desativado por licença: nada é lançado.
        verify(contaCorrenteService, never())
                .lancar(any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
        // Os restantes módulos (stock) continuam a funcionar normalmente.
        verify(produtoService).registarSaida(eq(5L), eq(2), anyString());
    }

    @Test
    void listenersExigemTransacaoAtivaDoDocumento() {
        // Sem transação de origem, a propagação MANDATORY impede a execução.
        assertThrows(RuntimeException.class, () -> context.publishEvent(fatura("FATURA")));
        verifyNoInteractions(produtoService, contaCorrenteService, caixaService, contabilidadeService);
    }

    @Test
    void falhaNumListenerReverteATransacaoIntegralmente() {
        doThrow(new IllegalStateException("stock insuficiente"))
                .when(produtoService).registarSaida(anyLong(), anyInt(), anyString());

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> publicarEmTransacao(fatura("FATURA")));

        assertTrue(mensagemContem(ex, "stock insuficiente"),
                "A exceção do listener deve propagar e despoletar o rollback");
        assertTrue(txManager.rollbackExecutado,
                "A transação deve ser revertida quando um listener falha (atomicidade)");
    }

    private void publicarEmTransacao(FaturaEmitidaEvent event) {
        new TransactionTemplate(txManager).execute(status -> {
            context.publishEvent(event);
            return null;
        });
    }

    private static FaturaEmitidaEvent fatura(String tipoDocumento) {
        return new FaturaEmitidaEvent(
                1L,
                "FT 2026/1",
                tipoDocumento,
                10L,
                new BigDecimal("1000.00"),
                new BigDecimal("140.00"),
                LocalDate.of(2026, 12, 23),
                List.of(new DocumentoLinha(5L, "Produto A", 2, new BigDecimal("430.00"), new BigDecimal("14"))));
    }

    private static boolean mensagemContem(Throwable inicio, String texto) {
        for (Throwable t = inicio; t != null; t = t.getCause()) {
            if (t.getMessage() != null && t.getMessage().contains(texto)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Configuração mínima: registra os listeners reais e o gestor de transações.
     * Os serviços colaboradores são mocks partilhados, de forma a isolar o
     * comportamento do barramento de eventos.
     */
    @Configuration
    @EnableTransactionManagement
    static class TestConfig {

        @Bean
        InMemoryTransactionManager transactionManager() {
            return new InMemoryTransactionManager();
        }

        @Bean
        StockListener stockListener() {
            return new StockListener(produtoService, moduloLicencaService);
        }

        @Bean
        TesourariaListener tesourariaListener() {
            return new TesourariaListener(contaCorrenteService, caixaService, contaBancariaService, moduloLicencaService);
        }

        @Bean
        ContabilidadeListener contabilidadeListener() {
            return new ContabilidadeListener(contabilidadeService, planoContaRepository, moduloLicencaService);
        }
    }

    /**
     * Gestor de transações em memória (sem base de dados) que apenas controla o
     * contexto transacional e registra se foi efetuado rollback.
     */
    static class InMemoryTransactionManager extends AbstractPlatformTransactionManager {

        private static final long serialVersionUID = 1L;

        private final ThreadLocal<Boolean> ativa = ThreadLocal.withInitial(() -> Boolean.FALSE);

        boolean rollbackExecutado;

        @Override
        protected Object doGetTransaction() {
            return ativa.get();
        }

        @Override
        protected boolean isExistingTransaction(Object transaction) {
            return Boolean.TRUE.equals(transaction);
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {
            rollbackExecutado = false;
            ativa.set(Boolean.TRUE);
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) {
            ativa.set(Boolean.FALSE);
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) {
            rollbackExecutado = true;
            ativa.set(Boolean.FALSE);
        }

        @Override
        protected void doSetRollbackOnly(DefaultTransactionStatus status) {
            // Sem recurso físico associado: a marcação de rollback da transação
            // participante é propagada pelo próprio TransactionTemplate.
        }

        @Override
        protected void doCleanupAfterCompletion(Object transaction) {
            ativa.set(Boolean.FALSE);
        }
    }
}
