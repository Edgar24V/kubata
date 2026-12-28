package ao.allon.kubata.pdvservice.service;

import ao.allon.kubata.contabilidade.service.ContabilidadeService;
import ao.allon.kubata.faturacao.domain.*;
import ao.allon.kubata.faturacao.domain.enums.MetodoPagamento;
import ao.allon.kubata.faturacao.domain.enums.StatusCaixa;
import ao.allon.kubata.faturacao.domain.enums.StatusFatura;
import ao.allon.kubata.faturacao.domain.enums.TipoDocumento;
import ao.allon.kubata.faturacao.domain.enums.TipoMovimento;
import ao.allon.kubata.faturacao.repository.CaixaRepository;
import ao.allon.kubata.faturacao.repository.FaturaRepository;
import ao.allon.kubata.faturacao.repository.MovimentoCaixaRepository;
import ao.allon.kubata.faturacao.service.*;
import ao.allon.kubata.pdvservice.domain.PagamentoDocumento;
import ao.allon.kubata.pdvservice.domain.PostoPdv;
import ao.allon.kubata.pdvservice.dto.*;
import ao.allon.kubata.pdvservice.repository.PagamentoDocumentoRepository;
import ao.allon.kubata.pdvservice.repository.PostoPdvRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/**
 * Orquestração transacional do checkout PDV.
 *
 * <p>Nunca persiste repositórios diretamente fora do fluxo: toda a venda é
 * coordenada aqui — Fatura (faturacao), stock (inventário/FEFO), pagamentos
 * (pagamentos_documento) e movimentos de caixa — numa única transação.</p>
 */
@Service
public class PdvCheckoutService {

    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final BigDecimal CENTAVO = new BigDecimal("0.01");

    private final PostoPdvRepository postoPdvRepository;
    private final PagamentoDocumentoRepository pagamentoDocumentoRepository;
    private final ProdutoService produtoService;
    private final ClienteService clienteService;
    private final FaturaService faturaService;
    private final SerieService serieService;
    private final CaixaService caixaService;
    private final EstoqueService estoqueService;
    private final SessionManager sessionManager;
    private final AuditLogService auditLogService;
    private final MovimentoCaixaRepository movimentoCaixaRepository;
    private final CaixaRepository caixaRepository;
    private final FaturaRepository faturaRepository;
    private final ObjectProvider<ContabilidadeService> contabilidadeServiceProvider;

    public PdvCheckoutService(PostoPdvRepository postoPdvRepository,
                               PagamentoDocumentoRepository pagamentoDocumentoRepository,
                               ProdutoService produtoService,
                               ClienteService clienteService,
                               FaturaService faturaService,
                               SerieService serieService,
                               CaixaService caixaService,
                               EstoqueService estoqueService,
                               SessionManager sessionManager,
                               AuditLogService auditLogService,
                               MovimentoCaixaRepository movimentoCaixaRepository,
                               CaixaRepository caixaRepository,
                               FaturaRepository faturaRepository,
                               ObjectProvider<ContabilidadeService> contabilidadeServiceProvider) {
        this.postoPdvRepository = postoPdvRepository;
        this.pagamentoDocumentoRepository = pagamentoDocumentoRepository;
        this.produtoService = produtoService;
        this.clienteService = clienteService;
        this.faturaService = faturaService;
        this.serieService = serieService;
        this.caixaService = caixaService;
        this.estoqueService = estoqueService;
        this.sessionManager = sessionManager;
        this.auditLogService = auditLogService;
        this.movimentoCaixaRepository = movimentoCaixaRepository;
        this.caixaRepository = caixaRepository;
        this.faturaRepository = faturaRepository;
        this.contabilidadeServiceProvider = contabilidadeServiceProvider;
    }

