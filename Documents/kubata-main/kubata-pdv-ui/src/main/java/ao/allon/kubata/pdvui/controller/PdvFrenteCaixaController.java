package ao.allon.kubata.pdvui.controller;

import ao.allon.kubata.faturacao.domain.Caixa;
import ao.allon.kubata.faturacao.domain.Categoria;
import ao.allon.kubata.faturacao.domain.Fatura;
import ao.allon.kubata.faturacao.domain.ItemFatura;
import ao.allon.kubata.faturacao.domain.Produto;
import ao.allon.kubata.faturacao.domain.enums.MetodoPagamento;
import ao.allon.kubata.faturacao.service.CaixaService;
import ao.allon.kubata.faturacao.service.ProdutoService;
import ao.allon.kubata.faturacao.service.SessionManager;
import ao.allon.kubata.pdvservice.domain.PostoPdv;
import ao.allon.kubata.pdvservice.dto.*;
import ao.allon.kubata.pdvservice.perifericos.PdvBalancaParser;
import ao.allon.kubata.pdvservice.perifericos.PdvBalancaSerialService;
import ao.allon.kubata.pdvservice.perifericos.PdvPerifericosConfig;
import ao.allon.kubata.pdvservice.service.PdvCheckoutService;
import ao.allon.kubata.pdvservice.service.PdvReadinessService;
import ao.allon.kubata.pdvservice.service.PdvTpaService;
import ao.allon.kubata.pdvservice.service.PostoPdvService;
import ao.allon.kubata.pdvui.service.PdvImpressaoService;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.concurrent.Task;
import javafx.concurrent.WorkerStateEvent;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Estado e comandos da frente de loja. A UI nunca chama repositórios de
 * persistência directamente — toda a escrita passa pelo PdvCheckoutService.
 */
@Component
public class PdvFrenteCaixaController {

    private final ProdutoService produtoService;
    private final PostoPdvService postoPdvService;
    private final CaixaService caixaService;
    private final PdvCheckoutService pdvCheckoutService;
    private final SessionManager sessionManager;
    private final PdvImpressaoService impressaoService;
    private final PdvReadinessService readinessService;
    private final PdvTpaService tpaService;
    private final PdvBalancaSerialService balancaSerialService;

    private final ObservableList<Produto> produtos = FXCollections.observableArrayList();
    private final FilteredList<Produto> produtosFiltrados;
    private final SortedList<Produto> produtosOrdenados;
    private final ObservableList<ItemFatura> carrinho = FXCollections.observableArrayList();
    private final ObservableList<PostoPdv> postos = FXCollections.observableArrayList();
    private final java.util.prefs.Preferences preferenciasPdv =
            java.util.prefs.Preferences.userRoot().node("ao/allon/kubata/pdv");

    /**
     * Revisão do carrinho: incrementa a cada alteração (incluindo a mutação em
     * linha da quantidade de um item já existente, que não dispara eventos na
     * ObservableList). Permite que a lista de artigos, a tabela do carrinho e o
     * ecrã do cliente se actualizem em conjunto.
     */
    private final IntegerProperty versaoCarrinho = new SimpleIntegerProperty(0);

    private PostoPdv postoSelecionado;
    private String textoFiltro = "";
    private Categoria categoriaFiltro;
    private String idempotencyKey = UUID.randomUUID().toString();
    private BigDecimal descontoPercentual = BigDecimal.ZERO;
    private String ultimoNumeroEmitido;

    /** Configuração de sistema: teclado virtual ligado por defeito nos terminais POS. */
    @Value("${kubata.pdv.teclado-virtual:true}")
    private boolean tecladoVirtualHabilitado = true;

    public PdvFrenteCaixaController(ProdutoService produtoService,
                                    PostoPdvService postoPdvService,
                                    CaixaService caixaService,
                                    PdvCheckoutService pdvCheckoutService,
                                    SessionManager sessionManager,
                                    PdvImpressaoService impressaoService,
                                    PdvReadinessService readinessService,
                                    PdvTpaService tpaService,
                                    PdvBalancaSerialService balancaSerialService) {
        this.produtoService = produtoService;
        this.postoPdvService = postoPdvService;
        this.caixaService = caixaService;
        this.pdvCheckoutService = pdvCheckoutService;
        this.sessionManager = sessionManager;
        this.impressaoService = impressaoService;
        this.readinessService = readinessService;
        this.tpaService = tpaService;
        this.balancaSerialService = balancaSerialService;
        this.produtosFiltrados = new FilteredList<>(produtos, p -> true);
        this.produtosOrdenados = new SortedList<>(produtosFiltrados);
        this.produtosOrdenados.setComparator(Comparator.comparing(Produto::getNome, String.CASE_INSENSITIVE_ORDER));
    }

