package ao.allon.kubata.pdvservice.service;

import ao.allon.kubata.contabilidade.service.ContabilidadeService;
import ao.allon.kubata.faturacao.domain.*;
import ao.allon.kubata.faturacao.domain.enums.MetodoPagamento;
import ao.allon.kubata.faturacao.domain.enums.StatusCaixa;
import ao.allon.kubata.faturacao.domain.enums.TipoDocumento;
import ao.allon.kubata.faturacao.repository.CaixaRepository;
import ao.allon.kubata.faturacao.repository.FaturaRepository;
import ao.allon.kubata.faturacao.repository.MovimentoCaixaRepository;
import ao.allon.kubata.faturacao.service.*;
import ao.allon.kubata.pdvservice.domain.PagamentoDocumento;
import ao.allon.kubata.pdvservice.domain.PostoPdv;
import ao.allon.kubata.pdvservice.dto.*;
import ao.allon.kubata.pdvservice.repository.PagamentoDocumentoRepository;
import ao.allon.kubata.pdvservice.repository.PostoPdvRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PdvCheckoutServiceTest {

    @Mock private PostoPdvRepository postoPdvRepository;
    @Mock private PagamentoDocumentoRepository pagamentoDocumentoRepository;
    @Mock private ProdutoService produtoService;
    @Mock private ClienteService clienteService;
    @Mock private FaturaService faturaService;
    @Mock private SerieService serieService;
    @Mock private CaixaService caixaService;
    @Mock private EstoqueService estoqueService;
    @Mock private SessionManager sessionManager;
    @Mock private AuditLogService auditLogService;
    @Mock private MovimentoCaixaRepository movimentoCaixaRepository;
    @Mock private CaixaRepository caixaRepository;
    @Mock private FaturaRepository faturaRepository;
    @Mock private ObjectProvider<ContabilidadeService> contabilidadeProvider;
    @Mock private ContabilidadeService contabilidadeService;

    private PdvCheckoutService service;

    @BeforeEach
    void setUp() {
        service = new PdvCheckoutService(
                postoPdvRepository,
                pagamentoDocumentoRepository,
                produtoService,
                clienteService,
                faturaService,
                serieService,
                caixaService,
                estoqueService,
                sessionManager,
                auditLogService,
                movimentoCaixaRepository,
                caixaRepository,
                faturaRepository,
                contabilidadeProvider
        );
    }

    @Test
    void deveExecutarCheckoutCompletoComPagamentoMistoTrocoEContabilidade() {
        PostoPdv posto = new PostoPdv();
        posto.setId(1L);
        posto.setCodigo("PDV-01");
        posto.setNome("Caixa 1");
        posto.setActive(true);
        posto.setPermitirStockNegativo(false);

        Caixa caixa = new Caixa();
        caixa.setId(10L);
        caixa.setStatus(StatusCaixa.ABERTO);

        Cliente cliente = new Cliente();
        cliente.setId(1L);
        cliente.setNome("Consumidor Final");

        Produto prod = new Produto();
        prod.setId(100L);
        prod.setNome("Água 500ml");
        prod.setPrecoUnitario(new BigDecimal("100.00"));
        prod.setPercentualIva(new BigDecimal("14.00"));
        prod.setUnidadeMedida(ao.allon.kubata.faturacao.enums.UnidadeMedida.UNIDADE);

        when(pagamentoDocumentoRepository.findFirstByIdempotencyKeyOrderById("idem-1")).thenReturn(Optional.empty());
        when(postoPdvRepository.findById(1L)).thenReturn(Optional.of(posto));
        when(caixaService.getCaixaAberto()).thenReturn(caixa);
        when(clienteService.findAll()).thenReturn(List.of(cliente));
        when(serieService.findPadrao(TipoDocumento.FATURA_RECIBO)).thenReturn(Optional.of(new Serie()));
        when(produtoService.findById(100L)).thenReturn(Optional.of(prod));
        when(estoqueService.canConsumeByFEFO(prod, 2)).thenReturn(true);
        when(estoqueService.getArmazemPrincipal()).thenReturn(new Armazem());
        when(faturaService.salvarEEmitir(any(Fatura.class))).thenAnswer(inv -> {
            Fatura f = inv.getArgument(0);
            f.setId(500L);
            f.setNumero("FR 2026/1");
            return f;
        });
        when(pagamentoDocumentoRepository.save(any(PagamentoDocumento.class))).thenAnswer(inv -> inv.getArgument(0));
        when(contabilidadeProvider.getIfAvailable()).thenReturn(contabilidadeService);

        PdvItemCommand item = new PdvItemCommand();
        item.setProdutoId(100L);
        item.setQuantidade(2);

        PdvVendaCommand cmd = new PdvVendaCommand();
        cmd.setPostoId(1L);
        cmd.setIdempotencyKey("idem-1");
        cmd.setItens(List.of(item));
        cmd.setPagamentos(List.of(
                new ParcelaPagamento(MetodoPagamento.CARTAO_POS, new BigDecimal("128.00")),
                new ParcelaPagamento(MetodoPagamento.DINHEIRO, new BigDecimal("200.00"))
        ));

        PdvVendaResultado resultado = service.finalizarVenda(cmd);

        assertNotNull(resultado.getFatura());
        assertEquals("FR 2026/1", resultado.getFatura().getNumero());
        assertEquals(0, new BigDecimal("100.00").compareTo(resultado.getTroco()));
        verify(estoqueService).consumirPorFIFOWithBreakdown(eq(prod), eq(2), contains("FR 2026/1"));
        verify(caixaService).registrarVenda(eq(new BigDecimal("128.00")), eq(MetodoPagamento.CARTAO_POS));
        verify(caixaService).registrarVenda(eq(new BigDecimal("100.00")), eq(MetodoPagamento.DINHEIRO));
        verify(contabilidadeService).registarVendaPdv(eq(500L), eq("FR 2026/1"), any(), any(), any(), eq(true));
    }

    @Test
    void deveCalcularTotalPorPesoUsandoQuantidadeDecimal() {
        PostoPdv posto = new PostoPdv();
        posto.setId(1L);
        posto.setCodigo("PDV-01");
        posto.setNome("Caixa 1");
        posto.setActive(true);
        posto.setPermitirStockNegativo(false);

        Caixa caixa = new Caixa();
        caixa.setId(10L);
        caixa.setStatus(StatusCaixa.ABERTO);

        Cliente cliente = new Cliente();
        cliente.setId(1L);
        cliente.setNome("Consumidor Final");

        Produto prod = new Produto();
        prod.setId(200L);
        prod.setNome("Tomate (kg)");
        prod.setPrecoUnitario(new BigDecimal("1000.00"));
        prod.setPercentualIva(new BigDecimal("14.00"));
        prod.setUnidadeMedida(ao.allon.kubata.faturacao.enums.UnidadeMedida.KILOGRAMA);

        when(pagamentoDocumentoRepository.findFirstByIdempotencyKeyOrderById("idem-peso")).thenReturn(Optional.empty());
        when(postoPdvRepository.findById(1L)).thenReturn(Optional.of(posto));
        when(caixaService.getCaixaAberto()).thenReturn(caixa);
        when(clienteService.findAll()).thenReturn(List.of(cliente));
        when(serieService.findPadrao(TipoDocumento.FATURA_RECIBO)).thenReturn(Optional.of(new Serie()));
        when(produtoService.findById(200L)).thenReturn(Optional.of(prod));
        // 1,500 kg arredonda para 2 unidades para efeitos de stock
        when(estoqueService.canConsumeByFEFO(prod, 2)).thenReturn(true);
        when(estoqueService.getArmazemPrincipal()).thenReturn(new Armazem());
        when(faturaService.salvarEEmitir(any(Fatura.class))).thenAnswer(inv -> {
            Fatura f = inv.getArgument(0);
            f.setId(501L);
            f.setNumero("FR 2026/2");
            return f;
        });
        when(pagamentoDocumentoRepository.save(any(PagamentoDocumento.class))).thenAnswer(inv -> inv.getArgument(0));

        PdvItemCommand item = new PdvItemCommand();
        item.setProdutoId(200L);
        item.setQuantidadeDecimal(new BigDecimal("1.500"));

        PdvVendaCommand cmd = new PdvVendaCommand();
        cmd.setPostoId(1L);
        cmd.setIdempotencyKey("idem-peso");
        cmd.setItens(List.of(item));
        cmd.setPagamentos(List.of(
                new ParcelaPagamento(MetodoPagamento.DINHEIRO, new BigDecimal("1710.00"))
        ));

        PdvVendaResultado resultado = service.finalizarVenda(cmd);

        // Subtotal 1,500 × 1000,00 = 1500,00 | IVA 14% = 210,00 | Total = 1710,00
        assertEquals(0, new BigDecimal("1710.00").compareTo(resultado.getFatura().getTotal()));
        ItemFatura emitido = resultado.getFatura().getItens().get(0);
        assertEquals(0, new BigDecimal("1.500").compareTo(emitido.getQuantidadeDecimal()));
        assertEquals(2, emitido.getQuantidade());
        verify(estoqueService).canConsumeByFEFO(prod, 2);
    }

    @Test
    void deveExigirJustificativaNoFechoCegoQuandoExcedeTolerancia() {
        Caixa caixa = new Caixa();
        caixa.setId(10L);
        caixa.setStatus(StatusCaixa.ABERTO);

        MovimentoCaixa mov = new MovimentoCaixa();
        mov.setMetodoPagamento(MetodoPagamento.DINHEIRO);
        mov.setTipo(ao.allon.kubata.faturacao.domain.enums.TipoMovimento.VENDA);
        mov.setValor(new BigDecimal("1000.00"));

        when(caixaRepository.findById(10L)).thenReturn(Optional.of(caixa));
        when(movimentoCaixaRepository.findByCaixaId(10L)).thenReturn(List.of(mov));

        FecharTurnoCommand cmd = new FecharTurnoCommand();
        cmd.setCaixaId(10L);
        cmd.setSaldoContadoDinheiro(new BigDecimal("900.00"));
        cmd.setTolerancia(new BigDecimal("10.00"));

        assertThrows(IllegalStateException.class, () -> service.fecharTurnoCego(cmd));
    }

    @Test
    void deveRejeitarVendaComEstoqueInsuficiente() {
        PostoPdv posto = new PostoPdv();
        posto.setId(1L);
        posto.setCodigo("PDV-01");
        posto.setActive(true);
        posto.setPermitirStockNegativo(false);

        Caixa caixa = new Caixa();
        caixa.setId(10L);
        caixa.setStatus(StatusCaixa.ABERTO);

        Cliente cliente = new Cliente();
        cliente.setId(1L);
        cliente.setNome("Consumidor Final");

        Produto prod = new Produto();
        prod.setId(300L);
        prod.setNome("Arroz 5kg");
        prod.setPrecoUnitario(new BigDecimal("2500.00"));
        prod.setPercentualIva(new BigDecimal("14.00"));
        prod.setUnidadeMedida(ao.allon.kubata.faturacao.enums.UnidadeMedida.UNIDADE);

        when(postoPdvRepository.findById(1L)).thenReturn(Optional.of(posto));
        when(caixaService.getCaixaAberto()).thenReturn(caixa);
        when(clienteService.findAll()).thenReturn(List.of(cliente));
        when(serieService.findPadrao(TipoDocumento.FATURA_RECIBO)).thenReturn(Optional.of(new Serie()));
        when(produtoService.findById(300L)).thenReturn(Optional.of(prod));
        when(estoqueService.canConsumeByFEFO(prod, 5)).thenReturn(false);

        PdvItemCommand item = new PdvItemCommand();
        item.setProdutoId(300L);
        item.setQuantidade(5);

        PdvVendaCommand cmd = new PdvVendaCommand();
        cmd.setPostoId(1L);
        cmd.setItens(List.of(item));
        cmd.setPagamentos(List.of(
                new ParcelaPagamento(MetodoPagamento.DINHEIRO, new BigDecimal("14250.00"))
        ));

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> service.finalizarVenda(cmd));
        assertTrue(ex.getMessage().contains("Stock insuficiente"));
        verify(faturaService, never()).salvarEEmitir(any(Fatura.class));
    }

    @Test
    void deveRetornarVendaOriginalEmRetryIdempotente() {
        Fatura fatura = new Fatura();
        fatura.setId(500L);
        fatura.setNumero("FR 2026/9");

        PagamentoDocumento doc = new PagamentoDocumento();
        doc.setFatura(fatura);
        doc.setTroco(new BigDecimal("5.00"));

        when(pagamentoDocumentoRepository.findFirstByIdempotencyKeyOrderById("idem-retry"))
                .thenReturn(Optional.of(doc));
        when(pagamentoDocumentoRepository.findByFaturaId(500L)).thenReturn(List.of(doc));

        PdvItemCommand item = new PdvItemCommand();
        item.setProdutoId(1L);
        item.setQuantidade(1);

        PdvVendaCommand cmd = new PdvVendaCommand();
        cmd.setIdempotencyKey("idem-retry");
        cmd.setItens(List.of(item));

        PdvVendaResultado resultado = service.finalizarVenda(cmd);

        assertEquals("FR 2026/9", resultado.getFatura().getNumero());
        assertEquals(0, new BigDecimal("5.00").compareTo(resultado.getTroco()));
        verify(faturaService, never()).salvarEEmitir(any(Fatura.class));
        verify(postoPdvRepository, never()).findById(any());
    }

    @Test
    void deveEstornarVendaEmitindoNotaCreditoERepondoStock() {
        Produto prod = new Produto();
        prod.setId(400L);
        prod.setNome("Farinha 1kg");
        prod.setUnidadeMedida(ao.allon.kubata.faturacao.enums.UnidadeMedida.UNIDADE);

        ItemFatura item = new ItemFatura();
        item.setProduto(prod);
        item.setDescricao("Farinha 1kg");
        item.setQuantidade(2);
        item.setPrecoUnitario(new BigDecimal("500.00"));
        item.setPercentualIva(new BigDecimal("14.00"));
        item.calculateTotals();

        Fatura fatura = new Fatura();
        fatura.setId(600L);
        fatura.setNumero("FR 2026/10");
        fatura.setTipoDocumento(TipoDocumento.FATURA_RECIBO);
        fatura.setMetodoPagamento(MetodoPagamento.DINHEIRO);
        fatura.addItem(item);

        Fatura notaCredito = new Fatura();
        notaCredito.setId(601L);
        notaCredito.setNumero("NC 2026/1");
        notaCredito.setTotal(fatura.getTotal());
        notaCredito.setIva(fatura.getIva());

        Caixa caixa = new Caixa();
        caixa.setId(10L);
        caixa.setStatus(StatusCaixa.ABERTO);

        Armazem armazem = new Armazem();

        when(faturaService.findByIdWithItens(600L)).thenReturn(Optional.of(fatura));
        when(caixaService.getCaixaAberto()).thenReturn(caixa);
        when(faturaService.emitirNotaCredito(eq(600L), anyString())).thenReturn(notaCredito);
        when(estoqueService.getArmazemPrincipal()).thenReturn(armazem);
        when(contabilidadeProvider.getIfAvailable()).thenReturn(contabilidadeService);

        Fatura resultado = service.estornarVenda(600L, "Cliente devolveu mercadoria");

        assertSame(notaCredito, resultado);
        verify(estoqueService).adicionarStock(eq(prod), eq(armazem), eq(2), any(), any(),
                contains("Estorno"), any());
        verify(caixaService).registrarEstorno(eq(fatura.getTotal()), anyString(), eq(MetodoPagamento.DINHEIRO));
        verify(contabilidadeService).registarEstornoPdv(eq(601L), eq("NC 2026/1"), any(), any(), any());
    }

    @Test
    void deveFecharTurnoCegoComJustificativaAcimaDaTolerancia() {
        Caixa caixa = new Caixa();
        caixa.setId(10L);
        caixa.setStatus(StatusCaixa.ABERTO);

        MovimentoCaixa mov = new MovimentoCaixa();
        mov.setMetodoPagamento(MetodoPagamento.DINHEIRO);
        mov.setTipo(ao.allon.kubata.faturacao.domain.enums.TipoMovimento.VENDA);
        mov.setValor(new BigDecimal("1000.00"));

        when(caixaRepository.findById(10L)).thenReturn(Optional.of(caixa));
        when(movimentoCaixaRepository.findByCaixaId(10L)).thenReturn(List.of(mov));
        when(caixaService.fecharCaixa(eq(10L), any(), anyString())).thenReturn(caixa);

        FecharTurnoCommand cmd = new FecharTurnoCommand();
        cmd.setCaixaId(10L);
        cmd.setSaldoContadoDinheiro(new BigDecimal("1015.00"));
        cmd.setTolerancia(new BigDecimal("10.00"));
        cmd.setJustificativa("Diferença de troco registada no turno");

        FechoResultado resultado = service.fecharTurnoCego(cmd);

        assertNotNull(resultado);
        assertEquals(0, new BigDecimal("15.00").compareTo(resultado.getDiferenca().get("DINHEIRO")));
        verify(caixaService).fecharCaixa(eq(10L), eq(new BigDecimal("1015.00")), anyString());
    }
}
