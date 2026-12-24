package ao.allon.kubata.pdvui.controller;

import ao.allon.kubata.faturacao.domain.ItemFatura;
import ao.allon.kubata.faturacao.domain.Produto;
import ao.allon.kubata.faturacao.service.CaixaService;
import ao.allon.kubata.faturacao.service.ProdutoService;
import ao.allon.kubata.faturacao.service.SessionManager;
import ao.allon.kubata.pdvservice.perifericos.PdvBalancaSerialService;
import ao.allon.kubata.pdvservice.service.PdvCheckoutService;
import ao.allon.kubata.pdvservice.service.PdvReadinessService;
import ao.allon.kubata.pdvservice.service.PdvTpaService;
import ao.allon.kubata.pdvservice.service.PostoPdvService;
import ao.allon.kubata.pdvui.service.PdvImpressaoService;
import javafx.concurrent.WorkerStateEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Testes de regressão do carrinho da frente de loja. Cobrem o bug em que o
 * contador de quantidade de um artigo do catálogo não era incrementado quando
 * o utilizador voltava a clicar no mesmo produto.
 */
@ExtendWith(MockitoExtension.class)
class PdvFrenteCaixaControllerTest {

    @Mock private ProdutoService produtoService;
    @Mock private PostoPdvService postoPdvService;
    @Mock private CaixaService caixaService;
    @Mock private PdvCheckoutService pdvCheckoutService;
    @Mock private SessionManager sessionManager;
    @Mock private PdvImpressaoService impressaoService;
    @Mock private PdvReadinessService readinessService;
    @Mock private PdvTpaService tpaService;
    @Mock private PdvBalancaSerialService balancaSerialService;

    private PdvFrenteCaixaController controller;

    @BeforeEach
    void setUp() {
        controller = new PdvFrenteCaixaController(produtoService, postoPdvService, caixaService,
                pdvCheckoutService, sessionManager, impressaoService, readinessService, tpaService,
                balancaSerialService);
    }

    private static Produto produto(Long id, String codigoBarra, BigDecimal preco) {
        Produto p = new Produto();
        p.setId(id);
        p.setNome("Artigo " + codigoBarra);
        p.setCodigoBarra(codigoBarra);
        p.setPrecoUnitario(preco);
        p.setPercentualIva(new BigDecimal("14.00"));
        return p;
    }

    @Test
    @DisplayName("Adicionar um artigo novo cria uma linha no carrinho com quantidade 1")
    void deveCriarItemComQuantidadeUmQuandoProdutoNovo() {
        controller.adicionarProduto(produto(1L, "1000", new BigDecimal("100.00")));

        assertEquals(1, controller.getCarrinho().size());
        ItemFatura item = controller.getCarrinho().get(0);
        assertEquals(1, item.getQuantidade());
        assertNull(item.getQuantidadeDecimal());
    }

    @Test
    @DisplayName("Clicar no mesmo artigo duas vezes incrementa a quantidade (bug do contador)")
    void deveIncrementarQuantidadeQuandoMesmoProdutoAdicionadoNovamente() {
        Produto p = produto(7L, "2222", new BigDecimal("50.00"));

        controller.adicionarProduto(p);
        controller.adicionarProduto(p);
        controller.adicionarProduto(p);

        assertEquals(1, controller.getCarrinho().size(), "não deve criar linhas duplicadas");
        assertEquals(3, controller.getCarrinho().get(0).getQuantidade());
    }

    @Test
    @DisplayName("O incremento reconhece o artigo pelo id mesmo com instâncias diferentes")
    void deveIncrementarQuandoMesmoIdEmInstanciaDiferente() {
        controller.adicionarProduto(produto(42L, "3333", new BigDecimal("10.00")));
        // Nova instância do mesmo artigo persistido (id igual) — como devolvido por nova pesquisa
        controller.adicionarProduto(produto(42L, "3333", new BigDecimal("10.00")));

        assertEquals(1, controller.getCarrinho().size());
        assertEquals(2, controller.getCarrinho().get(0).getQuantidade());
    }

    @Test
    @DisplayName("Sem id persistido, o incremento usa o código de barras")
    void deveIncrementarPorCodigoBarraQuandoIdNulo() {
        controller.adicionarProduto(produto(null, "9999", new BigDecimal("5.00")));
        controller.adicionarProduto(produto(null, "9999", new BigDecimal("5.00")));

        assertEquals(1, controller.getCarrinho().size());
        assertEquals(2, controller.getCarrinho().get(0).getQuantidade());
    }