    // ---------- catálogo ----------

    public void carregarCatalogo() {
        produtos.setAll(produtoService.findAll().stream()
                .filter(p -> Boolean.TRUE.equals(p.getActive()))
                .collect(Collectors.toList()));
    }

    public void filtrarProdutos(String texto) {
        this.textoFiltro = texto == null ? "" : texto;
        aplicarFiltro();
    }

    /** Aplica (ou limpa, com {@code null}) o filtro por categoria ao catálogo. */
    public void setCategoriaFiltro(Categoria categoria) {
        this.categoriaFiltro = categoria;
        aplicarFiltro();
    }

    private void aplicarFiltro() {
        String q = normalizeSearch(textoFiltro);
        produtosFiltrados.setPredicate(p -> {
            if (categoriaFiltro != null) {
                boolean mesmaCategoria = p.getCategoria() != null
                        && Objects.equals(p.getCategoria().getId(), categoriaFiltro.getId());
                if (!mesmaCategoria) {
                    return false;
                }
            }
            if (q.isEmpty()) {
                return true;
            }
            return scoreProduto(p, q) > 0;
        });
    }

    /** Categorias distintas presentes no catálogo carregado, por ordem alfabética. */
    public List<Categoria> getCategorias() {
        Map<Long, Categoria> porId = new LinkedHashMap<>();
        for (Produto p : produtos) {
            Categoria c = p.getCategoria();
            if (c == null) continue;
            Long key = c.getId() != null ? c.getId() : (long) -(porId.size() + 1);
            porId.putIfAbsent(key, c);
        }
        return porId.values().stream()
                .sorted(Comparator.comparing(c -> c.getNome() == null ? "" : c.getNome(), String.CASE_INSENSITIVE_ORDER))
                .collect(Collectors.toList());
    }

    /**
     * Pesquisa rápida e ordenada por relevância (código de barras exacto, código interno,
     * prefixo do nome, nome contém, descrição e categoria). Insensível a acentos.
     */
    public List<Produto> pesquisarProdutos(String texto, int limite) {
        String q = normalizeSearch(texto);
        if (q.isEmpty()) {
            return List.of();
        }
        record Scored(Produto produto, int score) {}
        return produtos.stream()
                .map(p -> new Scored(p, scoreProduto(p, q)))
                .filter(s -> s.score() > 0)
                .sorted(Comparator.comparingInt(Scored::score).reversed()
                        .thenComparing(s -> s.produto().getNome() == null ? "" : s.produto().getNome(),
                                String.CASE_INSENSITIVE_ORDER))
                .limit(Math.max(1, limite))
                .map(Scored::produto)
                .collect(Collectors.toList());
    }

    /** Resolve código de barras exacto; devolve o produto ou null. */
    public Produto procurarPorCodigoBarra(String codigo) {
        if (codigo == null || codigo.isBlank()) return null;
        return produtoService.findByCodigoBarra(codigo.trim()).orElse(null);
    }

    /** Resolve código de barras exacto ou código interno do artigo. */
    public Produto procurarPorCodigoOuBarra(String texto) {
        if (texto == null || texto.isBlank()) return null;
        String trimmed = texto.trim();
        Produto byBarcode = procurarPorCodigoBarra(trimmed);
        if (byBarcode != null) {
            return byBarcode;
        }
        return produtos.stream()
                .filter(p -> (p.getCodigoBarra() != null && p.getCodigoBarra().equalsIgnoreCase(trimmed))
                        || (p.getCodigo() != null && p.getCodigo().equalsIgnoreCase(trimmed)))
                .findFirst()
                .orElse(null);
    }

