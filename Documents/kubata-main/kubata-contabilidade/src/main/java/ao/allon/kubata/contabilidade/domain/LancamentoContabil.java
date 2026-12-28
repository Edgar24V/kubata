package ao.allon.kubata.contabilidade.domain;

import ao.allon.kubata.core.domain.BaseEntity;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Lançamento contabilístico por partidas dobradas (cabeçalho).
 */
@Entity(name = "PdvLancamentoContabil")
@Table(name = "ctb_lancamentos_contabeis")
public class LancamentoContabil extends BaseEntity {

    public enum Estado {
        RASCUNHO, INTEGRADO, ANULADO
    }

    @Column(nullable = false, unique = true, length = 60)
    private String numero;

    @Column(name = "data_lancamento", nullable = false)
    private LocalDateTime dataLancamento = LocalDateTime.now();

    @Column(nullable = false, length = 40)
    private String diario = "VENDAS";

    @Column(nullable = false, length = 255)
    private String descricao;

    @Column(name = "origem_tipo", length = 40)
    private String origemTipo;

    @Column(name = "origem_id")
    private Long origemId;

    @Column(name = "origem_numero", length = 80)
    private String origemNumero;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Estado estado = Estado.RASCUNHO;

    @OneToMany(mappedBy = "lancamento", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<LinhaLancamento> linhas = new ArrayList<>();

    public void addLinha(LinhaLancamento linha) {
        linha.setLancamento(this);
        this.linhas.add(linha);
    }

    public BigDecimal getTotalDebito() {
        return linhas.stream()
                .map(LinhaLancamento::getDebito)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public BigDecimal getTotalCredito() {
        return linhas.stream()
                .map(LinhaLancamento::getCredito)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public String getNumero() { return numero; }
    public void setNumero(String numero) { this.numero = numero; }

    public LocalDateTime getDataLancamento() { return dataLancamento; }
    public void setDataLancamento(LocalDateTime dataLancamento) { this.dataLancamento = dataLancamento; }

    public String getDiario() { return diario; }
    public void setDiario(String diario) { this.diario = diario; }

    public String getDescricao() { return descricao; }
    public void setDescricao(String descricao) { this.descricao = descricao; }

    public String getOrigemTipo() { return origemTipo; }
    public void setOrigemTipo(String origemTipo) { this.origemTipo = origemTipo; }

    public Long getOrigemId() { return origemId; }
    public void setOrigemId(Long origemId) { this.origemId = origemId; }

    public String getOrigemNumero() { return origemNumero; }
    public void setOrigemNumero(String origemNumero) { this.origemNumero = origemNumero; }

    public Estado getEstado() { return estado; }
    public void setEstado(Estado estado) { this.estado = estado; }

    public List<LinhaLancamento> getLinhas() { return linhas; }
    public void setLinhas(List<LinhaLancamento> linhas) { this.linhas = linhas; }
}
