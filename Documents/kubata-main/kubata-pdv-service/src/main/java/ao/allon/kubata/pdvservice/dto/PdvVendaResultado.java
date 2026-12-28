package ao.allon.kubata.pdvservice.dto;

import ao.allon.kubata.faturacao.domain.Fatura;
import ao.allon.kubata.pdvservice.domain.PagamentoDocumento;

import java.math.BigDecimal;
import java.util.List;

public class PdvVendaResultado {

    private Fatura fatura;
    private BigDecimal troco;
    private List<PagamentoDocumento> pagamentos;

    public PdvVendaResultado() {}

    public PdvVendaResultado(Fatura fatura, BigDecimal troco, List<PagamentoDocumento> pagamentos) {
        this.fatura = fatura;
        this.troco = troco;
        this.pagamentos = pagamentos;
    }

    public Fatura getFatura() { return fatura; }
    public void setFatura(Fatura fatura) { this.fatura = fatura; }

    public BigDecimal getTroco() { return troco; }
    public void setTroco(BigDecimal troco) { this.troco = troco; }

    public List<PagamentoDocumento> getPagamentos() { return pagamentos; }
    public void setPagamentos(List<PagamentoDocumento> pagamentos) { this.pagamentos = pagamentos; }
}
