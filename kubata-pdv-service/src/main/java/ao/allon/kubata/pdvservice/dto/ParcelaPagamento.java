package ao.allon.kubata.pdvservice.dto;

import ao.allon.kubata.faturacao.domain.enums.MetodoPagamento;

import java.math.BigDecimal;

public class ParcelaPagamento {

    private MetodoPagamento metodo;
    private BigDecimal valor;

    public ParcelaPagamento() {}

    public ParcelaPagamento(MetodoPagamento metodo, BigDecimal valor) {
        this.metodo = metodo;
        this.valor = valor;
    }

    public MetodoPagamento getMetodo() { return metodo; }
    public void setMetodo(MetodoPagamento metodo) { this.metodo = metodo; }

    public BigDecimal getValor() { return valor; }
    public void setValor(BigDecimal valor) { this.valor = valor; }
}