    /**
     * Finaliza uma venda PDV de forma atómica e idempotente.
     */
    @Transactional(rollbackFor = Exception.class)
    public PdvVendaResultado finalizarVenda(PdvVendaCommand cmd) {
        if (cmd == null || cmd.getItens() == null || cmd.getItens().isEmpty()) {
            throw new IllegalArgumentException("A venda deve conter pelo menos um item.");
        }

        // Idempotência: retry do cliente POS com a mesma chave devolve a venda original
        if (cmd.getIdempotencyKey() != null && !cmd.getIdempotencyKey().isBlank()) {
            Optional<PagamentoDocumento> existente =
                    pagamentoDocumentoRepository.findFirstByIdempotencyKeyOrderById(cmd.getIdempotencyKey());
            if (existente.isPresent()) {
                PagamentoDocumento doc = existente.get();
                List<PagamentoDocumento> docs = pagamentoDocumentoRepository.findByFaturaId(doc.getFatura().getId());
                BigDecimal troco = docs.stream().map(PagamentoDocumento::getTroco).reduce(ZERO, BigDecimal::add);
                return new PdvVendaResultado(doc.getFatura(), troco, docs);
            }
        }

        // Posto (opcional) e caixa aberto (obrigatório)
        PostoPdv posto = null;
        if (cmd.getPostoId() != null) {
            posto = postoPdvRepository.findById(cmd.getPostoId())
                    .orElseThrow(() -> new IllegalArgumentException("Posto PDV não encontrado: " + cmd.getPostoId()));
            if (!Boolean.TRUE.equals(posto.getActive())) {
                throw new IllegalStateException("O posto " + posto.getNome() + " está inactivo.");
            }
        }
        Caixa caixa = caixaService.getCaixaAberto();

        // Cliente (Consumidor Final por defeito)
        Cliente cliente = cmd.getClienteId() != null
                ? clienteService.findById(cmd.getClienteId())
                        .orElseThrow(() -> new IllegalArgumentException("Cliente não encontrado: " + cmd.getClienteId()))
                : consumidorFinal();

        // Montar fatura FR em rascunho
        Fatura fatura = new Fatura();
        fatura.setCliente(cliente);
        fatura.setTipoDocumento(TipoDocumento.FATURA_RECIBO);
        fatura.setDataEmissao(LocalDate.now());
        fatura.setDataVencimento(LocalDate.now());
        fatura.setStatus(StatusFatura.RASCUNHO);
        try {
            Usuario operador = sessionManager.getUsuario();
            if (operador != null) fatura.setUsuario(operador);
        } catch (Exception ignore) {
            // sessão sem utilizador faturacao — não bloquear a venda
        }
        Serie serie = (posto != null && posto.getSerie() != null)
                ? posto.getSerie()
                : serieService.findPadrao(TipoDocumento.FATURA_RECIBO)
                        .orElseGet(() -> serieService.criarSeriePadrao(TipoDocumento.FATURA_RECIBO));
        fatura.setSerie(serie);
        fatura.setObservacoes(cmd.getObservacoes());

        // Itens + validação de stock
        for (PdvItemCommand itemCmd : cmd.getItens()) {
            boolean temDecimal = itemCmd.getQuantidadeDecimal() != null
                    && itemCmd.getQuantidadeDecimal().signum() > 0;
            boolean temInteira = itemCmd.getQuantidade() != null && itemCmd.getQuantidade() > 0;
            if (itemCmd.getProdutoId() == null || (!temDecimal && !temInteira)) {
                throw new IllegalArgumentException("Item inválido: produto e quantidade positiva são obrigatórios.");
            }
            Produto produto = produtoService.findById(itemCmd.getProdutoId())
                    .orElseThrow(() -> new IllegalArgumentException("Produto não encontrado: " + itemCmd.getProdutoId()));

            // Quantidade para efeitos de stock: a balança vende por peso (decimal),
            // mas o stock é contabilizado em unidades inteiras (arredondado, nunca < 1).
            int qtdStock = temDecimal
                    ? Math.max(1, itemCmd.getQuantidadeDecimal().setScale(0, java.math.RoundingMode.HALF_UP).intValue())
                    : itemCmd.getQuantidade();

            boolean ignorarStock = posto != null
                    && (Boolean.TRUE.equals(posto.getPermitirStockNegativo())
                        || "IGNORAR".equalsIgnoreCase(posto.getRupturaStockModo()));
            if (!produto.isServico() && !ignorarStock
                    && !estoqueService.canConsumeByFEFO(produto, qtdStock)) {
                throw new IllegalStateException("Stock insuficiente para " + produto.getNome()
                        + " (política de ruptura do posto: "
                        + (posto != null && posto.getRupturaStockModo() != null ? posto.getRupturaStockModo() : "BLOQUEAR") + ").");
            }

            ItemFatura item = new ItemFatura();
            item.setProduto(produto);
            item.setDescricao(produto.getNome());
            if (temDecimal) {
                item.setQuantidadeDecimal(itemCmd.getQuantidadeDecimal());
                if (item.getQuantidade() == null) item.setQuantidade(qtdStock);
            } else {
                item.setQuantidade(itemCmd.getQuantidade());
            }
            item.setPrecoUnitario(itemCmd.getPrecoUnitario() != null
                    ? itemCmd.getPrecoUnitario() : produto.getPrecoUnitario());
            item.setPercentualIva(produto.getPercentualIva() != null
                    ? produto.getPercentualIva() : new BigDecimal("14.00"));
            item.setLote(itemCmd.getLote());
            if (itemCmd.getDescontoPercentual() != null) {
                item.setDescontoPercentual(itemCmd.getDescontoPercentual());
            }
            aplicarIsencaoSeNecessario(item);
            item.calculateTotals();
            fatura.addItem(item);
        }

        // Desconto global
        BigDecimal descontoPct = cmd.getDescontoPercentual();
        if (descontoPct != null && descontoPct.signum() > 0) {
            if (posto != null && posto.getDescontoMaxPercentual() != null
                    && descontoPct.compareTo(posto.getDescontoMaxPercentual()) > 0) {
                throw new IllegalArgumentException("Desconto " + descontoPct + "% excede o máximo do posto ("
                        + posto.getDescontoMaxPercentual() + "%).");
            }
            BigDecimal discountAmount = fatura.getTotal()
                    .multiply(descontoPct).divide(BigDecimal.valueOf(100), 2, java.math.RoundingMode.HALF_UP);
            if (discountAmount.signum() > 0) {
                ItemFatura descontoItem = new ItemFatura();
                descontoItem.setDescricao("Desconto");
                descontoItem.setQuantidade(1);
                descontoItem.setPrecoUnitario(discountAmount.negate());
                descontoItem.setPercentualIva(ZERO);
                descontoItem.setCodigoIsencao("M00");
                descontoItem.setMotivoIsencao("Desconto PDV");
                descontoItem.calculateTotals();
                fatura.addItem(descontoItem);
            }
        }

        // Pagamentos: consolidar parcelas por método e validar cobertura
        Map<MetodoPagamento, BigDecimal> pagamentosMap = consolidarPagamentos(cmd.getPagamentos());
        BigDecimal total = fatura.getTotal();
        BigDecimal totalPago = pagamentosMap.values().stream().reduce(ZERO, BigDecimal::add);
        if (totalPago.subtract(total).compareTo(CENTAVO.negate()) < 0) {
            throw new IllegalStateException("Pagamento insuficiente. Total: " + total
                    + " | Pago: " + totalPago);
        }
        BigDecimal troco = totalPago.subtract(total).max(ZERO);
        if (troco.signum() > 0 && !pagamentosMap.containsKey(MetodoPagamento.DINHEIRO)) {
            throw new IllegalStateException("Troco só pode ser atribuído a pagamento em numerário.");
        }

        fatura.setMetodoPagamento(metodoPrincipal(pagamentosMap));
        for (Map.Entry<MetodoPagamento, BigDecimal> entry : pagamentosMap.entrySet()) {
            fatura.addPagamento(new Pagamento(entry.getKey(), entry.getValue()));
        }

        // Emissão atómica (numeração de série, hash AGT, saída de stock produto)
        fatura = faturaService.salvarEEmitir(fatura);

        // Consumo de stock no armazém (lote específico ou FEFO/FIFO)
        Armazem armazem = (posto != null && posto.getArmazem() != null)
                ? posto.getArmazem() : estoqueService.getArmazemPrincipal();
        for (ItemFatura item : fatura.getItens()) {
            Produto prod = item.getProduto();
            if (prod == null || prod.isServico() || item.getQuantidade() == null) continue;
            try {
                String loteItem = item.getLote();
                if (loteItem != null && !loteItem.isBlank() && !"MISTO".equalsIgnoreCase(loteItem)) {
                    try {
                        estoqueService.removerStock(prod, armazem, item.getQuantidade(), loteItem,
                                "Venda " + fatura.getNumero());
                    } catch (Exception e) {
                        estoqueService.consumirPorFIFOWithBreakdown(prod, item.getQuantidade(),
                                "Venda " + fatura.getNumero());
                    }
                } else {
                    estoqueService.consumirPorFIFOWithBreakdown(prod, item.getQuantidade(),
                            "Venda " + fatura.getNumero());
                }
            } catch (Exception ex) {
                auditLogService.log("PDV_STOCK_ERROR",
                        "Erro ao abater stock de " + prod.getNome() + " na venda " + fatura.getNumero() + ": " + ex.getMessage());
            }
        }

        // Pagamentos documento + movimentos de caixa (valor líquido, desconto do troco em numerário)
        List<PagamentoDocumento> docs = new ArrayList<>();
        Map<String, BigDecimal> valoresPorConta = new LinkedHashMap<>();
        for (Map.Entry<MetodoPagamento, BigDecimal> entry : pagamentosMap.entrySet()) {
            BigDecimal trocoDoc = ZERO;
            if (entry.getKey() == MetodoPagamento.DINHEIRO && troco.signum() > 0) {
                trocoDoc = troco.min(entry.getValue());
            }
            BigDecimal liquidoMetodo = entry.getValue().subtract(trocoDoc);
            PagamentoDocumento doc = new PagamentoDocumento(
                    fatura, caixa, posto, entry.getKey(), entry.getValue(), trocoDoc,
                    cmd.getIdempotencyKey());
            docs.add(pagamentoDocumentoRepository.save(doc));
            caixaService.registrarVenda(liquidoMetodo, entry.getKey());

            String contaContabil = entry.getKey() == MetodoPagamento.DINHEIRO
                    ? ContabilidadeService.CONTA_CAIXA
                    : ContabilidadeService.CONTA_BANCOS_TPA;
            valoresPorConta.merge(contaContabil, liquidoMetodo, BigDecimal::add);
        }

        // Integração contabilística (partidas dobradas)
        ContabilidadeService contabilidade = contabilidadeServiceProvider.getIfAvailable();
        if (contabilidade != null) {
            contabilidade.registarVendaPdv(
                    fatura.getId(),
                    fatura.getNumero(),
                    fatura.getTotal(),
                    fatura.getIva(),
                    valoresPorConta,
                    true);
        }

        auditLogService.log("PDV_VENDA",
                "Venda " + fatura.getNumero() + " | Total: " + total + " | Troco: " + troco
                        + (posto != null ? " | Posto: " + posto.getCodigo() : ""));

        return new PdvVendaResultado(fatura, troco, docs);
    }

