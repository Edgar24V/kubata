package ao.allon.kubata.pdvservice.dto;

import ao.allon.kubata.faturacao.domain.Caixa;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Resultado do fecho cego: esperado (calculado pelo sistema) vs contado (operador).
 * Só é devolvido DEPOIS do fecho — durante a contagem o operador não vê os esperados.
 */
public class FechoResultado {

    private Caixa caixa;
    private Map<String, BigDecimal> esperado;
    private Map<String, BigDecimal> contado;
    private Map<String, BigDecimal> diferenca;

    public Caixa getCaixa() { return caixa; }
    public void setCaixa(Caixa caixa) { this.caixa = caixa; }

    public Map<String, BigDecimal> getEsperado() { return esperado; }
    public void setEsperado(Map<String, BigDecimal> esperado) { this.esperado = esperado; }

    public Map<String, BigDecimal> getContado() { return contado; }
    public void setContado(Map<String, BigDecimal> contado) { this.contado = contado; }

    public Map<String, BigDecimal> getDiferenca() { return diferenca; }
    public void setDiferenca(Map<String, BigDecimal> diferenca) { this.diferenca = diferenca; }
}