    @Test
    @DisplayName("Recalcula o total ao incrementar a quantidade")
    void deveRecalcularTotalAoIncrementar() {
        Produto p = produto(3L, "4444", new BigDecimal("100.00"));

        controller.adicionarProduto(p);
        BigDecimal totalUm = controller.getCarrinho().get(0).getTotal();
        controller.adicionarProduto(p);
        BigDecimal totalDois = controller.getCarrinho().get(0).getTotal();

        assertEquals(0, new BigDecimal("114.00").compareTo(totalUm));
        assertEquals(0, new BigDecimal("228.00").compareTo(totalDois));
        assertEquals(0, new BigDecimal("228.00").compareTo(controller.getTotalCarrinho()));
    }

    @Test
    @DisplayName("Artigos diferentes geram linhas distintas e o total soma ambos")
    void deveManterLinhasDistintasParaProdutosDiferentes() {
        controller.adicionarProduto(produto(1L, "1111", new BigDecimal("10.00")));
        controller.adicionarProduto(produto(2L, "2222", new BigDecimal("20.00")));

        assertEquals(2, controller.getCarrinho().size());
        assertEquals(0, new BigDecimal("34.20").compareTo(controller.getTotalCarrinho()));
    }

    @Test
    @DisplayName("Produto nulo é ignorado sem lançar exceção")
    void deveIgnorarProdutoNulo() {
        controller.adicionarProduto(null);
        assertTrue(controller.getCarrinho().isEmpty());
    }

    @Test
    @DisplayName("Adicionar por peso acumula os kg do mesmo artigo")
    void deveAcumularPesoDoMesmoArtigo() {
        Produto p = produto(5L, "5555", new BigDecimal("3.00"));

        controller.adicionarProdutoPorPeso(p, new BigDecimal("1.250"));
        controller.adicionarProdutoPorPeso(p, new BigDecimal("0.750"));

        assertEquals(1, controller.getCarrinho().size());
        ItemFatura item = controller.getCarrinho().get(0);
        assertEquals(0, new BigDecimal("2.000").compareTo(item.getQuantidadeDecimal()));
    }

    @Test
    @DisplayName("Diminuir a quantidade até zero remove o item do carrinho")
    void deveRemoverItemQuandoQuantidadeChegaAZero() {
        Produto p = produto(8L, "8888", new BigDecimal("10.00"));
        controller.adicionarProduto(p);
        ItemFatura item = controller.getCarrinho().get(0);

        controller.alterarQuantidade(item, -1);

        assertTrue(controller.getCarrinho().isEmpty());
    }

    @Test
    @DisplayName("O teclado virtual está activo por defeito (configuração de sistema)")
    void tecladoVirtualActivoPorDefeito() {
        assertTrue(controller.isTecladoVirtualHabilitado());
    }

    @Test
    @DisplayName("O contador do catálogo soma as quantidades do artigo no carrinho")
    void quantidadeNoCarrinhoRefleteCliquesNoCatalogo() {
        Produto p = produto(9L, "9090", new BigDecimal("2.00"));

        assertEquals(0, controller.quantidadeNoCarrinho(p));
        controller.adicionarProduto(p);
        assertEquals(1, controller.quantidadeNoCarrinho(p));
        controller.adicionarProduto(p);
        controller.adicionarProduto(p);

        assertEquals(3, controller.quantidadeNoCarrinho(p));
        // Artigo distinto não interfere no contador
        assertEquals(0, controller.quantidadeNoCarrinho(produto(10L, "1010", new BigDecimal("1.00"))));
    }

    @Test
    @DisplayName("A revisão do carrinho é incrementada em cada mutação (mesmo em linha)")
    void versaoCarrinhoIncrementaEmCadaAlteracao() {
        Produto p = produto(11L, "1111", new BigDecimal("4.00"));
        int v0 = controller.getVersaoCarrinho();

        controller.adicionarProduto(p);
        int v1 = controller.getVersaoCarrinho();
        assertTrue(v1 > v0, "adicionar deve incrementar a revisão");

        // Incremento em linha de um item existente (não altera o tamanho da lista)
        controller.adicionarProduto(p);
        int v2 = controller.getVersaoCarrinho();
        assertTrue(v2 > v1, "incrementar quantidade deve incrementar a revisão");

        controller.alterarQuantidade(controller.getCarrinho().get(0), -1);
        assertTrue(controller.getVersaoCarrinho() > v2, "alterar quantidade deve incrementar a revisão");

        controller.limparCarrinho();
        assertTrue(controller.getVersaoCarrinho() > v2, "limpar o carrinho deve incrementar a revisão");
    }

