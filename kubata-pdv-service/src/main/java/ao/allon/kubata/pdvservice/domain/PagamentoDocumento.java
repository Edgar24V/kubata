package ao.allon.kubata.pdvservice.domain;

import ao.allon.kubata.core.domain.BaseEntity;
import ao.allon.kubata.faturacao.domain.Caixa;
import ao.allon.kubata.faturacao.domain.Fatura;
import ao.allon.kubata.faturacao.domain.enums.MetodoPagamento;
import jakarta.persistence.*;

import java.math.BigDecimal;

/**
 * Registo de pagamento ao nível do documento de venda PDV.
 * Complementa a entidade {@code pagamentos} (faturacao) com troco, turno de caixa,
 * posto e chave de idempotência para retries seguros do cliente POS.
 */
@Entity
@Table(name = "pagamentos_documento",
        uniqueConstraints = @UniqueConstraint(columnNames = {"idempotency_key", "metodo"}))
public class PagamentoDocumento extends BaseEntity {

    @ManyToOne(optional = false)
    @JoinColumn(name = "fatura_id", nullable = false)
    private Fatura fatura;

    @ManyToOne
    @JoinColumn(name = "caixa_id")
    private Caixa caixa;

    @ManyToOne
    @JoinColumn(name = "posto_id")
    private PostoPdv posto;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private MetodoPagamento metodo;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal valor;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal troco = BigDecimal.ZERO;

    @Column(name = "idempotency_key", length = 80)
    private String idempotencyKey;

    public PagamentoDocumento() {}

    public PagamentoDocumento(Fatura fatura, Caixa caixa, PostoPdv posto,
                              MetodoPagamento metodo, BigDecimal valor,
                              BigDecimal troco, String idempotencyKey) {
        this.fatura = fatura;
        this.caixa = caixa;
        this.posto = posto;
        this.metodo = metodo;
        this.valor = valor;
        this.troco = troco != null ? troco : BigDecimal.ZERO;
        this.idempotencyKey = idempotencyKey;
    }

    public Fatura getFatura() { return fatura; }
    public void setFatura(Fatura fatura) { this.fatura = fatura; }

    public Caixa getCaixa() { return caixa; }
    public void setCaixa(Caixa caixa) { this.caixa = caixa; }

    public PostoPdv getPosto() { return posto; }
    public void setPosto(PostoPdv posto) { this.posto = posto; }

    public MetodoPagamento getMetodo() { return metodo; }
    public void setMetodo(MetodoPagamento metodo) { this.metodo = metodo; }

    public BigDecimal getValor() { return valor; }
    public void setValor(BigDecimal valor) { this.valor = valor; }

    public BigDecimal getTroco() { return troco; }
    public void setTroco(BigDecimal troco) { this.troco = troco; }

    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
}
