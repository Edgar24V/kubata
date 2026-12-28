package ao.allon.kubata.faturacao.service;

import ao.allon.kubata.core.events.FaturaEmitidaEvent;
import ao.allon.kubata.faturacao.events.DocumentoFaturacaoGravadoEvent;
import ao.allon.kubata.core.events.NotaCreditoEmitidaEvent;
import ao.allon.kubata.core.repository.PlanoContaRepository;
import ao.allon.kubata.core.service.ContabilidadeService;
import ao.allon.kubata.faturacao.domain.Fatura;
import ao.allon.kubata.faturacao.domain.Cliente;
import ao.allon.kubata.faturacao.domain.ItemFatura;
import ao.allon.kubata.faturacao.domain.Produto;
import ao.allon.kubata.faturacao.domain.Serie;
import ao.allon.kubata.faturacao.domain.enums.StatusFatura;
import ao.allon.kubata.faturacao.domain.enums.TipoDocumento;
import ao.allon.kubata.faturacao.repository.FaturaRepository;
import ao.allon.kubata.faturacao.repository.ItemFaturaRepository;
import ao.allon.kubata.faturacao.service.agt.AGTService;
import ao.allon.kubata.faturacao.service.agt.AGTElectronicInvoiceService;
import ao.allon.kubata.faturacao.service.agt.JWSDigitalSignatureService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FaturaServiceTest {

    @Mock
    private FaturaRepository faturaRepository;
    @Mock
    private ItemFaturaRepository itemFaturaRepository;
    @Mock
    private ProdutoService produtoService;
    @Mock
    private SerieService serieService;
    @Mock
    private AGTService agtService;
    @Mock
    private AGTElectronicInvoiceService agtElectronicInvoiceService;
    @Mock
    private JWSDigitalSignatureService signatureService;
    @Mock
    private SessionManager sessionManager;
    @Mock
    private CondicaoPagamentoService condicaoPagamentoService;
    @Mock
    private ContabilidadeService contabilidadeService;
    @Mock
    private PlanoContaRepository planoContaRepository;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private FaturaService faturaService;

    private Fatura fatura;

    @BeforeEach
    void setUp() {
        fatura = new Fatura();
        fatura.setId(1L);
        fatura.setNumero("FT202600001");
        fatura.setCliente(new Cliente());
        fatura.setTipoDocumento(TipoDocumento.FATURA);
        fatura.setDataEmissao(LocalDate.now());
        fatura.setDataVencimento(LocalDate.now().plusDays(30));
        fatura.setStatus(StatusFatura.RASCUNHO);
        ItemFatura item = new ItemFatura();
        item.setDescricao("Produto A");
        item.setQuantidade(2);
        item.setPrecoUnitario(new BigDecimal("1000"));
        item.setPercentualIva(new BigDecimal("14.00"));
        Produto produto = new Produto();
        produto.setId(10L);
        item.setProduto(produto);
        fatura.addItem(item);
        lenient().when(faturaRepository.findById(1L)).thenReturn(Optional.of(fatura));
        lenient().when(faturaRepository.save(any(Fatura.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(agtElectronicInvoiceService.submitInvoiceAsync(any()))
                .thenReturn(java.util.concurrent.CompletableFuture.completedFuture(
                        new ao.allon.kubata.faturacao.service.agt.dto.AGTResponseDTO()));
    }

    private Serie serie(TipoDocumento tipo) {
        Serie serie = new Serie("2026", tipo, LocalDate.now().getYear());
        serie.setId(1L);
        return serie;
    }

    @Test
    void salvar_DevePublicarEventoAposPersistenciaEAssociarLinhas() {
        ItemFatura linha = new ItemFatura();
        linha.setDescricao("Serviço sem referência");
        linha.setQuantidade(1);
        linha.setPrecoUnitario(new BigDecimal("750.00"));
        linha.setPercentualIva(new BigDecimal("14.00"));

        fatura.getItens().clear();
        fatura.getItens().add(linha);

        Fatura salva = faturaService.salvar(fatura);

        assertSame(fatura, salva);
        assertSame(fatura, linha.getFatura(),
                "Cada linha deve apontar para a factura antes do cascade JPA.");
        verify(faturaRepository).save(fatura);
        verify(eventPublisher).publishEvent(any(DocumentoFaturacaoGravadoEvent.class));
    }

    @Test
    void emitirFatura_DevePublicarEventoESetarStatusEmitida() throws Exception {
        Serie serie = serie(TipoDocumento.FATURA);
        lenient().when(serieService.findPadrao(TipoDocumento.FATURA)).thenReturn(Optional.of(serie));
        lenient().when(serieService.getProximoNumero(serie)).thenReturn(1L);
        lenient().when(agtService.generateDocumentHash(any(), any())).thenReturn("HASH1234567890");

        Fatura res = faturaService.emitirFatura(1L);

        assertEquals(StatusFatura.EMITIDA, res.getStatus());
        verify(eventPublisher, times(1)).publishEvent(any(FaturaEmitidaEvent.class));
        verify(eventPublisher, times(1)).publishEvent(any(DocumentoFaturacaoGravadoEvent.class));
        verify(faturaRepository, times(1)).save(any(Fatura.class));
    }

    @Test
    void cancelarFatura_DeveDevolverEstoqueQuandoEmitida() {
        fatura.setStatus(StatusFatura.EMITIDA);
        faturaService.cancelarFatura(1L, "Cancelamento Teste");
        assertEquals(StatusFatura.CANCELADA, fatura.getStatus());
        verify(produtoService, times(1)).registarEntrada(eq(10L), eq(2), anyString());
        verify(faturaRepository, times(1)).save(any(Fatura.class));
    }

    @Test
    void registrarRecebimento_DeveMarcarComoPagaQuandoIgualOuMaiorQueTotal() {
        fatura.recalculateTotals();
        Fatura res = faturaService.registrarRecebimento(1L, fatura.getTotal(), "REF123");
        assertEquals(StatusFatura.PAGA, res.getStatus());
        assertTrue(res.getObservacoes().contains("Recebimento"));
    }

    @Test
    void emitirNotaCredito_DevePublicarEventoERetificarFaturaOriginal() throws Exception {
        fatura.setStatus(StatusFatura.EMITIDA);
        Serie serieNC = serie(TipoDocumento.NOTA_CREDITO);
        lenient().when(serieService.findPadrao(TipoDocumento.NOTA_CREDITO)).thenReturn(Optional.of(serieNC));
        lenient().when(serieService.getProximoNumero(serieNC)).thenReturn(1L);
        lenient().when(agtService.generateDocumentHash(any(), any())).thenReturn("HASH1234567890");

        Fatura res = faturaService.emitirNotaCredito(1L, "Devolução parcial");

        assertNotNull(res);
        assertEquals(TipoDocumento.NOTA_CREDITO, res.getTipoDocumento());
        verify(eventPublisher, times(1)).publishEvent(any(NotaCreditoEmitidaEvent.class));
        assertTrue(fatura.getObservacoes().contains("Nota de Crédito"));
    }
}
