package ao.allon.kubata.contabilidade.domain;

import ao.allon.kubata.core.domain.BaseEntity;
import jakarta.persistence.*;

import java.math.BigDecimal;

/**
 * Linha de movimento contabilístico (débito / crédito).
 */
@Entity(name = "PdvLinhaLancamento")
@Table(name = "ctb_linhas_lancamento")
public class LinhaLancamento extends BaseEntity {

    @ManyToOne(optional = false)
    @JoinColumn(name = "lancamento_id", nullable = false)
    private LancamentoContabil lancamento;

    @ManyToOne(optional = false)
    @JoinColumn(name = "conta_id", nullable = false)
    private PlanoConta conta;

    @Column(length = 255)
    private String descricao;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal debito = BigDecimal.ZERO;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal credito = BigDecimal.ZERO;

    public LancamentoContabil getLancamento() { return lancamento; }
    public void setLancamento(LancamentoContabil lancamento) { this.lancamento = lancamento; }

    public PlanoConta getConta() { return conta; }
    public void setConta(PlanoConta conta) { this.conta = conta; }

    public String getDescricao() { return descricao; }
    public void setDescricao(String descricao) { this.descricao = descricao; }

    public BigDecimal getDebito() { return debito; }
    public void setDebito(BigDecimal debito) { this.debito = debito != null ? debito : BigDecimal.ZERO; }

    public BigDecimal getCredito() { return credito; }
    public void setCredito(BigDecimal credito) { this.credito = credito != null ? credito : BigDecimal.ZERO; }
}
