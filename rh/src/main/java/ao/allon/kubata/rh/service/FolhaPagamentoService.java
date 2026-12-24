package ao.allon.kubata.rh.service;

import ao.allon.kubata.core.events.FolhaProcessadaEvent;
import ao.allon.kubata.rh.domain.Colaborador;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Service
public class FolhaPagamentoService {

    private final ApplicationEventPublisher eventPublisher;
    private final ColaboradorService colaboradorService;

    public FolhaPagamentoService(ApplicationEventPublisher eventPublisher,
                                 ColaboradorService colaboradorService) {
        this.eventPublisher = eventPublisher;
        this.colaboradorService = colaboradorService;
    }

    /**
     * Processa a folha de pagamento.
     *
     * <p>Concluído o apuramento, é publicado um {@link FolhaProcessadaEvent} com
     * o resumo. O lançamento contabilístico automático (D: 75.1 - Custos com
     * Pessoal / C: 36.1 - Pessoal) é efetuado por um listener registado sobre o
     * barramento de eventos, dentro da mesma transação.</p>
     */
    @Transactional
    public void processarFolha(int mes, int ano) {
        List<Colaborador> colaboradores = colaboradorService.findAtivos();
        BigDecimal totalSalarios = BigDecimal.ZERO;

        for (Colaborador c : colaboradores) {
            if (c.getSalarioBase() != null) {
                totalSalarios = totalSalarios.add(c.getSalarioBase());
            }
        }

        if (totalSalarios.compareTo(BigDecimal.ZERO) > 0) {
            eventPublisher.publishEvent(new FolhaProcessadaEvent(mes, ano, totalSalarios, LocalDate.now()));
        }
    }
}