    /**
     * Estorno/devolução de uma venda PDV: emite Nota de Crédito (que já repõe o
     * stock do produto via processarEmissao) e regista o estorno no caixa.
     */
    @Transactional(rollbackFor = Exception.class)
    public Fatura estornarVenda(Long faturaId, String motivo) {
        if (motivo == null || motivo.isBlank()) {
            throw new IllegalArgumentException("O motivo do estorno é obrigatório.");
        }
        Fatura fatura = faturaService.findByIdWithItens(faturaId)
                .orElseThrow(() -> new IllegalArgumentException("Fatura não encontrada: " + faturaId));
        if (fatura.getTipoDocumento() != TipoDocumento.FATURA_RECIBO) {
            throw new IllegalStateException("Só é possível estornar Faturas-Recibo emitidas no PDV.");
        }
        // Estorno financeiro exige turno aberto para manter a reconciliação do caixa
        Caixa caixa = caixaService.getCaixaAberto();

        // NC: repõe produto.stock via processarEmissao (registarEntrada)
        Fatura notaCredito = faturaService.emitirNotaCredito(faturaId, motivo);

        // Repõe stock no armazém (a emissão da FR consumiu via lote/FEFO)
        Armazem armazem = estoqueService.getArmazemPrincipal();
        for (ItemFatura item : fatura.getItens()) {
            Produto prod = item.getProduto();
            if (prod == null || prod.isServico() || item.getQuantidade() == null) continue;
            try {
                estoqueService.adicionarStock(prod, armazem, item.getQuantidade(), item.getLote(),
                        null, "Estorno " + fatura.getNumero(), null);
            } catch (Exception e) {
                auditLogService.log("PDV_ESTORNO_STOCK",
                        "Falha ao repor stock de " + prod.getNome() + " (estorno " + fatura.getNumero() + "): " + e.getMessage());
            }
        }

        MetodoPagamento metodo = fatura.getMetodoPagamento() != null
                ? fatura.getMetodoPagamento() : MetodoPagamento.DINHEIRO;
        caixaService.registrarEstorno(fatura.getTotal(), "Estorno " + fatura.getNumero() + ": " + motivo, metodo);

        ContabilidadeService contabilidade = contabilidadeServiceProvider.getIfAvailable();
        if (contabilidade != null) {
            String contaContabil = metodo == MetodoPagamento.DINHEIRO
                    ? ContabilidadeService.CONTA_CAIXA
                    : ContabilidadeService.CONTA_BANCOS_TPA;
            contabilidade.registarEstornoPdv(
                    notaCredito.getId(),
                    notaCredito.getNumero(),
                    notaCredito.getTotal(),
                    notaCredito.getIva(),
                    contaContabil);
        }

        auditLogService.log("PDV_ESTORNO",
                "Estorno " + fatura.getNumero() + " | NC: " + notaCredito.getNumero() + " | Motivo: " + motivo
                        + " | Caixa: " + caixa.getId());
        return notaCredito;
    }

