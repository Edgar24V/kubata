package ao.allon.kubata.contabilidade.domain;

import ao.allon.kubata.core.domain.BaseEntity;
import jakarta.persistence.*;

/**
 * Conta do Plano Geral de Contabilidade (PGC Angola).
 */
@Entity(name = "PdvPlanoConta")
@Table(name = "ctb_plano_contas")
public class PlanoConta extends BaseEntity {

    public enum TipoConta {
        ATIVO, PASSIVO, CAPITAL_PROPRIO, PROVEITO, CUSTO
    }

    public enum Natureza {
        DEVEDORA, CREDORA
    }

    @Column(nullable = false, unique = true, length = 30)
    private String codigo;

    @Column(nullable = false, length = 180)
    private String designacao;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TipoConta tipo = TipoConta.ATIVO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Natureza natureza = Natureza.DEVEDORA;

    @Column(name = "aceita_lancamentos", nullable = false)
    private boolean aceitaLancamentos = true;

    public String getCodigo() { return codigo; }
    public void setCodigo(String codigo) { this.codigo = codigo; }

    public String getDesignacao() { return designacao; }
    public void setDesignacao(String designacao) { this.designacao = designacao; }

    public TipoConta getTipo() { return tipo; }
    public void setTipo(TipoConta tipo) { this.tipo = tipo; }

    public Natureza getNatureza() { return natureza; }
    public void setNatureza(Natureza natureza) { this.natureza = natureza; }

    public boolean isAceitaLancamentos() { return aceitaLancamentos; }
    public void setAceitaLancamentos(boolean aceitaLancamentos) { this.aceitaLancamentos = aceitaLancamentos; }
}
