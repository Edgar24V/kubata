package ao.allon.kubata.pdvservice.dto;

import java.math.BigDecimal;
import java.util.List;

public class PdvVendaCommand {

    private Long postoId;
    private Long clienteId;             // null = Consumidor Final
    private List<PdvItemCommand> itens;
    private List<ParcelaPagamento> pagamentos;
    private BigDecimal descontoPercentual; // desconto global sobre o total
    private String observacoes;
    private String idempotencyKey;      // UUID gerado pelo cliente POS por venda

    public Long getPostoId() { return postoId; }
    public void setPostoId(Long postoId) { this.postoId = postoId; }

    public Long getClienteId() { return clienteId; }
    public void setClienteId(Long clienteId) { this.clienteId = clienteId; }

    public List<PdvItemCommand> getItens() { return itens; }
    public void setItens(List<PdvItemCommand> itens) { this.itens = itens; }

    public List<ParcelaPagamento> getPagamentos() { return pagamentos; }
    public void setPagamentos(List<ParcelaPagamento> pagamentos) { this.pagamentos = pagamentos; }

    public BigDecimal getDescontoPercentual() { return descontoPercentual; }
    public void setDescontoPercentual(BigDecimal descontoPercentual) { this.descontoPercentual = descontoPercentual; }

    public String getObservacoes() { return observacoes; }
    public void setObservacoes(String observacoes) { this.observacoes = observacoes; }

    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
}