    @Transactional(rollbackFor = Exception.class)
    public Fatura estornarPorNumero(String numero, String motivo) {
        if (numero == null || numero.isBlank()) {
            throw new IllegalArgumentException("O número da fatura é obrigatório.");
        }
        Fatura fatura = faturaRepository.findByNumero(numero.trim())
                .orElseThrow(() -> new IllegalArgumentException("Fatura não encontrada: " + numero));
        return estornarVenda(fatura.getId(), motivo);
    }

    @Transactional(readOnly = true)
    public Fatura findFaturaParaReimpressao(String numero) {
        if (numero == null || numero.isBlank()) {
            throw new IllegalArgumentException("O número da fatura é obrigatório.");
        }
        Fatura fatura = faturaRepository.findWithDetailsByNumero(numero.trim())
                .orElseThrow(() -> new IllegalArgumentException("Documento não encontrado: " + numero));
        // Garantir carregamento dos itens dentro da transação
        return faturaRepository.findByIdWithItens(fatura.getId()).orElse(fatura);
    }

    @Transactional
    public void registrarAberturaGaveta(Long postoId, String motivo) {
        String obs = (motivo == null || motivo.isBlank()) ? "Abertura manual de gaveta" : motivo.trim();
        auditLogService.log("PDV_ABRIR_GAVETA",
                "Abertura manual de gaveta"
                        + (postoId != null ? " | Posto ID: " + postoId : "")
                        + " | Motivo: " + obs);
    }

