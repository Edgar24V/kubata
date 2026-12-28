package ao.allon.kubata.faturacao.service;

import ao.allon.kubata.faturacao.domain.Cliente;
import ao.allon.kubata.faturacao.domain.Fatura;
import ao.allon.kubata.faturacao.domain.ItemFatura;
import ao.allon.kubata.faturacao.domain.Serie;
import ao.allon.kubata.faturacao.domain.enums.StatusFatura;
import ao.allon.kubata.faturacao.domain.enums.TipoDocumento;
import ao.allon.kubata.faturacao.repository.FaturaRepository;
import ao.allon.kubata.faturacao.repository.ItemFaturaRepository;
import ao.allon.kubata.faturacao.repository.ReciboRepository;
import ao.allon.kubata.core.events.DocumentoLinha;
import ao.allon.kubata.faturacao.events.DocumentoFaturacaoGravadoEvent;
import ao.allon.kubata.core.events.FaturaEmitidaEvent;
import ao.allon.kubata.core.events.NotaCreditoEmitidaEvent;
import ao.allon.kubata.faturacao.domain.enums.DocumentCancelReason;
import ao.allon.kubata.faturacao.domain.enums.DocumentStatus;
import ao.allon.kubata.faturacao.service.agt.AGTElectronicInvoiceService;
import ao.allon.kubata.faturacao.service.agt.AGTInvoiceData;
import ao.allon.kubata.faturacao.service.agt.AGTService;
import ao.allon.kubata.faturacao.service.agt.JWSDigitalSignatureService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import ao.allon.kubata.faturacao.util.HashUtils;
import ao.allon.kubata.faturacao.util.AngolaValidationUtils;
import org.springframework.dao.DataIntegrityViolationException;

@Service
public class FaturaService {

    private final FaturaRepository faturaRepository;
    private final ItemFaturaRepository itemFaturaRepository;
    private final ProdutoService produtoService;
    private final SerieService serieService;
    private final AGTService agtService;
    private final AGTElectronicInvoiceService agtElectronicInvoiceService;
    private final JWSDigitalSignatureService signatureService;
    private final SessionManager sessionManager;
    private final CondicaoPagamentoService condicaoPagamentoService;
    private final ApplicationEventPublisher eventPublisher;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private ao.allon.kubata.faturacao.repository.ReciboAlocacaoRepository reciboAlocacaoRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private ReciboRepository reciboRepository;

    /**
     * Guarda de permissões ao nível do serviço: as mesmas chaves dos botões da interface, para
     * que chamar o serviço directamente não contorne o perfil de segurança.
     */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private ao.allon.kubata.core.service.AccessGuard accessGuard;

    private void exigir(String modulo, String opcao) {
        if (accessGuard != null) {
            accessGuard.require(modulo, opcao);
        }
    }

    public FaturaService(FaturaRepository faturaRepository, ItemFaturaRepository itemFaturaRepository, ProdutoService produtoService, SerieService serieService, AGTService agtService, AGTElectronicInvoiceService agtElectronicInvoiceService, JWSDigitalSignatureService signatureService, SessionManager sessionManager, CondicaoPagamentoService condicaoPagamentoService, ApplicationEventPublisher eventPublisher) {
        this.faturaRepository = faturaRepository;
        this.itemFaturaRepository = itemFaturaRepository;
        this.produtoService = produtoService;
        this.serieService = serieService;
        this.agtService = agtService;
        this.agtElectronicInvoiceService = agtElectronicInvoiceService;
        this.signatureService = signatureService;
        this.sessionManager = sessionManager;
        this.condicaoPagamentoService = condicaoPagamentoService;
        this.eventPublisher = eventPublisher;
    }

    /**
     * Resolve a data de vencimento: usa o prazo da condição de pagamento associada
     * à fatura; se não houver condição, mantém o fallback de 30 dias.
     */
    private LocalDate resolverVencimento(LocalDate emissao, ao.allon.kubata.faturacao.domain.CondicaoPagamento condicao) {
        return condicaoPagamentoService.calcularVencimento(emissao, condicao, emissao.plusDays(30));
    }

    public Optional<Fatura> findById(Long id) {
        return faturaRepository.findById(id);
    }

    @Transactional(readOnly = true)
    public List<Fatura> buscarDocumentosImportaveisPDV() {
        // Busca Orçamentos e Encomendas pendentes (RASCUNHO) para importar no PDV
        LocalDate dataInicio = LocalDate.now().minusDays(30); // Últimos 30 dias
        List<Fatura> orcamentos = faturaRepository.searchByTipoAndFilters(
            TipoDocumento.ORCAMENTO, dataInicio, LocalDate.now(), null, StatusFatura.RASCUNHO);
        List<Fatura> encomendas = faturaRepository.searchByTipoAndFilters(
            TipoDocumento.ENCOMENDA, dataInicio, LocalDate.now(), null, StatusFatura.RASCUNHO);
        
        List<Fatura> resultado = new ArrayList<>();
        resultado.addAll(orcamentos);
        resultado.addAll(encomendas);
        
        // Ordenar por data decrescente
        resultado.sort((f1, f2) -> f2.getDataEmissao().compareTo(f1.getDataEmissao()));
        return resultado;
    }
    
    @Transactional(readOnly = true)
    public Optional<Fatura> findByIdWithItens(Long id) {
        return faturaRepository.findByIdWithItens(id);
    }

    @Transactional(readOnly = true)
    public Optional<Fatura> findFaturaParaImpressao(Long id) {
        return faturaRepository.findByIdWithItens(id);
    }

    @Transactional
    public void marcarDocumentoComoProcessado(Long documentoId, String referencia) {
        Fatura documento = faturaRepository.findById(documentoId)
            .orElseThrow(() -> new IllegalArgumentException("Documento não encontrado"));
        
        // Apenas marcar como processado se estiver em RASCUNHO
        if (documento.getStatus() == StatusFatura.RASCUNHO) {
            documento.setStatus(StatusFatura.PROCESSADA);
            documento.setObservacoes((documento.getObservacoes() != null ? documento.getObservacoes() + " | " : "") 
                + "Importado no PDV e convertido em fatura: " + referencia);
            Fatura salvo = faturaRepository.save(documento);
            publicarDocumentoGravado(salvo);
        }
    }

    public BigDecimal findTotalVendasMesAtual() {
        LocalDate inicio = YearMonth.now().atDay(1);
        LocalDate fim = YearMonth.now().atEndOfMonth();
        BigDecimal total = faturaRepository.sumTotalByDataEmissaoBetween(inicio, fim);
        return total != null ? total : BigDecimal.ZERO;
    }

    public long countByStatusPendente() {
        return faturaRepository.countByStatus(StatusFatura.RASCUNHO);
    }

    @Transactional(readOnly = true)
    public List<Fatura> findAll() {
        return faturaRepository.findAll();
    }

    public List<Fatura> findByCliente(Long clienteId) {
        return faturaRepository.findByClienteId(clienteId);
    }
    
