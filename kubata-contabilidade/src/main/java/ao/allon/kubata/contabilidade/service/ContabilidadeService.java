package ao.allon.kubata.contabilidade.service;

import ao.allon.kubata.contabilidade.domain.LancamentoContabil;
import ao.allon.kubata.contabilidade.domain.LinhaLancamento;
import ao.allon.kubata.contabilidade.domain.PlanoConta;
import ao.allon.kubata.contabilidade.repository.LancamentoContabilRepository;
import ao.allon.kubata.contabilidade.repository.PlanoContaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Serviço de integração contabilística por partidas dobradas (PGC Angola).
 */
@Service("pdvContabilidadeService")
public class ContabilidadeService {

    public static final String CONTA_CAIXA = "45.1";
    public static final String CONTA_BANCOS_TPA = "43.1";
    public static final String CONTA_VENDAS = "71.1";
    public static final String CONTA_IVA_LIQUIDADO = "34.3";

    private final PlanoContaRepository planoContaRepository;
    private final LancamentoContabilRepository lancamentoRepository;

    public ContabilidadeService(PlanoContaRepository planoContaRepository,
                                LancamentoContabilRepository lancamentoRepository) {
        this.planoContaRepository = planoContaRepository;
        this.lancamentoRepository = lancamentoRepository;
    }

    @Transactional
    public void garantirPlanoContasPadrao() {
        garantirConta(CONTA_CAIXA, "Caixa Geral", PlanoConta.TipoConta.ATIVO, PlanoConta.Natureza.DEVEDORA);
        garantirConta(CONTA_BANCOS_TPA, "Depósitos à Ordem / TPA", PlanoConta.TipoConta.ATIVO, PlanoConta.Natureza.DEVEDORA);
        garantirConta(CONTA_VENDAS, "Vendas de Mercadorias e Produtos", PlanoConta.TipoConta.PROVEITO, PlanoConta.Natureza.CREDORA);
        garantirConta(CONTA_IVA_LIQUIDADO, "Estado — IVA Liquidado", PlanoConta.TipoConta.PASSIVO, PlanoConta.Natureza.CREDORA);
    }

    /**
     * Regista o lançamento contabilístico de uma venda PDV com partidas dobradas.
     *
     * @param faturaId          ID da fatura emitida
     * @param faturaNumero      número fiscal da fatura
     * @param totalLiquido      total líquido (inc. IVA)
     * @param totalIva          total do IVA liquidado
     * @param valoresPorConta   mapa código de conta (45.1 / 43.1) -> valor líquido recebido
     * @param tempoReal         true = INTEGRADO imediato; false = RASCUNHO para fecho diário
     */
    @Transactional(rollbackFor = Exception.class)
    public LancamentoContabil registarVendaPdv(Long faturaId,
                                               String faturaNumero,
                                               BigDecimal totalLiquido,
                                               BigDecimal totalIva,
                                               Map<String, BigDecimal> valoresPorConta,
                                               boolean tempoReal) {
        if (faturaId != null) {
            var existente = lancamentoRepository.findByOrigemTipoAndOrigemId("FATURA_RECIBO", faturaId);
            if (existente.isPresent()) {
                return existente.get();
            }
        }

        garantirPlanoContasPadrao();

        BigDecimal total = nz(totalLiquido);
        BigDecimal iva = nz(totalIva);
        BigDecimal baseTributavel = total.subtract(iva);

        LancamentoContabil lc = new LancamentoContabil();
        lc.setNumero("LC-PDV-" + (faturaId != null ? faturaId : System.currentTimeMillis()));
        lc.setDataLancamento(LocalDateTime.now());
        lc.setDiario("VENDAS");
        lc.setDescricao("Venda PDV " + (faturaNumero != null ? faturaNumero : ""));
        lc.setOrigemTipo("FATURA_RECIBO");
        lc.setOrigemId(faturaId);
        lc.setOrigemNumero(faturaNumero);
        lc.setEstado(tempoReal ? LancamentoContabil.Estado.INTEGRADO : LancamentoContabil.Estado.RASCUNHO);

        // Débitos (Caixa / Bancos-TPA)
        if (valoresPorConta != null && !valoresPorConta.isEmpty()) {
            for (Map.Entry<String, BigDecimal> entry : valoresPorConta.entrySet()) {
                BigDecimal val = nz(entry.getValue());
                if (val.signum() <= 0) continue;
                PlanoConta conta = exigirConta(entry.getKey());
                LinhaLancamento deb = new LinhaLancamento();
                deb.setConta(conta);
                deb.setDescricao("Recebimento " + (faturaNumero != null ? faturaNumero : ""));
                deb.setDebito(val);
                deb.setCredito(BigDecimal.ZERO);
                lc.addLinha(deb);
            }
        } else if (total.signum() > 0) {
            LinhaLancamento deb = new LinhaLancamento();
            deb.setConta(exigirConta(CONTA_CAIXA));
            deb.setDescricao("Recebimento " + (faturaNumero != null ? faturaNumero : ""));
            deb.setDebito(total);
            deb.setCredito(BigDecimal.ZERO);
            lc.addLinha(deb);
        }

        // Crédito Vendas
        if (baseTributavel.signum() > 0) {
            LinhaLancamento credVenda = new LinhaLancamento();
            credVenda.setConta(exigirConta(CONTA_VENDAS));
            credVenda.setDescricao("Proveito venda " + (faturaNumero != null ? faturaNumero : ""));
            credVenda.setDebito(BigDecimal.ZERO);
            credVenda.setCredito(baseTributavel);
            lc.addLinha(credVenda);
        }

        // Crédito IVA Liquidado
        if (iva.signum() > 0) {
            LinhaLancamento credIva = new LinhaLancamento();
            credIva.setConta(exigirConta(CONTA_IVA_LIQUIDADO));
            credIva.setDescricao("IVA liquidado " + (faturaNumero != null ? faturaNumero : ""));
            credIva.setDebito(BigDecimal.ZERO);
            credIva.setCredito(iva);
            lc.addLinha(credIva);
        }

        validarPartidasDobradas(lc);
        return lancamentoRepository.save(lc);
    }