    /**
     * Fecho cego de turno: o operador informa os valores contados sem ver os
     * esperados. O sistema calcula os esperados, compara e só então fecha.
     * Divergência acima da tolerância exige justificativa.
     */
    @Transactional(rollbackFor = Exception.class)
    public FechoResultado fecharTurnoCego(FecharTurnoCommand cmd) {
        if (cmd == null) throw new IllegalArgumentException("Comando de fecho obrigatório.");

        Caixa caixa = cmd.getCaixaId() != null
                ? caixaPeloId(cmd.getCaixaId())
                : caixaService.getCaixaAberto();
        if (caixa.getStatus() == StatusCaixa.FECHADO) {
            throw new IllegalStateException("O turno de caixa já está fechado.");
        }

        Map<String, BigDecimal> esperado = totaisEsperados(caixa.getId());
        Map<String, BigDecimal> contado = new LinkedHashMap<>();
        contado.put("DINHEIRO", nz(cmd.getSaldoContadoDinheiro()));
        contado.put("CARTAO_POS", nz(cmd.getSaldoContadoTpa()));
        contado.put("TRANSFERENCIA_BANCARIA", nz(cmd.getSaldoContadoTransferencia()));

        Map<String, BigDecimal> diferenca = new LinkedHashMap<>();
        BigDecimal tolerancia = cmd.getTolerancia() != null ? cmd.getTolerancia() : ZERO;
        boolean exigeJustificativa = false;
        for (String metodo : contado.keySet()) {
            BigDecimal dif = contado.get(metodo).subtract(esperado.getOrDefault(metodo, ZERO));
            diferenca.put(metodo, dif);
            if (dif.abs().compareTo(tolerancia) > 0) exigeJustificativa = true;
        }
        if (exigeJustificativa && (cmd.getJustificativa() == null || cmd.getJustificativa().isBlank())) {
            throw new IllegalStateException("Fecho cego: divergência superior à tolerância ("
                    + tolerancia + ") — a justificativa é obrigatória.");
        }

        String obs = montarObservacoesFecho(esperado, contado, diferenca, cmd);
        caixa = caixaService.fecharCaixa(caixa.getId(), nz(cmd.getSaldoContadoDinheiro()), obs);

        FechoResultado resultado = new FechoResultado();
        resultado.setCaixa(caixa);
        resultado.setEsperado(esperado);
        resultado.setContado(contado);
        resultado.setDiferenca(diferenca);

        auditLogService.log("PDV_FECHO",
                "Fecho cego caixa " + caixa.getId() + " | Esperado DIN=" + esperado.get("DINHEIRO")
                        + " TPA=" + esperado.get("CARTAO_POS") + " TRF=" + esperado.get("TRANSFERENCIA_BANCARIA")
                        + " | Diferenças: " + diferenca
                        + (cmd.getJustificativa() != null ? " | Justificativa: " + cmd.getJustificativa() : ""));
        return resultado;
    }

