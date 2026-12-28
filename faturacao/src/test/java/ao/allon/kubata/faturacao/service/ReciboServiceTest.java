package ao.allon.kubata.faturacao.service;

import ao.allon.kubata.faturacao.domain.Fatura;
import ao.allon.kubata.faturacao.domain.Recibo;
import ao.allon.kubata.faturacao.domain.enums.MetodoPagamento;
import ao.allon.kubata.faturacao.domain.enums.TipoDocumento;
import ao.allon.kubata.faturacao.repository.FaturaRepository;
import ao.allon.kubata.faturacao.repository.ReciboAlocacaoRepository;
import ao.allon.kubata.faturacao.repository.ReciboRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReciboServiceTest {

    @Mock
    private ReciboRepository reciboRepository;
    @Mock
    private ReciboAlocacaoRepository reciboAlocacaoRepository;
    @Mock
    private FaturaRepository faturaRepository;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private ReciboService reciboService;

    @Test
    void registrar_DeveCriarRecibo_QuandoDadosValidos() {
        Fatura f = new Fatura();
        f.setId(1L);
        f.setTipoDocumento(TipoDocumento.FATURA);
        f.setStatus(ao.allon.kubata.faturacao.domain.enums.StatusFatura.EMITIDA);
        f.setTotal(new BigDecimal("2000.00"));
        when(faturaRepository.findById(1L)).thenReturn(Optional.of(f));
        when(reciboRepository.save(any(Recibo.class))).thenAnswer(inv -> inv.getArgument(0));

        Recibo r = reciboService.registrar(1L, new BigDecimal("1500.00"), "REF123", "Pagamento parcial");
        assertNotNull(r.getNumero());
        assertEquals(new BigDecimal("1500.00"), r.getValor());
        assertEquals("REF123", r.getReferencia());
        assertEquals(MetodoPagamento.DINHEIRO, r.getMetodoPagamento());
        assertNotNull(r.getDataRecebimento());
        verify(reciboRepository, times(1)).save(any(Recibo.class));
    }

    @Test
    void registrar_DeveGuardarMeioDePagamentoEDataEscolhida() {
        Fatura f = new Fatura();
        f.setId(2L);
        f.setTipoDocumento(TipoDocumento.FATURA);
        f.setStatus(ao.allon.kubata.faturacao.domain.enums.StatusFatura.EMITIDA);
        f.setTotal(new BigDecimal("2500.00"));
        when(faturaRepository.findById(2L)).thenReturn(Optional.of(f));
        when(reciboAlocacaoRepository.sumValorByFaturaId(2L)).thenReturn(BigDecimal.ZERO);
        when(reciboRepository.save(any(Recibo.class))).thenAnswer(inv -> inv.getArgument(0));

        LocalDate data = LocalDate.of(2026, 12, 27);
        Recibo r = reciboService.registrar(
                2L,
                new BigDecimal("1200.00"),
                MetodoPagamento.CARTAO_POS,
                data,
                "POS-7788",
                "Pagamento no terminal"
        );

        assertEquals(MetodoPagamento.CARTAO_POS, r.getMetodoPagamento());
        assertEquals(data, r.getDataRecebimento());
        assertEquals(new BigDecimal("1200.00"), r.getValor());
    }

    @Test
    void registrar_DeveRejeitarValorAcimaDoSaldoEmAberto() {
        Fatura f = new Fatura();
        f.setId(3L);
        f.setTipoDocumento(TipoDocumento.FATURA);
        f.setStatus(ao.allon.kubata.faturacao.domain.enums.StatusFatura.EMITIDA);
        f.setTotal(new BigDecimal("1000.00"));
        when(faturaRepository.findById(3L)).thenReturn(Optional.of(f));
        when(reciboAlocacaoRepository.sumValorByFaturaId(3L)).thenReturn(new BigDecimal("400.00"));

        assertThrows(IllegalArgumentException.class, () -> reciboService.registrar(
                3L, new BigDecimal("700.00"), "REF-EXCESSO", "Tentativa acima do saldo"
        ));
        verify(reciboRepository, never()).save(any(Recibo.class));
    }

    @Test
    void registrar_DeveMarcarFacturaComoPagaQuandoSaldoFicaLiquidado() {
        Fatura f = new Fatura();
        f.setId(4L);
        f.setTipoDocumento(TipoDocumento.FATURA);
        f.setStatus(ao.allon.kubata.faturacao.domain.enums.StatusFatura.EMITIDA);
        f.setTotal(new BigDecimal("2000.00"));
        when(faturaRepository.findById(4L)).thenReturn(Optional.of(f));
        when(reciboAlocacaoRepository.sumValorByFaturaId(4L)).thenReturn(new BigDecimal("500.00"));
        when(reciboRepository.save(any(Recibo.class))).thenAnswer(inv -> inv.getArgument(0));

        Recibo r = reciboService.registrar(4L, new BigDecimal("1500.00"), "REF-LIQUIDACAO", "Último pagamento");

        assertNotNull(r);
        assertEquals(ao.allon.kubata.faturacao.domain.enums.StatusFatura.PAGA, f.getStatus());
        verify(faturaRepository).save(f);
    }

    @Test
    void registrarMulti_DeveValidarSaldoConsolidadoDaMesmaFactura() {
        Fatura f = new Fatura();
        f.setId(5L);
        f.setTipoDocumento(TipoDocumento.FATURA);
        f.setStatus(ao.allon.kubata.faturacao.domain.enums.StatusFatura.EMITIDA);
        f.setTotal(new BigDecimal("1000.00"));
        when(faturaRepository.findById(5L)).thenReturn(Optional.of(f));
        when(reciboAlocacaoRepository.sumValorByFaturaId(5L)).thenReturn(BigDecimal.ZERO);

        assertThrows(IllegalArgumentException.class, () -> reciboService.registrarMulti(
                5L,
                List.of(
                        new ReciboService.AlocacaoItem(5L, new BigDecimal("600.00")),
                        new ReciboService.AlocacaoItem(5L, new BigDecimal("500.00"))
                ),
                "REF-MULTI",
                "Teste de saldo acumulado"
        ));

        verify(reciboRepository, never()).save(any(Recibo.class));
        verify(reciboAlocacaoRepository, never()).saveAll(any());
    }

    @Test
    void totalRecebidoFatura_DeveSomarRecibosAntigosEAtribuicoesNovas() {
        when(reciboAlocacaoRepository.sumValorByFaturaId(6L)).thenReturn(new BigDecimal("300.00"));
        when(reciboRepository.sumValorSemAlocacaoByFaturaId(6L)).thenReturn(new BigDecimal("400.00"));

        assertEquals(
                new BigDecimal("700.00"),
                reciboService.totalRecebidoFatura(6L)
        );
    }

    @Test
    void findByPeriodo_DeveRetornarLista() {
        when(reciboRepository.findByDataRecebimentoBetween(any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of(new Recibo(), new Recibo()));
        List<Recibo> rs = reciboService.findByPeriodo(LocalDate.now().minusDays(7), LocalDate.now());
        assertEquals(2, rs.size());
    }
}
