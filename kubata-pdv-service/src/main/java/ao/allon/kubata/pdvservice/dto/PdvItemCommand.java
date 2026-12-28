package ao.allon.kubata.pdvservice.dto;

import java.math.BigDecimal;

public class PdvItemCommand {

    private Long produtoId;
    private Integer quantidade;
    private BigDecimal quantidadeDecimal;   // artigo pesável (balança) — tem prioridade sobre "quantidade"
    private BigDecimal precoUnitario;   // null = preço de tabela do produto
    private BigDecimal descontoPercentual;
    private String lote;

    public Long getProdutoId() { return produtoId; }
    public void setProdutoId(Long produtoId) { this.produtoId = produtoId; }

    public Integer getQuantidade() { return quantidade; }
    public void setQuantidade(Integer quantidade) { this.quantidade = quantidade; }

    public BigDecimal getQuantidadeDecimal() { return quantidadeDecimal; }
    public void setQuantidadeDecimal(BigDecimal quantidadeDecimal) { this.quantidadeDecimal = quantidadeDecimal; }

    public BigDecimal getPrecoUnitario() { return precoUnitario; }
    public void setPrecoUnitario(BigDecimal precoUnitario) { this.precoUnitario = precoUnitario; }

    public BigDecimal getDescontoPercentual() { return descontoPercentual; }
    public void setDescontoPercentual(BigDecimal descontoPercentual) { this.descontoPercentual = descontoPercentual; }

    public String getLote() { return lote; }
    public void setLote(String lote) { this.lote = lote; }
}