    public BigDecimal getVendasMesAtual() {
        LocalDate inicio = YearMonth.now().atDay(1);
        LocalDate fim = YearMonth.now().atEndOfMonth();
        BigDecimal total = faturaRepository.sumTotalByStatusAndDataEmissaoBetween(StatusFatura.EMITIDA, inicio, fim);
        return total != null ? total : BigDecimal.ZERO;
    }
    
    public long countFaturasEmitidas() {
        return faturaRepository.countByStatus(StatusFatura.EMITIDA);
    }
    
    public long countFaturasPendentes() {
        return faturaRepository.countByStatus(StatusFatura.RASCUNHO);
    }
    
    public BigDecimal getVendasDiaAtual() {
        LocalDate inicio = LocalDate.now();
        LocalDate fim = LocalDate.now();
        BigDecimal total = faturaRepository.sumTotalByStatusAndDataEmissaoBetween(StatusFatura.EMITIDA, inicio, fim);
        return total != null ? total : BigDecimal.ZERO;
    }

    public BigDecimal getVendasEmitidasEntre(LocalDate inicio, LocalDate fim) {
        BigDecimal total = faturaRepository.sumTotalByStatusAndDataEmissaoBetween(StatusFatura.EMITIDA, inicio, fim);
        return total != null ? total : BigDecimal.ZERO;
    }

    public List<Fatura> getFaturasDoDia() {
        LocalDate hoje = LocalDate.now();
        return faturaRepository.findByDataEmissaoBetween(hoje, hoje);
    }

    public long countFaturasDoDia() {
        LocalDate hoje = LocalDate.now();
        return faturaRepository.countByDataEmissaoBetween(hoje, hoje);
    }

    public List<Object[]> getVendasPorCategoria(LocalDate inicio, LocalDate fim) {
        return faturaRepository.findVendasPorCategoria(inicio, fim);
    }

    public List<Fatura> findByDataEmissaoBetween(LocalDate start, LocalDate end) {
        return faturaRepository.findByDataEmissaoBetween(start, end);
    }

    public List<Object[]> findTopSellingProducts(LocalDate start, LocalDate end) {
        return faturaRepository.findTopSellingProducts(start, end);
    }

    public List<Object[]> findTaxReportData(LocalDate start, LocalDate end) {
        return faturaRepository.findTaxReportData(start, end);
    }

    public List<Object[]> findPerformanceByCashier(LocalDate start, LocalDate end) {
        return faturaRepository.findPerformanceByCashier(start, end);
    }
    
    @Transactional(readOnly = true)
    public List<Fatura> findByDataEmissaoBetweenWithItens(LocalDate start, LocalDate end) {
        return faturaRepository.findByDataEmissaoBetweenWithItens(start, end);
    }
    
