package ao.allon.kubata.rh.listener;

import ao.allon.kubata.core.domain.PlanoConta;
import ao.allon.kubata.core.events.FolhaProcessadaEvent;
import ao.allon.kubata.core.license.ModuloLicencaService;
import ao.allon.kubata.core.repository.PlanoContaRepository;
import ao.allon.kubata.core.service.ContabilidadeService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Listener de integração automática do fecho de RH com a Contabilidade.
 *
 * <p>Reage ao {@link FolhaProcessadaEvent} publicado pelo
 * {@code FolhaPagamentoService} e gera o lançamento automático da folha:</p>
 * <ul>
 *   <li>D: {@code 75.1} — Custos com Pessoal</li>
 *   <li>C: {@code 36.1} — Pessoal (Remunerações a Pagar)</li>
 * </ul>
 *
 * <p>Substitui a chamada direta que o serviço de RH fazia ao serviço de
 * contabilidade, eliminando o acoplamento. A propagação
 * {@link Propagation#MANDATORY} garante a execução dentro da transação do
 * processamento da folha: qualquer falha reverte integralmente. A verificação
 * de licença permite desativar o lançamento automático sem alterar código.</p>
 */
@Component
public class FolhaPagamentoListener {

    private static final Logger log = LoggerFactory.getLogger(FolhaPagamentoListener.class);

    /** Código do módulo de contabilidade na tabela de licenciamento. */
    private static final String MODULO_CONTABILIDADE = "CONTABILIDADE";

    private final ContabilidadeService contabilidadeService;
    private final PlanoContaRepository planoContaRepository;
    private final ModuloLicencaService moduloLicencaService;

    public FolhaPagamentoListener(ContabilidadeService contabilidadeService,
                                  PlanoContaRepository planoContaRepository,
                                  ModuloLicencaService moduloLicencaService) {
        this.contabilidadeService = contabilidadeService;
        this.planoContaRepository = planoContaRepository;
        this.moduloLicencaService = moduloLicencaService;
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onFolhaProcessada(FolhaProcessadaEvent event) {
        if (!moduloLicencaService.isAtivo(MODULO_CONTABILIDADE)) {
            log.debug("Módulo CONTABILIDADE inativo: lançamento da folha {}/{} ignorado.",
                    event.mes(), event.ano());
            return;
        }

        PlanoConta contaCustos = planoContaRepository.findByCodigo("75.1")
                .orElseThrow(() -> new IllegalStateException("Conta 75.1 (Custos com Pessoal) não encontrada no plano único."));
        PlanoConta contaPessoal = planoContaRepository.findByCodigo("36.1")
                .orElseThrow(() -> new IllegalStateException("Conta 36.1 (Pessoal) não encontrada no plano único."));

        contabilidadeService.lancar(
                event.data(),
                contaCustos,
                contaPessoal,
                event.totalSalarios(),
                "Processamento de Salários - Mês " + event.mes() + "/" + event.ano(),
                "FOLHA-" + event.ano() + "-" + event.mes(),
                "RH_SALARIOS",
                null
        );
    }
}