    private int scoreProduto(Produto p, String q) {
        if (p == null) return 0;
        String barcode = normalizeSearch(p.getCodigoBarra());
        String codigo = normalizeSearch(p.getCodigo());
        String nome = normalizeSearch(p.getNome());
        String desc = normalizeSearch(p.getDescricao());
        String cat = (p.getCategoria() != null) ? normalizeSearch(p.getCategoria().getNome()) : "";

        if (!barcode.isEmpty() && barcode.equals(q)) return 100;
        if (!codigo.isEmpty() && codigo.equals(q)) return 95;
        if (!barcode.isEmpty() && barcode.startsWith(q)) return 85;
        if (!codigo.isEmpty() && codigo.startsWith(q)) return 80;
        if (!nome.isEmpty() && nome.startsWith(q)) return 75;
        if (!nome.isEmpty() && nome.contains(q)) return 60;
        if (!barcode.isEmpty() && barcode.contains(q)) return 50;
        if (!codigo.isEmpty() && codigo.contains(q)) return 45;
        if (!cat.isEmpty() && cat.contains(q)) return 35;
        if (!desc.isEmpty() && desc.contains(q)) return 25;
        return 0;
    }

    public static String normalizeSearch(String text) {
        if (text == null || text.isBlank()) return "";
        return Normalizer.normalize(text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .trim();
    }

    // ---------- carrinho ----------

    public ObservableList<ItemFatura> getCarrinho() { return carrinho; }
    public SortedList<Produto> getProdutosOrdenados() { return produtosOrdenados; }
    public ObservableList<PostoPdv> getPostos() { return postos; }

    /** Indica se o teclado virtual deve estar activo (configuração de sistema). */
    public boolean isTecladoVirtualHabilitado() {
        return preferenciasPdv.getBoolean("virtualKeyboardEnabled", tecladoVirtualHabilitado);
    }

    public boolean isNumpadShowOnFocus() {
        return preferenciasPdv.getBoolean("numpad.showOnFocus", true);
    }

    public boolean isAutoPrintEnabled() {
        return preferenciasPdv.getBoolean("autoPrint", true);
    }

    public boolean isOfflineModeEnabled() {
        return preferenciasPdv.getBoolean("offlineMode", false);
    }

    public boolean isAskPrintAfterSaleEnabled() {
        return preferenciasPdv.getBoolean("askPrintAfterSale", true);
    }

    public boolean isPrintCustomerCopyEnabled() {
        return preferenciasPdv.getBoolean("printCustomerCopy", true);
    }

    public boolean isUseReportViewerEnabled() {
        return preferenciasPdv.getBoolean("useReportViewer", false);
    }

    public boolean isReprintConfirmEnabled() {
        return preferenciasPdv.getBoolean("reprintConfirmEnabled", true);
    }

    public boolean isCustomerDisplayEnabled() {
        return preferenciasPdv.getBoolean("customerDisplay.enabled", true);
    }

    public int getCustomerDisplayMonitorIndex() {
        return preferenciasPdv.getInt("customerDisplay.monitorIndex", 1);
    }

    public String getShortcutRemove() {
        return preferenciasPdv.get("shortcutRemove", "DELETE");
    }

    public String getShortcutQuantity() {
        return preferenciasPdv.get("shortcutQty", "Q");
    }

    public String getShortcutDiscount() {
        return preferenciasPdv.get("shortcutDiscount", "D");
    }

    private String getPrinterName() {
        String configuredPrinter = preferenciasPdv.get("printerName", null);
        if (configuredPrinter != null && !configuredPrinter.isBlank()) {
            return configuredPrinter;
        }
        return postoSelecionado != null ? postoSelecionado.getImpressora() : null;
    }

    /** Revisão do carrinho (ver {@link #versaoCarrinho}); observar para refrescar a UI. */
    public ReadOnlyIntegerProperty versaoCarrinhoProperty() { return versaoCarrinho; }
    public int getVersaoCarrinho() { return versaoCarrinho.get(); }

    private void marcarCarrinho() { versaoCarrinho.set(versaoCarrinho.get() + 1); }

    /**
     * Quantidade total do artigo actualmente no carrinho (soma das linhas,
     * incluindo artigos pesáveis arredondados à unidade). Serve para o contador
     * apresentado no cartão do catálogo.
     */
    public int quantidadeNoCarrinho(Produto produto) {
        if (produto == null) return 0;
        return carrinho.stream()
                .filter(i -> i.getProduto() != null && mesmoProduto(produto, i.getProduto()))
                .mapToInt(i -> {
                    if (i.getQuantidadeDecimal() != null) {
                        return i.getQuantidadeDecimal().setScale(0, RoundingMode.HALF_UP).intValue();
                    }
                    return i.getQuantidade() != null ? i.getQuantidade() : 0;
                })
                .sum();
    }

    public void adicionarProduto(Produto produto) {
        if (produto == null) return;
        Optional<ItemFatura> existente = carrinho.stream()
                .filter(i -> i.getProduto() != null && mesmoProduto(produto, i.getProduto()))
                .findFirst();
        if (existente.isPresent()) {
            ItemFatura item = existente.get();
            if (item.getQuantidadeDecimal() != null) {
                // Artigo pesável: incrementa 1 kg (mantém a quantidade decimal coerente)
                item.setQuantidadeDecimal(item.getQuantidadeDecimal()
                        .add(BigDecimal.ONE).setScale(3, RoundingMode.HALF_UP));
            } else {
                int atual = item.getQuantidade() != null ? item.getQuantidade() : 0;
                item.setQuantidade(atual + 1);
            }
            item.calculateTotals();
        } else {
            ItemFatura item = new ItemFatura();
            item.setProduto(produto);
            item.setDescricao(produto.getNome());
            item.setQuantidade(1);
            item.setPrecoUnitario(produto.getPrecoUnitario());
            item.setPercentualIva(produto.getPercentualIva() != null
                    ? produto.getPercentualIva() : new BigDecimal("14.00"));
            item.calculateTotals();
            carrinho.add(item);
        }
        marcarCarrinho();
    }

    /**
     * Dois produtos são o mesmo artigo se partilharem o id persistido; quando o id
     * ainda não existe (artigos não guardados) recorre-se ao código de barras/código.
     */
    private static boolean mesmoProduto(Produto a, Produto b) {
        if (a == b) return true;
        if (a == null || b == null) return false;
        if (a.getId() != null && b.getId() != null) {
            return a.getId().equals(b.getId());
        }
        if (a.getCodigoBarra() != null && !a.getCodigoBarra().isBlank()) {
            return a.getCodigoBarra().equals(b.getCodigoBarra());
        }
        return a.getCodigo() != null && a.getCodigo().equals(b.getCodigo());
    }

    /** Resultado da leitura de uma etiqueta de balança: artigo + quantidade (kg). */
    public record ItemPesado(Produto produto, BigDecimal quantidade) {}

    /**
     * Adiciona um artigo pesável (balança) com a quantidade em kg indicada.
     * Se o artigo já existir no carrinho, o peso é acumulado.
     */
    public void adicionarProdutoPorPeso(Produto produto, BigDecimal quantidadeKg) {
        if (produto == null || quantidadeKg == null || quantidadeKg.signum() <= 0) return;
        BigDecimal qtd = quantidadeKg.setScale(3, RoundingMode.HALF_UP);
        Optional<ItemFatura> existente = carrinho.stream()
                .filter(i -> i.getProduto() != null && mesmoProduto(produto, i.getProduto()))
                .findFirst();
        if (existente.isPresent()) {
            ItemFatura item = existente.get();
            BigDecimal atual = item.getQuantidadeDecimal() != null
                    ? item.getQuantidadeDecimal()
                    : BigDecimal.valueOf(item.getQuantidade() != null ? item.getQuantidade() : 1);
            item.setQuantidadeDecimal(atual.add(qtd).setScale(3, RoundingMode.HALF_UP));
            item.calculateTotals();
        } else {
            ItemFatura item = new ItemFatura();
            item.setProduto(produto);
            item.setDescricao(produto.getNome());
            item.setQuantidadeDecimal(qtd);
            item.setPrecoUnitario(produto.getPrecoUnitario());
            item.setPercentualIva(produto.getPercentualIva() != null
                    ? produto.getPercentualIva() : new BigDecimal("14.00"));
            item.calculateTotals();
            carrinho.add(item);
        }
        marcarCarrinho();
    }

    /**
     * Interpreta uma etiqueta de balança (EAN-13 de medida variável) e resolve o
     * artigo pelo PLU. Devolve {@code null} se o código não for uma etiqueta válida
     * ou o artigo não existir no catálogo.
     */
    public ItemPesado resolverEtiquetaBalanca(String codigo) {
        PdvBalancaParser.Etiqueta et = PdvBalancaParser.analisar(codigo);
        if (et == null) return null;
        Produto produto = produtos.stream()
                .filter(x -> et.plu().equals(x.getCodigo()) || et.plu().equals(x.getCodigoBarra()))
                .findFirst()
                .orElse(null);
        if (produto == null) return null;
        return new ItemPesado(produto, et.quantidade());
    }

    public void alterarQuantidade(ItemFatura item, int delta) {
        if (item == null) return;
        if (item.getQuantidadeDecimal() != null) {
            BigDecimal novo = item.getQuantidadeDecimal()
                    .add(BigDecimal.valueOf(delta)).setScale(3, RoundingMode.HALF_UP);
            if (novo.signum() <= 0) {
                carrinho.remove(item);
            } else {
                item.setQuantidadeDecimal(novo);
                item.calculateTotals();
            }
            marcarCarrinho();
            return;
        }
        int nova = (item.getQuantidade() != null ? item.getQuantidade() : 0) + delta;
        if (nova <= 0) {
            carrinho.remove(item);
        } else {
            item.setQuantidade(nova);
            item.calculateTotals();
        }
        marcarCarrinho();
    }

    /**
     * Define directamente a quantidade de uma linha do carrinho (introduzida pelo
     * operador num único passo), em vez de somar/subtrair unidades. Quantidades não
     * positivas removem a linha. Em artigos pesáveis a quantidade é interpretada em
     * kg, mantendo a coerência com a quantidade decimal.
     */
    public void definirQuantidade(ItemFatura item, int quantidade) {
        if (item == null) return;
        if (quantidade <= 0) {
            carrinho.remove(item);
        } else if (item.getQuantidadeDecimal() != null) {
            item.setQuantidadeDecimal(BigDecimal.valueOf(quantidade).setScale(3, RoundingMode.HALF_UP));
            item.calculateTotals();
        } else {
            item.setQuantidade(quantidade);
            item.calculateTotals();
        }
        marcarCarrinho();
    }

    /**
     * Lê uma quantidade inteira positiva a partir do texto introduzido pelo operador
     * no campo «Definir quantidade». Devolve {@code null} quando o texto é nulo, vazio,
     * não numérico, decimal, negativo ou zero — permitindo validar a entrada do POS.
     */
    public static Integer parseQuantidade(String texto) {
        if (texto == null) return null;
        String t = texto.trim();
        if (t.isEmpty() || !t.matches("\\d+")) return null;
        try {
            int valor = Integer.parseInt(t);
            return valor > 0 ? valor : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Define directamente o peso (kg) de uma linha pesável do carrinho, substituindo
     * a quantidade decimal. Pesos nulos ou não positivos removem a linha.
     */
    public void definirPeso(ItemFatura item, BigDecimal kg) {
        if (item == null) return;
        if (kg == null || kg.signum() <= 0) {
            carrinho.remove(item);
            marcarCarrinho();
            return;
        }
        item.setQuantidadeDecimal(kg.setScale(3, RoundingMode.HALF_UP));
        item.calculateTotals();
        marcarCarrinho();
    }

    public void removerItem(ItemFatura item) {
        if (item == null) return;
        carrinho.remove(item);
        marcarCarrinho();
    }

    public void limparCarrinho() {
        carrinho.clear();
        descontoPercentual = BigDecimal.ZERO;
        idempotencyKey = UUID.randomUUID().toString();
        marcarCarrinho();
    }

    public BigDecimal getTotalCarrinho() {
        return carrinho.stream()
                .map(ItemFatura::getTotal)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Total do carrinho já com o desconto percentual global aplicado. */
    public BigDecimal getTotalLiquido() {
        BigDecimal bruto = getTotalCarrinho();
        BigDecimal desc = descontoPercentual;
        if (desc != null && desc.signum() > 0) {
            return bruto.subtract(bruto.multiply(desc)
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP));
        }
        return bruto;
    }

    public BigDecimal getDescontoPercentual() { return descontoPercentual; }
    public void setDescontoPercentual(BigDecimal v) {
        this.descontoPercentual = v != null ? v : BigDecimal.ZERO;
    }

    // ---------- posto / operador / caixa ----------

    public void carregarPostos() {
        List<PostoPdv> ativos = postoPdvService.findAtivos();
        if (ativos.isEmpty()) {
            postoPdvService.garantirPostoPadrao();
            ativos = postoPdvService.findAtivos();
        }
        postos.setAll(ativos);
        if (!postos.isEmpty() && postoSelecionado == null) {
            postoSelecionado = postos.get(0);
        }
    }

    public PostoPdv getPostoSelecionado() { return postoSelecionado; }

    public void setPostoSelecionado(PostoPdv posto) {
        this.postoSelecionado = posto;
        // Balança série: abre/fecha conforme o modo configurado no posto.
        PdvPerifericosConfig cfg = PdvPerifericosConfig.from(posto);
        if (cfg.balancaSerial()) {
            balancaSerialService.abrir(cfg);
        } else {
            balancaSerialService.fechar();
        }
    }

    /** Indica se a balança série está ligada e a ler neste posto. */
    public boolean balancaSerialLigada() {
        return balancaSerialService.isLigada();
    }

    /** Leitura de peso actual da balança série (se disponível). */
    public Optional<BigDecimal> lerPesoBalanca() {
        return balancaSerialService.lerPesoAtual();
    }

    /** Regista um ouvinte para cada leitura de peso da balança série. */
    public void onPesoBalanca(java.util.function.Consumer<BigDecimal> ouvinte) {
        balancaSerialService.onPeso(ouvinte);
    }

    /** Configuração de periféricos do posto seleccionado. */
    public PdvPerifericosConfig getPerifericosConfig() {
        return PdvPerifericosConfig.from(postoSelecionado);
    }

    public String getOperador() {
        try {
            String u = sessionManager.getCurrentUser();
            return u != null ? u : "—";
        } catch (Exception e) {
            return "—";
        }
    }

    public Optional<Caixa> getCaixaAberto() {
        try {
            return caixaService.findCaixaAberto();
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    // ---------- venda ----------

    public Task<PdvVendaResultado> finalizarVenda(List<ParcelaPagamento> pagamentos) {
        PdvVendaCommand cmd = new PdvVendaCommand();
        cmd.setPostoId(postoSelecionado != null ? postoSelecionado.getId() : null);
        cmd.setDescontoPercentual(descontoPercentual);
        cmd.setIdempotencyKey(idempotencyKey);
        cmd.setPagamentos(pagamentos);

        List<PdvItemCommand> itens = new ArrayList<>();
        for (ItemFatura item : carrinho) {
            PdvItemCommand ic = new PdvItemCommand();
            ic.setProdutoId(item.getProduto().getId());
            if (item.getQuantidadeDecimal() != null) {
                ic.setQuantidadeDecimal(item.getQuantidadeDecimal());
            } else {
                ic.setQuantidade(item.getQuantidade());
            }
            ic.setPrecoUnitario(item.getPrecoUnitario());
            ic.setLote(item.getLote());
            itens.add(ic);
        }
        cmd.setItens(itens);

        Task<PdvVendaResultado> task = new Task<>() {
            @Override
            protected PdvVendaResultado call() {
                return pdvCheckoutService.finalizarVenda(cmd);
            }
        };
        // addEventHandler (e não setOnSucceeded): a UI também observa a conclusão
        // da venda e setOnSucceeded substituiria este handler, deixando o carrinho
        // por limpar depois de uma venda concluída.
        task.addEventHandler(WorkerStateEvent.WORKER_STATE_SUCCEEDED, e -> limparCarrinho());
        return task;
    }

    // ---------- turno de caixa ----------

    public Task<Caixa> abrirCaixa(BigDecimal saldoInicial) {
        Task<Caixa> task = new Task<>() {
            @Override
            protected Caixa call() {
                return caixaService.abrirCaixa(saldoInicial);
            }
        };
        return task;
    }

    public Task<Void> registrarMovimentoCaixa(MetodoPagamento metodo, BigDecimal valor, String motivo, boolean sangria) {
        Task<Void> task = new Task<>() {
            @Override
            protected Void call() {
                if (sangria) caixaService.registrarSangria(valor, motivo);
                else caixaService.registrarSuprimento(valor, motivo);
                return null;
            }
        };
        return task;
    }

    public Task<FechoResultado> fecharTurnoCego(FecharTurnoCommand cmd) {
        Task<FechoResultado> task = new Task<>() {
            @Override
            protected FechoResultado call() {
                return pdvCheckoutService.fecharTurnoCego(cmd);
            }
        };
        return task;
    }

    // ---------- estorno, 2ª via, gaveta, mapa Z ----------

    public boolean temPermissao(String modulo, String opcao) {
        return sessionManager.hasAccess(modulo, opcao);
    }

    public PdvReadinessService.ReadinessReport verificarProntidao() {
        return readinessService.verificar();
    }

    public String getUltimoNumeroEmitido() {
        return ultimoNumeroEmitido;
    }

    public String imprimirPosCommit(PdvVendaResultado resultado) {
        if (resultado == null || resultado.getFatura() == null) {
            return null;
        }
        Fatura fatura = resultado.getFatura();
        this.ultimoNumeroEmitido = fatura.getNumero();
        boolean temDinheiro = resultado.getPagamentos() != null
                && resultado.getPagamentos().stream()
                        .anyMatch(p -> p.getMetodo() == MetodoPagamento.DINHEIRO);
        return impressaoService.imprimirTalaoPosCommit(fatura, getPrinterName(), temDinheiro,
                isPrintCustomerCopyEnabled(), isUseReportViewerEnabled());
    }

    public Task<String> reimprimir2aVia(String numero, boolean formatoA4) {
        return new Task<>() {
            @Override
            protected String call() throws Exception {
                Fatura fatura = pdvCheckoutService.findFaturaParaReimpressao(numero);
                if (formatoA4) {
                    var pdf = impressaoService.gerarEAbrirPdfA4(fatura);
                    return "2ª Via (A4) gerada: " + pdf.getFileName();
                }
                String aviso = impressaoService.imprimirTalaoPosCommit(fatura, getPrinterName(),
                        false, false, isUseReportViewerEnabled());
                if (aviso != null) return aviso;
                return isUseReportViewerEnabled()
                        ? "2ª Via térmica aberta no visualizador (" + fatura.getNumero() + ")."
                        : "2ª Via térmica enviada para impressão (" + fatura.getNumero() + ").";
            }
        };
    }

    public Task<Boolean> abrirGavetaManual(String motivo) {
        return new Task<>() {
            @Override
            protected Boolean call() {
                Long postoId = postoSelecionado != null ? postoSelecionado.getId() : null;
                String impressora = postoSelecionado != null ? postoSelecionado.getImpressora() : null;
                pdvCheckoutService.registrarAberturaGaveta(postoId, motivo);
                return impressaoService.abrirGaveta(impressora);
            }
        };
    }

    public Task<Map<String, Object>> obterMapaZ(Long caixaId) {
        return new Task<>() {
            @Override
            protected Map<String, Object> call() {
                return pdvCheckoutService.obterMapaZ(caixaId);
            }
        };
    }

    public Task<Fatura> estornarPorNumero(String numero, String motivo) {
        Task<Fatura> task = new Task<>() {
            @Override
            protected Fatura call() {
                return pdvCheckoutService.estornarPorNumero(numero, motivo);
            }
        };
        return task;
    }

    // ---------- periféricos: TPA ----------

    public boolean tpaModoSimulado() {
        return tpaService.modoSimulado(PdvPerifericosConfig.from(postoSelecionado));
    }

    /** Solicita o pagamento no terminal de cartão (TPA / PIN pad). */
    public Task<PdvTpaService.Transacao> solicitarPagamentoTpa(BigDecimal valor, String bandeira) {
        PdvPerifericosConfig cfg = PdvPerifericosConfig.from(postoSelecionado);
        return new Task<>() {
            @Override
            protected PdvTpaService.Transacao call() {
                return tpaService.solicitarPagamento(valor, bandeira, cfg);
            }
        };
    }
}