    /** Mapa Z / conferência pós-fecho (esperados por método + totais do caixa). */
    @Transactional(readOnly = true)
    public Map<String, Object> obterMapaZ(Long caixaId) {
        Caixa caixa = caixaPeloId(caixaId);
        Map<String, Object> mapa = new LinkedHashMap<>();
        mapa.put("caixa", caixa);
        mapa.put("totaisEsperados", totaisEsperados(caixaId));
        mapa.put("pagamentosDocumento", pagamentoDocumentoRepository.findByCaixaId(caixaId));
        return mapa;
    }

    private Caixa caixaPeloId(Long id) {
        // CaixaRepository não está exposto via serviço; usa-se o repositório do módulo faturacao
        return caixaRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Caixa não encontrado: " + id));
    }

    // ---- helpers ----

    private Cliente consumidorFinal() {
        return clienteService.findAll().stream()
                .filter(c -> "Consumidor Final".equalsIgnoreCase(c.getNome()))
                .findFirst()
                .orElseGet(() -> {
                    Cliente novo = new Cliente();
                    novo.setNome("Consumidor Final");
                    novo.setNif("999999999");
                    novo.setTipo(ao.allon.kubata.faturacao.domain.enums.TipoCliente.PARTICULAR);
                    return clienteService.save(novo);
                });
    }

    private void aplicarIsencaoSeNecessario(ItemFatura item) {
        if (item.getPercentualIva() != null && item.getPercentualIva().compareTo(ZERO) == 0) {
            if (item.getCodigoIsencao() == null || item.getCodigoIsencao().isBlank()) {
                Produto p = item.getProduto();
                if (p != null && p.getImposto() != null && p.getImposto().getCodigoIsencao() != null) {
                    item.setCodigoIsencao(p.getImposto().getCodigoIsencao());
                    item.setMotivoIsencao(p.getImposto().getDescricaoIsencao());
                } else {
                    item.setCodigoIsencao("M00");
                    item.setMotivoIsencao("Regime Simplificado");
                }
            }
        }
    }

