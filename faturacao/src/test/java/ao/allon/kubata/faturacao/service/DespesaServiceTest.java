package ao.allon.kubata.faturacao.service;

import ao.allon.kubata.core.events.DespesaPagaEvent;
import ao.allon.kubata.faturacao.domain.Despesa;
import ao.allon.kubata.core.domain.Fornecedor;
import ao.allon.kubata.faturacao.domain.StatusDespesa;
import ao.allon.kubata.faturacao.repository.DespesaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class DespesaServiceTest {

    @Mock
    private DespesaRepository despesaRepository;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private DespesaService despesaService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
    }

    @Test
    void registrarPagamento_DevePublicarDespesaPagaEvent() {
        // Dados
        Long despesaId = 1L;
        BigDecimal valor = new BigDecimal("100.00");
        Despesa despesa = new Despesa();
        despesa.setId(despesaId);
        despesa.setValor(new BigDecimal("100.00"));
        despesa.setStatus(StatusDespesa.ABERTA);
        despesa.setDescricao("Teste Despesa");

        Fornecedor fornecedor = new Fornecedor();
        fornecedor.setId(7L);
        fornecedor.setNome("Fornecedor Teste");
        despesa.setFornecedor(fornecedor);

        // Mocks
        when(despesaRepository.findById(despesaId)).thenReturn(Optional.of(despesa));
        when(despesaRepository.save(any(Despesa.class))).thenAnswer(i -> i.getArguments()[0]);

        // Ação
        Despesa resultado = despesaService.registrarPagamento(despesaId, valor, "REF123", "Obs", 10L);

        // Verificação: o serviço publica o evento de domínio em vez de chamar
        // diretamente a Tesouraria/Contabilidade.
        assertEquals(StatusDespesa.PAGA, resultado.getStatus());

        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher).publishEvent(captor.capture());
        DespesaPagaEvent event = (DespesaPagaEvent) captor.getValue();
        assertEquals(despesaId, event.despesaId());
        assertEquals(valor, event.valor());
        assertEquals(7L, event.fornecedorId());
        assertEquals(10L, event.contaBancariaId());
        assertEquals("REF123", event.referencia());
    }
}
