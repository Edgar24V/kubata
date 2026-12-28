package ao.allon.kubata.contabilidade.service;

import ao.allon.kubata.contabilidade.domain.LancamentoContabil;
import ao.allon.kubata.contabilidade.domain.PlanoConta;
import ao.allon.kubata.contabilidade.repository.LancamentoContabilRepository;
import ao.allon.kubata.contabilidade.repository.PlanoContaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ContabilidadeServiceTest {

    @Mock
    private PlanoContaRepository planoContaRepository;

    @Mock
    private LancamentoContabilRepository lancamentoRepository;

    private ContabilidadeService service;

    @BeforeEach
    void setUp() {
        service = new ContabilidadeService(planoContaRepository, lancamentoRepository);
        when(planoContaRepository.findByCodigo(any())).thenAnswer(inv -> {
            String code = inv.getArgument(0);
            PlanoConta c = new PlanoConta();
            c.setCodigo(code);
            c.setDesignacao("Conta " + code);
            return Optional.of(c);
        });
        when(lancamentoRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void deveGerarPartidasDobradasEquilibradasNaVendaPdv() {
        when(lancamentoRepository.findByOrigemTipoAndOrigemId("FATURA_RECIBO", 10L)).thenReturn(Optional.empty());

        LancamentoContabil lc = service.registarVendaPdv(
                10L,
                "FR 2026/1",
                new BigDecimal("1140.00"),
                new BigDecimal("140.00"),
                Map.of(
                        ContabilidadeService.CONTA_CAIXA, new BigDecimal("640.00"),
                        ContabilidadeService.CONTA_BANCOS_TPA, new BigDecimal("500.00")
                ),
                true
        );

        assertEquals(LancamentoContabil.Estado.INTEGRADO, lc.getEstado());
        assertEquals(0, new BigDecimal("1140.00").compareTo(lc.getTotalDebito()));
        assertEquals(0, new BigDecimal("1140.00").compareTo(lc.getTotalCredito()));
        assertEquals(4, lc.getLinhas().size());
    }

    @Test
    void deveGerarPartidasDobradasInvertidasNoEstornoPdv() {
        when(lancamentoRepository.findByOrigemTipoAndOrigemId("NOTA_CREDITO", 20L)).thenReturn(Optional.empty());

        LancamentoContabil lc = service.registarEstornoPdv(
                20L,
                "NC 2026/1",
                new BigDecimal("1140.00"),
                new BigDecimal("140.00"),
                ContabilidadeService.CONTA_CAIXA
        );

        assertEquals("NOTA_CREDITO", lc.getOrigemTipo());
        assertEquals(0, new BigDecimal("1140.00").compareTo(lc.getTotalDebito()));
        assertEquals(0, new BigDecimal("1140.00").compareTo(lc.getTotalCredito()));
    }
}
