package ao.allon.kubata.faturacao.domain;

import ao.allon.kubata.core.domain.BaseEntity;
import ao.allon.kubata.core.domain.Fornecedor;
import jakarta.persistence.*;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Documento de compra (fatura de fornecedor) com as respetivas linhas de produto.
 *
 * <p>Segue o padrão da {@link Fatura}: é persistido pelo {@code CompraService},
 * que no final da transação publica um {@code CompraRegistadaEvent}. Os módulos
 * interessados (Stock, Financeiro/Tesouraria, Contabilidade) reagem através dos
 * respetivos listeners, sem que este documento conheça esses módulos.</p>
 */
@Entity
@Table(name = "compras")
@SQLDelete(sql = "UPDATE compras SET active = false WHERE id = ?")
@SQLRestriction("active = true")
public class Compra extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fornecedor_id")
    private Fornecedor fornecedor;

    /** Número do documento do fornecedor (referência externa). */
    @Column(name = "numero", length = 60)
    private String numero;

    @Column(name = "data_emissao", nullable = false)
    private LocalDate dataEmissao;

    @Column(name = "data_vencimento")
    private LocalDate dataVencimento;

    @Column(name = "observacoes", length = 500)
    private String observacoes;

    @Column(name = "total", nullable = false, precision = 19, scale = 2)
    private BigDecimal total = BigDecimal.ZERO;

    @Column(name = "total_imposto", nullable = false, precision = 19, scale = 2)
    private BigDecimal totalImposto = BigDecimal.ZERO;

    @OneToMany(mappedBy = "compra", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ItemCompra> itens = new ArrayList<>();

    public void addItem(ItemCompra item) {
        itens.add(item);
        item.setCompra(this);
        recalculateTotals();
    }

    public void removeItem(ItemCompra item) {
        itens.remove(item);
        item.setCompra(null);
        recalculateTotals();
    }

    /** Recalcula os totais do documento a partir das linhas. */
    public void recalculateTotals() {
        this.total = BigDecimal.ZERO;
        this.totalImposto = BigDecimal.ZERO;
        for (ItemCompra item : itens) {
            item.calculateTotals();
            this.total = this.total.add(item.getTotal());
            this.totalImposto = this.totalImposto.add(item.getValorIva());
        }
    }

    public Fornecedor getFornecedor() {
        return fornecedor;
    }

    public void setFornecedor(Fornecedor fornecedor) {
        this.fornecedor = fornecedor;
    }

    public String getNumero() {
        return numero;
    }

    public void setNumero(String numero) {
        this.numero = numero;
    }

    public LocalDate getDataEmissao() {
        return dataEmissao;
    }

    public void setDataEmissao(LocalDate dataEmissao) {
        this.dataEmissao = dataEmissao;
    }

    public LocalDate getDataVencimento() {
        return dataVencimento;
    }

    public void setDataVencimento(LocalDate dataVencimento) {
        this.dataVencimento = dataVencimento;
    }

    public String getObservacoes() {
        return observacoes;
    }

    public void setObservacoes(String observacoes) {
        this.observacoes = observacoes;
    }

    public BigDecimal getTotal() {
        return total;
    }

    public void setTotal(BigDecimal total) {
        this.total = total;
    }

    public BigDecimal getTotalImposto() {
        return totalImposto;
    }

    public void setTotalImposto(BigDecimal totalImposto) {
        this.totalImposto = totalImposto;
    }

    public List<ItemCompra> getItens() {
        return itens;
    }

    public void setItens(List<ItemCompra> itens) {
        this.itens = itens;
    }
}