    public BigDecimal getTicketMedioDiaAtual() {
        LocalDate d = LocalDate.now();
        List<Fatura> fs = faturaRepository.findByDataEmissaoBetween(d, d);
        fs = fs.stream().filter(f -> f.getStatus() == StatusFatura.EMITIDA).toList();
        if (fs.isEmpty()) return BigDecimal.ZERO;
        BigDecimal soma = fs.stream().map(Fatura::getTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        return soma.divide(BigDecimal.valueOf(fs.size()), 2, java.math.RoundingMode.HALF_UP);
    }
    
    public Map<LocalDate, BigDecimal> getVendasUltimosDias(int dias) {
        LocalDate inicio = LocalDate.now().minusDays(dias - 1);
        List<Object[]> results = faturaRepository.findDailySales(StatusFatura.EMITIDA, inicio);
        
        Map<LocalDate, BigDecimal> vendas = new LinkedHashMap<>();
        for (int i = 0; i < dias; i++) {
            vendas.put(inicio.plusDays(i), BigDecimal.ZERO);
        }
        for (Object[] row : results) {
            LocalDate date = (LocalDate) row[0];
            BigDecimal total = (BigDecimal) row[1];
            if (vendas.containsKey(date)) {
                vendas.put(date, total);
            }
        }
        return vendas;
    }
    
    @Transactional
    public Fatura salvar(Fatura fatura) {
        if (fatura == null) {
            throw new IllegalArgumentException("O documento a gravar não pode ser nulo.");
        }
        if (fatura.getTipoDocumento() == null) {
            fatura.setTipoDocumento(TipoDocumento.FATURA);
        }
        if (fatura.getCliente() == null) {
            throw new IllegalArgumentException("Seleccione o cliente/destinatário antes de gravar o documento.");
        }
        if (fatura.getDataEmissao() == null) {
            fatura.setDataEmissao(LocalDate.now());
        }
        if (fatura.getDataVencimento() == null) {
            fatura.setDataVencimento(
                    resolverVencimento(fatura.getDataEmissao(), fatura.getCondicaoPagamento())
            );
        }

        if (fatura.getId() != null) {
            Fatura existente = faturaRepository.findById(fatura.getId())
                    .orElseThrow(() -> new IllegalArgumentException("Documento não encontrado: " + fatura.getId()));

            // Regra de Imutabilidade AGT: documentos assinados não podem ser alterados.
            if (existente.getStatus() == StatusFatura.EMITIDA
                    || existente.getStatus() == StatusFatura.PAGA
                    || existente.getStatus() == StatusFatura.CANCELADA) {
                if (existente.getHash() != null && !existente.getHash().isEmpty()) {
                    throw new IllegalStateException(
                            "Regra de Integridade AGT: documentos assinados não podem ser alterados."
                    );
                }
            }
        }

        if (fatura.getNumero() == null || fatura.getNumero().isBlank()) {
            fatura.setNumero("TEMP-" + UUID.randomUUID());
        }

        // Garante a relação bidireccional antes do cascade do JPA. Sem isto,
        // linhas criadas no formulário podem chegar ao repositório sem fatura_id.
        for (ItemFatura item : fatura.getItens()) {
            if (item == null) {
                throw new IllegalArgumentException("O documento contém uma linha vazia.");
            }
            item.setFatura(fatura);
            preencherDadosFiscais(item);
            if (item.getDescricao() == null || item.getDescricao().isBlank()) {
                throw new IllegalArgumentException("A descrição de cada artigo é obrigatória.");
            }
            if (item.getQuantidade() == null || item.getQuantidade() <= 0) {
                throw new IllegalArgumentException("A quantidade de cada artigo deve ser superior a zero.");
            }
            if (item.getPrecoUnitario() == null || item.getPrecoUnitario().compareTo(BigDecimal.ZERO) < 0) {
                throw new IllegalArgumentException("O preço unitário de cada artigo deve ser zero ou superior.");
            }
            if (item.getPercentualIva() == null) {
                throw new IllegalArgumentException(
                        "O artigo '" + item.getDescricao() + "' não tem taxa de IVA configurada."
                );
            }
            item.calculateTotals();
        }

        fatura.recalculateTotals();
        // O método é transaccional: erros SQL/constraints são devolvidos ao
        // formulário antes de este mostrar a confirmação e actualizar a tabela.
        Fatura salva = faturaRepository.save(fatura);
        publicarDocumentoGravado(salva);
        return salva;
    }

    /**
     * Notifica as vistas do ERP depois de a transacção confirmar.
     * Os listeners usam AFTER_COMMIT e não consultam dados ainda não persistidos.
     */
    private void publicarDocumentoGravado(Fatura fatura) {
        if (fatura != null && fatura.getId() != null) {
            eventPublisher.publishEvent(new DocumentoFaturacaoGravadoEvent(fatura.getId()));
        }
    }

    @Transactional
    public Fatura criarRascunho(Cliente cliente) {
        return criarRascunho(cliente, TipoDocumento.FATURA);
    }

    @Transactional
    public Fatura criarRascunho(Cliente cliente, TipoDocumento tipo) {
        exigir("FATURACAO", "Criar");
        Fatura fatura = new Fatura();
        fatura.setCliente(cliente);
        fatura.setTipoDocumento(tipo);
        fatura.setCondicaoPagamento(cliente != null ? cliente.getCondicaoPagamento() : null);
        fatura.setDataEmissao(LocalDate.now());
        fatura.setDataVencimento(resolverVencimento(LocalDate.now(), fatura.getCondicaoPagamento()));
        fatura.setStatus(StatusFatura.RASCUNHO);
        fatura.setNumero("RASC-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        try {
            if (fatura.getUsuario() == null && sessionManager != null) {
                ao.allon.kubata.faturacao.domain.Usuario fu = sessionManager.getUsuario();
                if (fu != null) fatura.setUsuario(fu);
            }
        } catch (Exception ignore) {
            // não bloquear criação
        }
        Fatura salva = faturaRepository.save(fatura);
        publicarDocumentoGravado(salva);
        return salva;
    }

    private void preencherDadosFiscais(ItemFatura item) {
        if (item.getProduto() != null) {
            // Herda a taxa fiscal configurada no produto quando a linha ainda não a definiu.
            if (item.getPercentualIva() == null) {
                item.setPercentualIva(item.getProduto().getPercentualIva());
            }
            // Se o item tem produto, usar dados do produto se não estiverem preenchidos no item
            if (item.getCodigoIsencao() == null && item.getProduto().getImposto() != null) {
                item.setCodigoIsencao(item.getProduto().getImposto().getCodigoIsencao());
                item.setMotivoIsencao(item.getProduto().getImposto().getDescricaoIsencao());
            }
        }
        // Se a taxa for > 0, limpar isenção
        if (item.getTaxaIva() != null && item.getTaxaIva().compareTo(BigDecimal.ZERO) > 0) {
            item.setCodigoIsencao(null);
            item.setMotivoIsencao(null);
        }
    }

    @Transactional
    public Fatura adicionarItem(Long faturaId, ItemFatura item) {
        Fatura fatura = faturaRepository.findById(faturaId)
                .orElseThrow(() -> new IllegalArgumentException("Fatura não encontrada"));
        
        if (fatura.getStatus() != StatusFatura.RASCUNHO) {
            throw new IllegalStateException("Não é possível alterar itens de uma fatura que não está em rascunho");
        }

        preencherDadosFiscais(item);
        fatura.addItem(item);
        Fatura salva = faturaRepository.save(fatura);
        publicarDocumentoGravado(salva);
        return salva;
    }

    @Transactional
    public Fatura emitirFatura(Long faturaId) {
        exigir("FATURACAO", "Emitir");
        Fatura fatura = faturaRepository.findById(faturaId)
                .orElseThrow(() -> new IllegalArgumentException("Fatura não encontrada"));

        processarEmissao(fatura);
        Fatura emitida = faturaRepository.save(fatura);
        publicarDocumentoGravado(emitida);
        return emitida;
    }
    
    @Transactional
    public Fatura salvarEEmitir(Fatura fatura) {
        exigir("FATURACAO", "Emitir");
        fatura = salvar(fatura);
        processarEmissao(fatura);
        return faturaRepository.save(fatura);
    }

    private void processarEmissao(Fatura fatura) {
        if (fatura.getStatus() == StatusFatura.EMITIDA) {
            throw new IllegalStateException("A fatura já foi emitida ou processada");
        }

        validarLimiteCredito(fatura);

        // Operador/Usuário responsável (para impressão/SAF-T/AGT)
        try {
            if (fatura.getUsuario() == null && sessionManager != null) {
                ao.allon.kubata.faturacao.domain.Usuario fu = sessionManager.getUsuario();
                if (fu != null) fatura.setUsuario(fu);
            }
        } catch (Exception ignore) {
            // não interromper emissão
        }

        if (fatura.getTipoDocumento() == TipoDocumento.GUIA_REMESSA || fatura.getTipoDocumento() == TipoDocumento.GUIA_TRANSPORTE) {
            validarGuia(fatura);
        }
        
        // VALIDAÇÃO AGT: Itens isentos devem ter código de isenção
        validarCodigosIsencao(fatura);
        
        // 1. Garantir Série
        if (fatura.getSerie() == null) {
            TipoDocumento tipo = fatura.getTipoDocumento();
            Serie serie = serieService.findPadrao(tipo)
                    .orElseGet(() -> serieService.criarSeriePadrao(tipo));
            fatura.setSerie(serie);
        }
        
        Serie serie = fatura.getSerie();
        TipoDocumento tipo = serie.getTipoDocumento();
        
        // Garantir consistência
        if (fatura.getTipoDocumento() != tipo) {
            fatura.setTipoDocumento(tipo);
        }
        
        // 2. Garantir Número Sequencial se não tiver
        if (fatura.getNumeroSequencial() == null) {
             Long proximo = serieService.getProximoNumero(serie);
             fatura.setNumeroSequencial(proximo);
             String numeroFatura = String.format("%s %s/%d", 
                tipo.getCodigo(), 
                serie.getDesignacao(), 
                proximo);
             fatura.setNumero(numeroFatura);
        }
        
        // 3. Atualizar Data de Emissão e Gerar Hash
        fatura.setDataEmissao(LocalDate.now());
        fatura.setSystemEntryDate(LocalDateTime.now());
        String hashAnterior = serie.getHashAnterior() != null ? serie.getHashAnterior() : "";
        fatura.setHashAnterior(hashAnterior);
        
        try {
            AGTInvoiceData agtData = new AGTInvoiceData(
                fatura.getNumero(),
                fatura.getDataEmissao().atStartOfDay(),
                fatura.getSystemEntryDate(),
                (fatura.getCliente() != null && fatura.getCliente().getNif() != null) ? fatura.getCliente().getNif() : "999999999",
                fatura.getTotal(),
                fatura.getIva(),
                hashAnterior,
                null
            );
            
            String assinatura = agtService.generateDocumentHash(agtData, HashUtils.getPrivateKey());
            fatura.setHash(assinatura);
            
            // Marca de validação: 4 caracteres nas posições 1ª, 11ª, 21ª, 31ª (Anexo I, ponto 6-b)
            if (assinatura != null && assinatura.length() >= 31) {
                String hashControl = "" + 
                    assinatura.charAt(0) +   // 1ª posição
                    assinatura.charAt(10) +  // 11ª posição  
                    assinatura.charAt(20) +  // 21ª posição
                    assinatura.charAt(30);   // 31ª posição
                fatura.setHashControl(hashControl);
            } else if (assinatura != null && assinatura.length() >= 4) {
                // Fallback para documentos com hash menor
                fatura.setHashControl(assinatura.substring(0, 4));
            }
            
            serieService.atualizarHashAnterior(serie, assinatura);
            
            // 3.1 Gerar Assinatura Digital JWS (Decreto 683/25)
            try {
                String jwsSignature = signatureService.signDocument(
                    fatura.getNumero(),
                    fatura.getDataEmissao().toString(),
                    fatura.getTotal(),
                    (fatura.getCliente() != null && fatura.getCliente().getNif() != null) ? fatura.getCliente().getNif() : "999999999",
                    assinatura
                );
                fatura.setJwsDocumentSignature(jwsSignature);
            } catch (Exception e) {
                System.err.println("Aviso: Falha ao gerar assinatura JWS: " + e.getMessage());
                // Não interromper emissão, mas logar o erro
            }
            
        } catch (Exception e) {
            throw new IllegalStateException("Erro ao gerar assinatura: " + e.getMessage(), e);
        }
        
        // 4. Publicar evento de domínio de emissão. Os módulos interessados
        //    (Stock, Tesouraria, Contabilidade, ...) reagem através de listeners
        //    registados no barramento de eventos do Spring, dentro da mesma
        //    transação: qualquer falha reverte a emissão integralmente.
        publicarEventoEmissao(fatura, tipo);
        
        if (tipo == TipoDocumento.FATURA_RECIBO || tipo == TipoDocumento.VENDA_A_DINHEIRO || tipo == TipoDocumento.RECIBO) {
            fatura.setStatus(StatusFatura.PAGA);
        } else {
            fatura.setStatus(StatusFatura.EMITIDA);
        }
        
        // 5. Faturação Eletrónica (Comunicação em Tempo Real AGT)
        fatura.setAgtSubmissionStatus("PENDING");
        agtElectronicInvoiceService.submitInvoiceAsync(fatura)
            .thenAccept(response -> {
                if (response != null && response.getValidationResults() != null && !response.getValidationResults().isEmpty()) {
                    String validationCode = response.getValidationResults().get(0).getValidationCode();
                    fatura.setAgtValidationCode(validationCode);
                    fatura.setAgtSubmissionStatus("SUCCESS");
                    fatura.setAgtSubmissionDate(LocalDateTime.now());
                    faturaRepository.save(fatura);
                    System.out.println("Submissão eletrónica AGT concluída: " + validationCode);
                }
            })
            .exceptionally(ex -> {
                fatura.setAgtSubmissionStatus("FAILED");
                faturaRepository.save(fatura);
                System.err.println("Erro na submissão eletrónica AGT: " + ex.getMessage());
                return null;
            });
        
    }

    /**
     * Constrói e publica o evento de domínio correspondente ao documento emitido.
     *
     * <p>Nenhum módulo é chamado diretamente: este serviço apenas anuncia que um
     * documento foi emitido. Os listeners registados no barramento de eventos do
     * Spring tratam dos efeitos colaterais (stock, contas correntes, contabilidade),
     * dentro da mesma transação de emissão.</p>
     */
    private void publicarEventoEmissao(Fatura fatura, TipoDocumento tipo) {
        List<DocumentoLinha> linhas = new ArrayList<>();
        for (ItemFatura item : fatura.getItens()) {
            if (item.getProduto() == null) {
                continue;
            }
            linhas.add(new DocumentoLinha(
                    item.getProduto().getId(),
                    item.getDescricao(),
                    item.getQuantidade() != null ? item.getQuantidade() : 0,
                    item.getPrecoUnitario(),
                    item.getTaxaIva()
            ));
        }

        Long clienteId = fatura.getCliente() != null ? fatura.getCliente().getId() : null;

        if (tipo == TipoDocumento.NOTA_CREDITO) {
            Long faturaOriginalId = fatura.getFaturaReferencia() != null
                    ? fatura.getFaturaReferencia().getId()
                    : null;
            eventPublisher.publishEvent(new NotaCreditoEmitidaEvent(
                    fatura.getId(),
                    fatura.getNumero(),
                    faturaOriginalId,
                    clienteId,
                    fatura.getTotal(),
                    fatura.getTotalImposto(),
                    fatura.getDataEmissao(),
                    linhas
            ));
            return;
        }

        eventPublisher.publishEvent(new FaturaEmitidaEvent(
                fatura.getId(),
                fatura.getNumero(),
                tipo.name(),
                clienteId,
                fatura.getTotal(),
                fatura.getTotalImposto(),
                fatura.getDataEmissao(),
                linhas
        ));
    }

    private void validarLimiteCredito(Fatura fatura) {
        if (fatura == null || fatura.getCliente() == null) return;
        if (fatura.getTipoDocumento() == TipoDocumento.NOTA_CREDITO
                || fatura.getTipoDocumento() == TipoDocumento.NOTA_DEBITO
                || fatura.getTipoDocumento() == TipoDocumento.GUIA_REMESSA
                || fatura.getTipoDocumento() == TipoDocumento.GUIA_TRANSPORTE
                || fatura.getTipoDocumento() == TipoDocumento.ORCAMENTO
                || fatura.getTipoDocumento() == TipoDocumento.PRO_FORMA
                || fatura.getTipoDocumento() == TipoDocumento.ENCOMENDA) return;
        java.math.BigDecimal limite = fatura.getCliente().getLimiteCredito();
        if (limite == null || limite.compareTo(java.math.BigDecimal.ZERO) <= 0) return;
        java.math.BigDecimal total = fatura.getTotal() != null ? fatura.getTotal() : java.math.BigDecimal.ZERO;
        if (total.compareTo(java.math.BigDecimal.ZERO) <= 0) return;
        java.math.BigDecimal exposto = java.math.BigDecimal.ZERO;
        for (Fatura f : faturaRepository.findByClienteId(fatura.getCliente().getId())) {
            if (f.getId() != null && f.getId().equals(fatura.getId())) continue;
            if (f.getStatus() == StatusFatura.CANCELADA) continue;
            if (f.getTipoDocumento() == TipoDocumento.NOTA_CREDITO) {
                java.math.BigDecimal nc = f.getTotal() != null ? f.getTotal() : java.math.BigDecimal.ZERO;
                exposto = exposto.subtract(nc);
            } else if (f.getTipoDocumento() == TipoDocumento.FATURA
                    || f.getTipoDocumento() == TipoDocumento.FATURA_RECIBO) {
                if (f.getStatus() != StatusFatura.EMITIDA && f.getStatus() != StatusFatura.PROCESSADA) continue;
                java.math.BigDecimal t = f.getTotal() != null ? f.getTotal() : java.math.BigDecimal.ZERO;
                java.math.BigDecimal pago = faturaPagado(f.getId());
                exposto = exposto.add(t.subtract(pago));
            }
        }
        java.math.BigDecimal novo = exposto.add(total);
        if (novo.compareTo(limite) > 0) {
            throw new IllegalStateException("Limite de crédito excedido para o cliente " +
                    (fatura.getCliente().getNome() != null ? fatura.getCliente().getNome() : fatura.getCliente().getId()) +
                    " (exposição " + novo + " > limite " + limite + ").");
        }
    }

    private java.math.BigDecimal faturaPagado(Long faturaId) {
        java.math.BigDecimal alocado = reciboAlocacaoRepository != null
                ? reciboAlocacaoRepository.sumValorByFaturaId(faturaId)
                : java.math.BigDecimal.ZERO;
        java.math.BigDecimal legado = reciboRepository != null
                ? reciboRepository.sumValorSemAlocacaoByFaturaId(faturaId)
                : java.math.BigDecimal.ZERO;

        return (alocado != null ? alocado : java.math.BigDecimal.ZERO)
                .add(legado != null ? legado : java.math.BigDecimal.ZERO);
    }

    /**
     * Validação AGT: Itens com IVA 0% devem ter código de isenção (M00, M02, etc.)
     * @param fatura Fatura a validar
     * @throws IllegalStateException se houver item isento sem código
     */
    private void validarCodigosIsencao(Fatura fatura) {
        for (ItemFatura item : fatura.getItens()) {
            if (item.getTaxaIva() == null) {
                throw new IllegalStateException(
                        "O artigo '" + item.getDescricao() + "' não tem taxa de IVA configurada."
                );
            }
            if (item.getTaxaIva().compareTo(BigDecimal.ZERO) == 0) {
                String codigo = item.getCodigoIsencao();
                if (codigo == null || codigo.trim().isEmpty()) {
                    throw new IllegalStateException(
                        "Conformidade AGT: Item isento sem código de isenção. " +
                        "Item: " + item.getDescricao() + ". " +
                        "Informe o código (M00, M02, etc.) antes de emitir."
                    );
                }
                if (!codigo.matches("M\\d{2}")) {
                    throw new IllegalStateException(
                        "Código de isenção inválido para item: " + item.getDescricao() + 
                        ". Código: " + codigo + ". Use formato Mxx (ex: M00, M02)."
                    );
                }
            }
        }
    }

    /**
     * Corrige itens sem código de isenção atribuindo M00 (Regime Simplificado).
     * Usado para correção em massa de documentos existentes.
     * 
     * @param descricaoProduto Descrição do produto (ex: "Bolacha Lulu") ou null para todos
     * @return Número de itens corrigidos
     */
    @Transactional
    public int corrigirItensSemCodigoIsencao(String descricaoProduto) {
        List<Fatura> faturas = faturaRepository.findAll();
        int corrigidos = 0;
        
        for (Fatura fatura : faturas) {
            boolean alterou = false;
            for (ItemFatura item : fatura.getItens()) {
                // Verifica se é item isento sem código
                if (item.getTaxaIva() != null && item.getTaxaIva().compareTo(BigDecimal.ZERO) == 0) {
                    if (item.getCodigoIsencao() == null || item.getCodigoIsencao().trim().isEmpty()) {
                        // Se filtro por descrição, aplicar
                        if (descricaoProduto == null || item.getDescricao().contains(descricaoProduto)) {
                            item.setCodigoIsencao("M00");
                            item.setMotivoIsencao("Regime Simplificado");
                            alterou = true;
                            corrigidos++;
                        }
                    }
                }
            }
            if (alterou) {
                fatura.recalculateTotals();
                faturaRepository.save(fatura);
            }
        }
        
        return corrigidos;
    }

    /**
     * Sobrecarga: corrige todos os itens sem código de isenção.
     * @return Número de itens corrigidos
     */
    @Transactional
    public int corrigirItensSemCodigoIsencao() {
        return corrigirItensSemCodigoIsencao(null);
    }

    private void validarGuia(Fatura guia) {
        if (guia.getCliente() == null) {
            throw new IllegalArgumentException("Cliente/Destinatário é obrigatório.");
        }
        String nif = guia.getCliente().getNif();
        if (!AngolaValidationUtils.isValidNif(nif)) {
            throw new IllegalArgumentException("NIF do destinatário inválido conforme regras angolanas.");
        }
        if (guia.getLocalCarga() == null || guia.getLocalCarga().isBlank()) {
            throw new IllegalArgumentException("Endereço de origem é obrigatório.");
        }
        if (guia.getLocalDescarga() == null || guia.getLocalDescarga().isBlank()) {
            throw new IllegalArgumentException("Endereço de destino é obrigatório.");
        }
        if (guia.getMatriculaViatura() == null || guia.getMatriculaViatura().isBlank()) {
            throw new IllegalArgumentException("Matrícula do veículo é obrigatória.");
        }
        if (guia.getMotorista() == null || guia.getMotorista().isBlank()) {
            throw new IllegalArgumentException("Nome do motorista é obrigatório.");
        }
        if (guia.getItens() == null || guia.getItens().isEmpty()) {
            throw new IllegalArgumentException("A guia deve conter pelo menos um produto.");
        }
        for (ItemFatura it : guia.getItens()) {
            if (it.getQuantidade() == null || it.getQuantidade() <= 0) {
                throw new IllegalArgumentException("Quantidade do item inválida.");
            }
        }
    }

    @Transactional
    public Fatura emitirGuiaRemessa(Fatura faturaOriginal, String localCarga, String localDescarga, LocalDateTime dataCarga, LocalDateTime dataDescarga, String matricula) {
         exigir("LOGISTICA", "Criar");
         Fatura guia = new Fatura();
         guia.setCliente(faturaOriginal.getCliente());
         guia.setFaturaReferencia(faturaOriginal);
         guia.setLocalCarga(localCarga);
         guia.setLocalDescarga(localDescarga);
         guia.setDataCarga(dataCarga);
         guia.setDataDescarga(dataDescarga);
         guia.setMatriculaViatura(matricula);
         guia.setDataEmissao(LocalDate.now());
         guia.setDataVencimento(LocalDate.now());
         guia.setStatus(StatusFatura.RASCUNHO);
         guia.setObservacoes("Guia referente à fatura " + faturaOriginal.getNumero());

         Serie serieGR = serieService.findPadrao(TipoDocumento.GUIA_REMESSA)
                 .orElseGet(() -> serieService.criarSeriePadrao(TipoDocumento.GUIA_REMESSA));
         guia.setSerie(serieGR);

         for (ItemFatura item : faturaOriginal.getItens()) {
             ItemFatura novoItem = new ItemFatura();
             novoItem.setProduto(item.getProduto());
             novoItem.setDescricao(item.getDescricao());
             novoItem.setQuantidade(item.getQuantidade());
             // Guias normalmente não têm preços visíveis ou totais, mas a estrutura obriga.
             // O valor pode ser zero ou informativo. Para SAF-T, GR tem totais zerados ou informativos?
             // Geralmente GR não movimenta financeiro, mas deve ter valores para seguro/transporte.
             novoItem.setPrecoUnitario(item.getPrecoUnitario()); 
             novoItem.setTaxaIva(BigDecimal.ZERO); // GR não tem IVA
             novoItem.setDesconto(BigDecimal.ZERO);
             guia.addItem(novoItem);
         }
         
         guia.recalculateTotals(); // GR total pode ser relevante para valor da mercadoria transportada

         guia = salvar(guia);
         processarEmissao(guia);
         
         return guia;
    }
    
    @Transactional(readOnly = true)
    public List<Fatura> buscarGuiasRemessa(LocalDate inicio, LocalDate fim, Long clienteId, StatusFatura status) {
        return faturaRepository.searchByTipoAndFilters(TipoDocumento.GUIA_REMESSA, inicio, fim, clienteId, status);
    }
    
    @Transactional(readOnly = true)
    public List<Fatura> buscarGuiasTransporte(LocalDate inicio, LocalDate fim, Long clienteId, StatusFatura status) {
        return faturaRepository.searchByTipoAndFilters(TipoDocumento.GUIA_TRANSPORTE, inicio, fim, clienteId, status);
    }
    
    @Transactional
    public Fatura converterGuiaEmFatura(Long guiaId) {
        Fatura guia = faturaRepository.findById(guiaId)
                .orElseThrow(() -> new IllegalArgumentException("Guia não encontrada"));
        if (guia.getTipoDocumento() != TipoDocumento.GUIA_REMESSA) {
            throw new IllegalArgumentException("Documento selecionado não é uma Guia de Remessa.");
        }
        Fatura f = new Fatura();
        f.setCliente(guia.getCliente());
        f.setCondicaoPagamento(guia.getCliente() != null ? guia.getCliente().getCondicaoPagamento() : null);
        f.setDataEmissao(LocalDate.now());
        f.setDataVencimento(resolverVencimento(LocalDate.now(), f.getCondicaoPagamento()));
        f.setStatus(StatusFatura.RASCUNHO);
        f.setObservacoes("Convertida da guia " + guia.getNumero());
        for (ItemFatura it : guia.getItens()) {
            ItemFatura n = new ItemFatura();
            n.setProduto(it.getProduto());
            n.setDescricao(it.getDescricao());
            n.setQuantidade(it.getQuantidade());
            if (it.getProduto() != null) {
                n.setPrecoUnitario(it.getProduto().getPrecoUnitario());
                n.setTaxaIva(it.getProduto().getPercentualIva());
            } else {
                n.setPrecoUnitario(it.getPrecoUnitario());
                n.setTaxaIva(it.getPercentualIva());
            }
            f.addItem(n);
        }
        return salvar(f);
    }
    
    @Transactional
    public void cancelarFatura(Long id, String motivo, DocumentCancelReason reason) {
        Fatura fatura = faturaRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Fatura não encontrada"));

        if (fatura.getStatus() == StatusFatura.CANCELADA) {
            throw new IllegalStateException("A fatura já está cancelada.");
        }

        // AGT Compliance: Não permitir cancelar faturas rascunho sem assinatura se o objetivo for anulação fiscal
        // Faturas EMITIDAS/PAGAS requerem anulação formal
        fatura.setStatus(StatusFatura.CANCELADA);
        fatura.setDocumentStatus(DocumentStatus.ANULADO);
        fatura.setDocumentCancelReason(reason != null ? reason : DocumentCancelReason.INCORRETA_IDENTIFICACAO);
        fatura.setMotivoCancelamento(motivo);
        fatura.setDataCancelamento(LocalDateTime.now());
        Fatura cancelada = faturaRepository.save(fatura);
        publicarDocumentoGravado(cancelada);
        
        // Estornar estoque se necessário
        for (ItemFatura item : fatura.getItens()) {
            if (item.getProduto() != null) {
                produtoService.registarEntrada(item.getProduto().getId(), item.getQuantidade(), "Cancelamento Fatura " + fatura.getNumero());
            }
        }
        
        // AGT Compliance: Submeter anulação à AGT
        agtElectronicInvoiceService.submitInvoiceAsync(fatura);
    }
    
    @Transactional
    public void cancelarFatura(Long id, String motivo) {
        cancelarFatura(id, motivo, DocumentCancelReason.INCORRETA_IDENTIFICACAO);
    }
    
    @Transactional
    public Fatura registrarRecebimento(Long faturaId, BigDecimal valorRecebido, String referencia) {
        Fatura fatura = faturaRepository.findById(faturaId)
                .orElseThrow(() -> new IllegalArgumentException("Fatura não encontrada"));
        if (fatura.getStatus() == StatusFatura.CANCELADA) {
            throw new IllegalStateException("Não é possível registrar recebimento de fatura cancelada");
        }
        if (valorRecebido == null || valorRecebido.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Valor recebido inválido");
        }
        if (valorRecebido.compareTo(fatura.getTotal()) >= 0) {
            fatura.setStatus(StatusFatura.PAGA);
        }
        String obs = fatura.getObservacoes();
        String extra = "Recebimento: " + valorRecebido + (referencia != null ? " (" + referencia + ")" : "");
        fatura.setObservacoes(obs == null || obs.isEmpty() ? extra : (obs + " | " + extra));
        Fatura atualizada = faturaRepository.save(fatura);
        publicarDocumentoGravado(atualizada);
        return atualizada;
    }
    
    @Transactional
    public Fatura converterProFormaEmFatura(Long proFormaId) {
        Fatura proForma = faturaRepository.findById(proFormaId)
                .orElseThrow(() -> new IllegalArgumentException("Pro-forma não encontrada"));

        if (proForma.getTipoDocumento() != TipoDocumento.PRO_FORMA && proForma.getTipoDocumento() != TipoDocumento.ORCAMENTO) {
             throw new IllegalArgumentException("O documento não é uma Pro-forma ou Orçamento");
        }

        // Criar nova Fatura baseada na Pro-forma
        Fatura novaFatura = new Fatura();
        novaFatura.setCliente(proForma.getCliente());
        novaFatura.setCondicaoPagamento(proForma.getCliente() != null ? proForma.getCliente().getCondicaoPagamento() : null);
        novaFatura.setDataEmissao(LocalDate.now());
        novaFatura.setDataVencimento(resolverVencimento(LocalDate.now(), novaFatura.getCondicaoPagamento()));
        novaFatura.setStatus(StatusFatura.RASCUNHO);
        novaFatura.setMetodoPagamento(proForma.getMetodoPagamento());
        novaFatura.setObservacoes("Convertido de " + proForma.getNumero());
        
        // Copiar itens
        for (ItemFatura item : proForma.getItens()) {
            ItemFatura novoItem = new ItemFatura();
            novoItem.setProduto(item.getProduto());
            novoItem.setDescricao(item.getDescricao());
            novoItem.setQuantidade(item.getQuantidade());
            novoItem.setPrecoUnitario(item.getPrecoUnitario());
            novoItem.setTaxaIva(item.getTaxaIva());
            novoItem.setDesconto(item.getDesconto());
            novoItem.setCodigoIsencao(item.getCodigoIsencao());
            novoItem.setMotivoIsencao(item.getMotivoIsencao());
            novaFatura.addItem(novoItem);
        }

        novaFatura = salvar(novaFatura);
        
        // Opcional: Marcar Pro-forma como processada/fechada se houver status para isso
        // proForma.setStatus(StatusFatura.PROCESSADA); // Se existir
        
        return novaFatura;
    }

    @Transactional
    public Fatura converterEncomendaEmFatura(Long encomendaId) {
        return converterEncomendaEmFatura(encomendaId, TipoDocumento.FATURA);
    }

    @Transactional
    public Fatura converterEncomendaEmFatura(Long encomendaId, TipoDocumento destino) {
        Fatura encomenda = faturaRepository.findById(encomendaId)
                .orElseThrow(() -> new IllegalArgumentException("Encomenda não encontrada"));
        
        if (encomenda.getTipoDocumento() != TipoDocumento.ENCOMENDA) {
            throw new IllegalArgumentException("O documento selecionado não é uma Encomenda");
        }

        if (encomenda.getStatus() == StatusFatura.PROCESSADA) {
             throw new IllegalStateException("Esta encomenda já foi processada/convertida.");
        }

        if (destino != TipoDocumento.FATURA && destino != TipoDocumento.FATURA_RECIBO) {
             throw new IllegalArgumentException("Tipo de destino inválido. Permitido apenas Fatura ou Fatura/Recibo.");
        }

        Fatura novaFatura = new Fatura();
        novaFatura.setTipoDocumento(destino);
        novaFatura.setCliente(encomenda.getCliente());
        novaFatura.setCondicaoPagamento(encomenda.getCliente() != null ? encomenda.getCliente().getCondicaoPagamento() : null);
        novaFatura.setDataEmissao(LocalDate.now());
        novaFatura.setDataVencimento(resolverVencimento(LocalDate.now(), novaFatura.getCondicaoPagamento()));
        novaFatura.setStatus(StatusFatura.RASCUNHO);
        novaFatura.setMetodoPagamento(encomenda.getMetodoPagamento());
        novaFatura.setObservacoes("Convertido da Encomenda " + encomenda.getNumero());
        
        for (ItemFatura item : encomenda.getItens()) {
            ItemFatura novoItem = new ItemFatura();
            novoItem.setProduto(item.getProduto());
            novoItem.setDescricao(item.getDescricao());
            novoItem.setQuantidade(item.getQuantidade());
            novoItem.setPrecoUnitario(item.getPrecoUnitario());
            novoItem.setTaxaIva(item.getTaxaIva());
            novoItem.setDesconto(item.getDesconto());
            novoItem.setCodigoIsencao(item.getCodigoIsencao());
            novoItem.setMotivoIsencao(item.getMotivoIsencao());
            novaFatura.addItem(novoItem);
        }
        
        novaFatura = salvar(novaFatura);

        // Marcar Encomenda como Processada
        encomenda.setStatus(StatusFatura.PROCESSADA);
        faturaRepository.save(encomenda);

        return novaFatura;
    }

    @Transactional
    public Fatura emitirNotaCredito(Long faturaId, String motivo) {
        exigir("FATURACAO", "Anular");
        Fatura faturaOriginal = faturaRepository.findById(faturaId)
                .orElseThrow(() -> new IllegalArgumentException("Fatura original não encontrada"));

        if (faturaOriginal.getStatus() != StatusFatura.EMITIDA && faturaOriginal.getStatus() != StatusFatura.PAGA) {
             throw new IllegalStateException("A fatura original deve estar emitida ou paga");
        }

        // Criar Nota de Crédito
        Fatura notaCredito = new Fatura();
        notaCredito.setCliente(faturaOriginal.getCliente());
        notaCredito.setFaturaReferencia(faturaOriginal);
        notaCredito.setMotivoCancelamento(motivo); // Usando campo motivo para retificação
        notaCredito.setDataEmissao(LocalDate.now());
        notaCredito.setDataVencimento(LocalDate.now());
        notaCredito.setStatus(StatusFatura.RASCUNHO);
        notaCredito.setObservacoes("Referente à fatura " + faturaOriginal.getNumero());

        // Definir Série de Nota de Crédito
        Serie serieNC = serieService.findPadrao(TipoDocumento.NOTA_CREDITO)
                .orElseGet(() -> serieService.criarSeriePadrao(TipoDocumento.NOTA_CREDITO));
        notaCredito.setSerie(serieNC);

        // Copiar itens (com valores negativos ou positivos? 
        // Em NC, normalmente os valores são positivos no documento, mas o efeito contabilístico é inverso.
        // O SAF-T espera valores positivos. O tipo de documento "NC" define a operação.)
        for (ItemFatura item : faturaOriginal.getItens()) {
            ItemFatura novoItem = new ItemFatura();
            novoItem.setProduto(item.getProduto());
            novoItem.setDescricao(item.getDescricao());
            novoItem.setQuantidade(item.getQuantidade());
            novoItem.setPrecoUnitario(item.getPrecoUnitario());
            novoItem.setTaxaIva(item.getTaxaIva());
            novoItem.setDesconto(item.getDesconto());
            novoItem.setCodigoIsencao(item.getCodigoIsencao());
            novoItem.setMotivoIsencao(item.getMotivoIsencao());
            notaCredito.addItem(novoItem);
        }

        notaCredito = salvar(notaCredito);
        processarEmissao(notaCredito);

        // Marcar documento original como retificado (corrigido via NC)
        // Nota: EstadoDocumento do SAF-T-AO não possui RETIFICADO (usa-se indicação visual no relatório).
        // Aqui usamos o campo DocumentStatus/observações para refletir a retificação no sistema.
        faturaOriginal.setObservacoes(
                (faturaOriginal.getObservacoes() != null ? faturaOriginal.getObservacoes() + "\n" : "")
                + "RETIFICADO via Nota de Crédito " + notaCredito.getNumero() + ": " + motivo
        );
        faturaRepository.save(faturaOriginal);
        
        return notaCredito;
    }

    /**
     * Emitir Nota de Crédito parcial — apenas algumas linhas/quantidades da fatura original.
     * @param faturaId id da fatura original
     * @param linhas lista de (itemIdOrigem, quantidade) a anular parcialmente
     * @param motivo descrição
     */
    @Transactional
    public Fatura emitirNotaCreditoParcial(Long faturaId, List<AlocacaoNcLinha> linhas, String motivo) {
        exigir("FATURACAO", "Anular");
        if (linhas == null || linhas.isEmpty()) {
            throw new IllegalArgumentException("Nenhuma linha para anular");
        }
        Fatura original = faturaRepository.findById(faturaId)
                .orElseThrow(() -> new IllegalArgumentException("Fatura original não encontrada"));
        if (original.getStatus() != StatusFatura.EMITIDA && original.getStatus() != StatusFatura.PAGA) {
            throw new IllegalStateException("A fatura original deve estar emitida ou paga");
        }
        java.util.Map<Long, ItemFatura> byId = new java.util.HashMap<>();
        for (ItemFatura it : original.getItens()) if (it.getId() != null) byId.put(it.getId(), it);

        Fatura nc = new Fatura();
        nc.setCliente(original.getCliente());
        nc.setFaturaReferencia(original);
        nc.setMotivoCancelamento(motivo);
        nc.setDataEmissao(LocalDate.now());
        nc.setDataVencimento(LocalDate.now());
        nc.setStatus(StatusFatura.RASCUNHO);
        nc.setObservacoes("NC parcial referente à fatura " + original.getNumero());
        Serie serieNC = serieService.findPadrao(TipoDocumento.NOTA_CREDITO)
                .orElseGet(() -> serieService.criarSeriePadrao(TipoDocumento.NOTA_CREDITO));
        nc.setSerie(serieNC);

        for (AlocacaoNcLinha linha : linhas) {
            ItemFatura src = byId.get(linha.itemIdOrigem);
            if (src == null) throw new IllegalArgumentException("Item origem não pertence à fatura: " + linha.itemIdOrigem);
            java.math.BigDecimal qtdOriginal = ao.allon.kubata.faturacao.util.Qty.qtyOrInt(src.getQuantidadeDecimal(), src.getQuantidade());
            if (linha.quantidade == null || linha.quantidade.compareTo(java.math.BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("Quantidade deve ser > 0");
            }
            if (linha.quantidade.compareTo(qtdOriginal) > 0) {
                throw new IllegalArgumentException("Quantidade acima do original para item " + linha.itemIdOrigem);
            }
            ItemFatura novo = new ItemFatura();
            novo.setProduto(src.getProduto());
            novo.setDescricao(src.getDescricao());
            novo.setQuantidadeDecimal(linha.quantidade);
            novo.setPrecoUnitario(src.getPrecoUnitario());
            novo.setTaxaIva(src.getTaxaIva());
            novo.setDesconto(src.getDesconto());
            novo.setDescontoPercentual(src.getDescontoPercentual());
            novo.setCodigoIsencao(src.getCodigoIsencao());
            novo.setMotivoIsencao(src.getMotivoIsencao());
            novo.setItemOrigemId(src.getId());
            nc.addItem(novo);
        }

        nc = salvar(nc);
        processarEmissao(nc);
        original.setObservacoes(
                (original.getObservacoes() != null ? original.getObservacoes() + "\n" : "")
                + "NC PARCIAL " + nc.getNumero() + " total " + nc.getTotal() + ": " + motivo);
        faturaRepository.save(original);
        return nc;
    }

    public static class AlocacaoNcLinha {
        public final Long itemIdOrigem;
        public final java.math.BigDecimal quantidade;
        public AlocacaoNcLinha(Long itemIdOrigem, java.math.BigDecimal quantidade) {
            this.itemIdOrigem = itemIdOrigem;
            this.quantidade = quantidade;
        }
    }


    @Transactional
    public Fatura emitirNotaDebito(Long faturaId, String motivo, List<ItemFatura> itensAdicionais) {
        exigir("FATURACAO", "Anular");
        Fatura faturaOriginal = faturaRepository.findById(faturaId)
                .orElseThrow(() -> new IllegalArgumentException("Fatura original não encontrada"));

        Fatura notaDebito = new Fatura();
        notaDebito.setCliente(faturaOriginal.getCliente());
        notaDebito.setFaturaReferencia(faturaOriginal);
        notaDebito.setMotivoCancelamento(motivo);
        notaDebito.setDataEmissao(LocalDate.now());
        notaDebito.setDataVencimento(LocalDate.now());
        notaDebito.setStatus(StatusFatura.RASCUNHO);
        notaDebito.setObservacoes("Débito referente à fatura " + faturaOriginal.getNumero());

        Serie serieND = serieService.findPadrao(TipoDocumento.NOTA_DEBITO)
                .orElseGet(() -> serieService.criarSeriePadrao(TipoDocumento.NOTA_DEBITO));
        notaDebito.setSerie(serieND);

        for (ItemFatura item : itensAdicionais) {
            preencherDadosFiscais(item);
            notaDebito.addItem(item);
        }

        notaDebito = salvar(notaDebito);
        processarEmissao(notaDebito);

        // Marcar documento original como retificado (corrigido via ND)
        faturaOriginal.setObservacoes(
                (faturaOriginal.getObservacoes() != null ? faturaOriginal.getObservacoes() + "\n" : "")
                + "RETIFICADO via Nota de Débito " + notaDebito.getNumero() + ": " + motivo
        );
        faturaRepository.save(faturaOriginal);

        return notaDebito;
    }

    /**
     * Atualiza o lote de um item individualmente sem salvar a fatura completa.
     * Usado no PDV para atualizar lotes após emissão sem violar regra AGT.
     * @param itemId ID do item
     * @param lote Número do lote
     */
    @Transactional
    public void atualizarItemLote(Long itemId, String lote) {
        ItemFatura item = itemFaturaRepository.findById(itemId)
                .orElseThrow(() -> new IllegalArgumentException("Item não encontrado"));
        item.setLote(lote);
        itemFaturaRepository.save(item);
    }

    /**
     * Conta itens isentos sem código de isenção (para verificação AGT).
     * Método transacional para evitar LazyInitializationException.
     * @return Número de itens afetados
     */
    @Transactional(readOnly = true)
    public int contarItensSemCodigoIsencao() {
        int count = 0;
        List<Fatura> faturas = faturaRepository.findAll();
        for (Fatura f : faturas) {
            if (f.getStatus() == StatusFatura.EMITIDA || f.getStatus() == StatusFatura.PAGA) {
                for (ItemFatura item : f.getItens()) {
                    if (item.getTaxaIva() != null && 
                        item.getTaxaIva().compareTo(BigDecimal.ZERO) == 0 &&
                        (item.getCodigoIsencao() == null || item.getCodigoIsencao().trim().isEmpty())) {
                        count++;
                    }
                }
            }
        }
        return count;
    }

    /**
     * Conta itens isentos sem código de isenção para um produto específico.
     * @param descricaoProduto Descrição do produto (parcial match)
     * @return Número de itens afetados
     */
    @Transactional(readOnly = true)
    public int contarItensSemCodigoIsencao(String descricaoProduto) {
        int count = 0;
        List<Fatura> faturas = faturaRepository.findAll();
        for (Fatura f : faturas) {
            if (f.getStatus() == StatusFatura.EMITIDA || f.getStatus() == StatusFatura.PAGA) {
                for (ItemFatura item : f.getItens()) {
                    if (item.getTaxaIva() != null && 
                        item.getTaxaIva().compareTo(BigDecimal.ZERO) == 0 &&
                        (item.getCodigoIsencao() == null || item.getCodigoIsencao().trim().isEmpty())) {
                        if (descricaoProduto == null || item.getDescricao().contains(descricaoProduto)) {
                            count++;
                        }
                    }
                }
            }
        }
        return count;
    }
}