    @Test
    @DisplayName("A venda concluída esvazia o carrinho mesmo com o handler de conclusão da UI ligado")
    void vendaConcluidaLimpaCarrinhoSemSerSobrescrita() {
        controller.adicionarProduto(produto(1L, "1000", new BigDecimal("10.00")));
        assertFalse(controller.getCarrinho().isEmpty());

        var task = controller.finalizarVenda(List.of());
        // A UI liga-se com setOnSucceeded para apresentar o resultado da venda…
        task.setOnSucceeded(e -> { /* handler da UI */ });
        // …mas a limpeza do carrinho (registada com addEventHandler no controller)
        // tem de continuar a correr e não pode ser substituída.
        task.fireEvent(new WorkerStateEvent(task, WorkerStateEvent.WORKER_STATE_SUCCEEDED));

        assertTrue(controller.getCarrinho().isEmpty(),
                "o carrinho deve ficar vazio após uma venda concluída");
    }

    @Test
    @DisplayName("Definir a quantidade de uma só vez actualiza a linha e os totais do carrinho")
    void definirQuantidadeActualizaLinhaETotais() {
        controller.adicionarProduto(produto(12L, "1212", new BigDecimal("100.00")));
        ItemFatura item = controller.getCarrinho().get(0);

        controller.definirQuantidade(item, 5);

        assertEquals(5, item.getQuantidade());
        // 5 × 100,00 = 500,00 + 14% IVA = 570,00
        assertEquals(0, new BigDecimal("570.00").compareTo(item.getTotal()));
        assertEquals(0, new BigDecimal("570.00").compareTo(controller.getTotalCarrinho()));
    }

    @Test
    @DisplayName("Definir quantidade zero remove o artigo do carrinho")
    void definirQuantidadeZeroRemoveArtigo() {
        controller.adicionarProduto(produto(13L, "1313", new BigDecimal("10.00")));

        controller.definirQuantidade(controller.getCarrinho().get(0), 0);

        assertTrue(controller.getCarrinho().isEmpty());
    }

    @Test
    @DisplayName("Definir quantidade num artigo pesável actualiza os kg e o total")
    void definirQuantidadeEmArtigoPesavelActualizaKg() {
        controller.adicionarProdutoPorPeso(produto(14L, "1414", new BigDecimal("2.00")), new BigDecimal("1.250"));
        ItemFatura item = controller.getCarrinho().get(0);

        controller.definirQuantidade(item, 3);

        assertEquals(0, new BigDecimal("3.000").compareTo(item.getQuantidadeDecimal()));
        // 3 × 2,00 = 6,00 + 14% IVA = 6,84
        assertEquals(0, new BigDecimal("6.84").compareTo(item.getTotal()));
    }

    @Test
    @DisplayName("Item nulo é ignorado ao definir a quantidade")
    void definirQuantidadeNulaIgnorada() {
        controller.definirQuantidade(null, 5);
        assertTrue(controller.getCarrinho().isEmpty());
    }

    @Test
    @DisplayName("Definir o peso substitui os kg da linha pesável e recalcula o total")
    void definirPesoSubstituiQuantidadeDecimal() {
        controller.adicionarProdutoPorPeso(produto(15L, "1515", new BigDecimal("2.00")), new BigDecimal("1.250"));
        ItemFatura item = controller.getCarrinho().get(0);

        controller.definirPeso(item, new BigDecimal("1.500"));
        assertEquals(0, new BigDecimal("1.500").compareTo(item.getQuantidadeDecimal()));
        // 1,5 × 2,00 = 3,00 + 14% IVA = 3,42
        assertEquals(0, new BigDecimal("3.42").compareTo(item.getTotal()));

        controller.definirPeso(item, BigDecimal.ZERO);
        assertTrue(controller.getCarrinho().isEmpty(), "peso zero remove a linha");
    }

    @Test
    @DisplayName("A validação do campo de quantidade aceita apenas inteiros positivos")
    void validacaoDoCampoDeQuantidade() {
        assertEquals(Integer.valueOf(5), PdvFrenteCaixaController.parseQuantidade("5"));
        assertEquals(Integer.valueOf(12), PdvFrenteCaixaController.parseQuantidade("  12 "));
        assertNull(PdvFrenteCaixaController.parseQuantidade("0"));
        assertNull(PdvFrenteCaixaController.parseQuantidade("-3"));
        assertNull(PdvFrenteCaixaController.parseQuantidade("2,5"));
        assertNull(PdvFrenteCaixaController.parseQuantidade("2.5"));
        assertNull(PdvFrenteCaixaController.parseQuantidade("abc"));
        assertNull(PdvFrenteCaixaController.parseQuantidade(""));
        assertNull(PdvFrenteCaixaController.parseQuantidade(null));
    }
}