    private Map<MetodoPagamento, BigDecimal> consolidarPagamentos(List<ParcelaPagamento> parcelas) {
        if (parcelas == null || parcelas.isEmpty()) {
            throw new IllegalArgumentException("É obrigatório informar pelo menos uma forma de pagamento.");
        }
        Map<MetodoPagamento, BigDecimal> mapa = new EnumMap<>(MetodoPagamento.class);
        for (ParcelaPagamento p : parcelas) {
            if (p.getMetodo() == null || p.getValor() == null || p.getValor().signum() <= 0) {
                throw new IllegalArgumentException("Parcela de pagamento inválida.");
            }
            mapa.merge(p.getMetodo(), p.getValor(), BigDecimal::add);
        }
        return mapa;
    }

    private MetodoPagamento metodoPrincipal(Map<MetodoPagamento, BigDecimal> pagamentos) {
        if (pagamentos.size() == 1) return pagamentos.keySet().iterator().next();
        for (MetodoPagamento m : new MetodoPagamento[]{
                MetodoPagamento.CARTAO_POS, MetodoPagamento.DINHEIRO,
                MetodoPagamento.TRANSFERENCIA_BANCARIA, MetodoPagamento.MOBILE_MONEY,
                MetodoPagamento.CHEQUE}) {
            if (pagamentos.containsKey(m)) return m;
        }
        return pagamentos.keySet().iterator().next();
    }

    /** Totais esperados por método, replicando a lógica de CaixaService.fecharCaixa. */
    private Map<String, BigDecimal> totaisEsperados(Long caixaId) {
        Map<String, BigDecimal> totais = new LinkedHashMap<>();
        totais.put("DINHEIRO", ZERO);
        totais.put("CARTAO_POS", ZERO);
        totais.put("TRANSFERENCIA_BANCARIA", ZERO);

        for (MovimentoCaixa m : movimentoCaixaRepository.findByCaixaId(caixaId)) {
            MetodoPagamento metodo = m.getMetodoPagamento();
            if (metodo == null) continue;
            String chave = metodo.name();
            if (!totais.containsKey(chave)) continue;
            boolean entrada = m.getTipo() == TipoMovimento.VENDA
                    || m.getTipo() == TipoMovimento.ABERTURA
                    || m.getTipo() == TipoMovimento.SUPRIMENTO;
            BigDecimal valor = m.getValor() != null ? m.getValor() : ZERO;
            totais.put(chave, entrada ? totais.get(chave).add(valor) : totais.get(chave).subtract(valor));
        }
        return totais;
    }

    private String montarObservacoesFecho(Map<String, BigDecimal> esperado,
                                          Map<String, BigDecimal> contado,
                                          Map<String, BigDecimal> diferenca,
                                          FecharTurnoCommand cmd) {
        StringBuilder sb = new StringBuilder();
        if (cmd.getObservacoes() != null && !cmd.getObservacoes().isBlank()) {
            sb.append(cmd.getObservacoes()).append(" | ");
        }
        sb.append("FECHO CEGO | Esperado DIN=").append(esperado.get("DINHEIRO"))
                .append(" TPA=").append(esperado.get("CARTAO_POS"))
                .append(" TRF=").append(esperado.get("TRANSFERENCIA_BANCARIA"))
                .append(" | Contado DIN=").append(contado.get("DINHEIRO"))
                .append(" TPA=").append(contado.get("CARTAO_POS"))
                .append(" TRF=").append(contado.get("TRANSFERENCIA_BANCARIA"))
                .append(" | Diferenças=").append(diferenca);
        if (cmd.getJustificativa() != null && !cmd.getJustificativa().isBlank()) {
            sb.append(" | Justificativa: ").append(cmd.getJustificativa());
        }
        return sb.toString();
    }

    private BigDecimal nz(BigDecimal v) {
        return v != null ? v : ZERO;
    }
}