    /**
     * Regista o estorno contabilístico (Nota de Crédito) invertendo débito e crédito.
     */
    @Transactional(rollbackFor = Exception.class)
    public LancamentoContabil registarEstornoPdv(Long notaCreditoId,
                                                 String notaCreditoNumero,
                                                 BigDecimal totalLiquido,
                                                 BigDecimal totalIva,
                                                 String contaTesouraria) {
        if (notaCreditoId != null) {
            var existente = lancamentoRepository.findByOrigemTipoAndOrigemId("NOTA_CREDITO", notaCreditoId);
            if (existente.isPresent()) {
                return existente.get();
            }
        }

        garantirPlanoContasPadrao();

        BigDecimal total = nz(totalLiquido).abs();
        BigDecimal iva = nz(totalIva).abs();
        BigDecimal base = total.subtract(iva);

        LancamentoContabil lc = new LancamentoContabil();
        lc.setNumero("LC-NC-" + (notaCreditoId != null ? notaCreditoId : System.currentTimeMillis()));
        lc.setDataLancamento(LocalDateTime.now());
        lc.setDiario("VENDAS");
        lc.setDescricao("Estorno / Nota de Crédito " + (notaCreditoNumero != null ? notaCreditoNumero : ""));
        lc.setOrigemTipo("NOTA_CREDITO");
        lc.setOrigemId(notaCreditoId);
        lc.setOrigemNumero(notaCreditoNumero);
        lc.setEstado(LancamentoContabil.Estado.INTEGRADO);

        if (base.signum() > 0) {
            LinhaLancamento debVenda = new LinhaLancamento();
            debVenda.setConta(exigirConta(CONTA_VENDAS));
            debVenda.setDescricao("Anulação proveito " + notaCreditoNumero);
            debVenda.setDebito(base);
            debVenda.setCredito(BigDecimal.ZERO);
            lc.addLinha(debVenda);
        }

        if (iva.signum() > 0) {
            LinhaLancamento debIva = new LinhaLancamento();
            debIva.setConta(exigirConta(CONTA_IVA_LIQUIDADO));
            debIva.setDescricao("Regularização IVA " + notaCreditoNumero);
            debIva.setDebito(iva);
            debIva.setCredito(BigDecimal.ZERO);
            lc.addLinha(debIva);
        }

        if (total.signum() > 0) {
            String conta = (contaTesouraria != null && !contaTesouraria.isBlank()) ? contaTesouraria : CONTA_CAIXA;
            LinhaLancamento credCaixa = new LinhaLancamento();
            credCaixa.setConta(exigirConta(conta));
            credCaixa.setDescricao("Devolução " + notaCreditoNumero);
            credCaixa.setDebito(BigDecimal.ZERO);
            credCaixa.setCredito(total);
            lc.addLinha(credCaixa);
        }

        validarPartidasDobradas(lc);
        return lancamentoRepository.save(lc);
    }

    /**
     * Integra todos os lançamentos em rascunho num lote.
     */
    @Transactional(rollbackFor = Exception.class)
    public int integrarLotePendentes() {
        List<LancamentoContabil> rascunhos = lancamentoRepository.findByEstado(LancamentoContabil.Estado.RASCUNHO);
        for (LancamentoContabil lc : rascunhos) {
            validarPartidasDobradas(lc);
            lc.setEstado(LancamentoContabil.Estado.INTEGRADO);
            lancamentoRepository.save(lc);
        }
        return rascunhos.size();
    }

    private void validarPartidasDobradas(LancamentoContabil lc) {
        BigDecimal deb = lc.getTotalDebito();
        BigDecimal cred = lc.getTotalCredito();
        if (deb.compareTo(cred) != 0) {
            throw new IllegalStateException("Lançamento contabilístico desequilibrado: débito=" + deb + " crédito=" + cred);
        }
    }

    private PlanoConta garantirConta(String codigo, String designacao,
                                     PlanoConta.TipoConta tipo, PlanoConta.Natureza natureza) {
        return planoContaRepository.findByCodigo(codigo).orElseGet(() -> {
            PlanoConta c = new PlanoConta();
            c.setCodigo(codigo);
            c.setDesignacao(designacao);
            c.setTipo(tipo);
            c.setNatureza(natureza);
            c.setAceitaLancamentos(true);
            return planoContaRepository.save(c);
        });
    }

    private PlanoConta exigirConta(String codigo) {
        return planoContaRepository.findByCodigo(codigo)
                .orElseThrow(() -> new IllegalStateException("Conta contabilística não encontrada: " + codigo));
    }

    private BigDecimal nz(BigDecimal v) {
        return v != null ? v : BigDecimal.ZERO;
    }
}
