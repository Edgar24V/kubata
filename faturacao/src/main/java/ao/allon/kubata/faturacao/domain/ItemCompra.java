package ao.allon.kubata.faturacao.domain;

import ao.allon.kubata.core.domain.BaseEntity;
import jakarta.persistence.*;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Linha de um documento de compra, com o produto, quantidade e preço de compra.
 *
 * <p>O preço unitário é o valor de aquisição e alimenta o cálculo do custo médio
 * ponderado do produto quando o {@code ComprasListener} reage ao evento.</p>
 */
@Entity
@Table(name = "itens_compra")
@SQLDelete(sql = "UPDATE itens_compra SET active = false WHERE id = ?")
@SQLRestriction("active = true")
public class ItemCompra extends BaseEntity {

    @ManyToOne(optional = false)
    @JoinColumn(name = "compra_id", nullable = false)
    private Compra compra;

    @ManyToOne
    @JoinColumn(name = "produto_id")
    private Produto produto;

    @Column(name = "descricao", nullable = false)
    private String descricao;

    @Column(name = "quantidade", nullable = false)
    private Integer quantidade;

    @Column(name = "preco_unitario", nullable = false, precision = 19, scale = 2)
    private BigDecimal precoUnitario;

    @Column(name = "percentual_iva", nullable = false, precision = 5, scale = 2)
    private BigDecimal percentualIva = BigDecimal.ZERO;

    @Column(name = "subtotal", nullable = false, precision = 19, scale = 2)
    private BigDecimal subtotal = BigDecimal.ZERO;

    @Column(name = "valor_iva", nullable = false, precision = 19, scale = 2)
    private BigDecimal valorIva = BigDecimal.ZERO;

    @Column(name = "total", nullable = false, precision = 19, scale = 2)
    private BigDecimal total = BigDecimal.ZERO;

    public Long getProdutoId() {
        return produto != null ? produto.getId() : null;
    }

    /** Calcula subtotal, IVA e total da linha. */
    public void calculateTotals() {
        if (quantidade != null && precoUnitario != null) {
            BigDecimal q = BigDecimal.valueOf(quantidade);
            BigDecimal perc = percentualIva != null ? percentualIva : BigDecimal.ZERO;
            this.subtotal = precoUnitario.multiply(q).setScale(2, RoundingMode.HALF_UP);
            this.valorIva = this.subtotal.multiply(perc)
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
            this.total = this.subtotal.add(this.valorIva);
        }
    }

    public Compra getCompra() {
        return compra;
    }

    public void setCompra(Compra compra) {
        this.compra = compra;
    }

    public Produto getProduto() {
        return produto;
    }

    public void setProduto(Produto produto) {
        this.produto = produto;
    }

    public String getDescricao() {
        return descricao;
    }

    public void setDescricao(String descricao) {
        this.descricao = descricao;
    }

    public Integer getQuantidade() {
        return quantidade;
    }

    public void setQuantidade(Integer quantidade) {
        this.quantidade = quantidade;
    }

    public BigDecimal getPrecoUnitario() {
        return precoUnitario;
    }

    public void setPrecoUnitario(BigDecimal precoUnitario) {
        this.precoUnitario = precoUnitario;
    }

    public BigDecimal getPercentualIva() {
        return percentualIva;
    }

    public void setPercentualIva(BigDecimal percentualIva) {
        this.percentualIva = percentualIva;
    }

    public BigDecimal getSubtotal() {
        return subtotal;
    }

    public void setSubtotal(BigDecimal subtotal) {
        this.subtotal = subtotal;
    }

    public BigDecimal getValorIva() {
        return valorIva;
    }

    public void setValorIva(BigDecimal valorIva) {
        this.valorIva = valorIva;
    }

    public BigDecimal getTotal() {
        return total;
    }

    public void setTotal(BigDecimal total) {
        this.total = total;
    }
}
