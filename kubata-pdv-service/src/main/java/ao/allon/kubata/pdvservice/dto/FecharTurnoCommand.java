package ao.allon.kubata.pdvservice.dto;

import java.math.BigDecimal;

public class FecharTurnoCommand {

    private Long caixaId;                    // null = caixa aberto do operador
    private BigDecimal saldoContadoDinheiro;
    private BigDecimal saldoContadoTpa;
    private BigDecimal saldoContadoTransferencia;
    private BigDecimal tolerancia;           // divergência máxima sem justificativa
    private String observacoes;
    private String justificativa;            // obrigatória se divergência > tolerância

    public Long getCaixaId() { return caixaId; }
    public void setCaixaId(Long caixaId) { this.caixaId = caixaId; }

    public BigDecimal getSaldoContadoDinheiro() { return saldoContadoDinheiro; }
    public void setSaldoContadoDinheiro(BigDecimal saldoContadoDinheiro) { this.saldoContadoDinheiro = saldoContadoDinheiro; }

    public BigDecimal getSaldoContadoTpa() { return saldoContadoTpa; }
    public void setSaldoContadoTpa(BigDecimal saldoContadoTpa) { this.saldoContadoTpa = saldoContadoTpa; }

    public BigDecimal getSaldoContadoTransferencia() { return saldoContadoTransferencia; }
    public void setSaldoContadoTransferencia(BigDecimal saldoContadoTransferencia) { this.saldoContadoTransferencia = saldoContadoTransferencia; }

    public BigDecimal getTolerancia() { return tolerancia; }
    public void setTolerancia(BigDecimal tolerancia) { this.tolerancia = tolerancia; }

    public String getObservacoes() { return observacoes; }
    public void setObservacoes(String observacoes) { this.observacoes = observacoes; }

    public String getJustificativa() { return justificativa; }
    public void setJustificativa(String justificativa) { this.justificativa = justificativa; }
}
