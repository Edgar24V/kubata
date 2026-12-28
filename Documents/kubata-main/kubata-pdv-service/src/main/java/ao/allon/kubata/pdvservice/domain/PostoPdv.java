package ao.allon.kubata.pdvservice.domain;

import ao.allon.kubata.core.domain.BaseEntity;
import ao.allon.kubata.faturacao.domain.Armazem;
import ao.allon.kubata.faturacao.domain.Serie;
import jakarta.persistence.*;

import java.math.BigDecimal;

/**
 * Posto/terminal de PDV. Define o armazém de saída de stock, a série documental
 * por defeito e os limites operacionais (desconto máximo, stock negativo).
 */
@Entity
@Table(name = "postos_pdv")
public class PostoPdv extends BaseEntity {

    @Column(nullable = false, unique = true, length = 50)
    private String codigo;

    @Column(nullable = false, length = 150)
    private String nome;

    @Column(length = 255)
    private String localizacao;

    @ManyToOne
    @JoinColumn(name = "armazem_id")
    private Armazem armazem;

    @ManyToOne
    @JoinColumn(name = "serie_id")
    private Serie serie;

    @Column(length = 255)
    private String impressora;

    @Column(name = "desconto_max_percentual", precision = 5, scale = 2)
    private BigDecimal descontoMaxPercentual;

    @Column(name = "permitir_stock_negativo", nullable = false)
    private Boolean permitirStockNegativo = false;

    @Column(name = "empresa_id")
    private Long empresaId;

    @Column(name = "tipo_documento", length = 20)
    private String tipoDocumento = "FR";

    @Column(name = "cliente_padrao_id")
    private Long clientePadraoId;

    @Column(length = 10)
    private String moeda = "AOA";

    @Column(name = "formas_pagamento", length = 255)
    private String formasPagamento = "DINHEIRO,CARTAO_POS,TRANSFERENCIA_BANCARIA";

    @Column(name = "ruptura_stock_modo", length = 20)
    private String rupturaStockModo = "BLOQUEAR";

    @Column(name = "caixa_tesouraria_nome", length = 150)
    private String caixaTesourariaNome;

    @Column(columnDefinition = "TEXT")
    private String observacoes;

    // ---- Periféricos: Terminal de pagamento (TPA) ----

    @Column(name = "tpa_modo", length = 20)
    private String tpaModo;

    @Column(name = "tpa_porta", length = 50)
    private String tpaPorta;

    @Column(name = "tpa_baud")
    private Integer tpaBaud;

    @Column(name = "tpa_host", length = 100)
    private String tpaHost;

    @Column(name = "tpa_porta_tcp")
    private Integer tpaPortaTcp;

    @Column(name = "tpa_timeout_ms")
    private Integer tpaTimeoutMs;

    // ---- Periféricos: Balança ----

    @Column(name = "balanca_modo", length = 20)
    private String balancaModo;

    @Column(name = "balanca_porta", length = 50)
    private String balancaPorta;

    @Column(name = "balanca_baud")
    private Integer balancaBaud;

    public String getCodigo() { return codigo; }
    public void setCodigo(String codigo) { this.codigo = codigo; }

    public String getNome() { return nome; }
    public void setNome(String nome) { this.nome = nome; }

    public String getLocalizacao() { return localizacao; }
    public void setLocalizacao(String localizacao) { this.localizacao = localizacao; }

    public Armazem getArmazem() { return armazem; }
    public void setArmazem(Armazem armazem) { this.armazem = armazem; }

    public Serie getSerie() { return serie; }
    public void setSerie(Serie serie) { this.serie = serie; }

    public String getImpressora() { return impressora; }
    public void setImpressora(String impressora) { this.impressora = impressora; }

    public BigDecimal getDescontoMaxPercentual() { return descontoMaxPercentual; }
    public void setDescontoMaxPercentual(BigDecimal descontoMaxPercentual) { this.descontoMaxPercentual = descontoMaxPercentual; }

    public Boolean getPermitirStockNegativo() { return permitirStockNegativo; }
    public void setPermitirStockNegativo(Boolean permitirStockNegativo) { this.permitirStockNegativo = permitirStockNegativo; }

    public Long getEmpresaId() { return empresaId; }
    public void setEmpresaId(Long empresaId) { this.empresaId = empresaId; }

    public String getTipoDocumento() { return tipoDocumento; }
    public void setTipoDocumento(String tipoDocumento) { this.tipoDocumento = tipoDocumento; }

    public Long getClientePadraoId() { return clientePadraoId; }
    public void setClientePadraoId(Long clientePadraoId) { this.clientePadraoId = clientePadraoId; }

    public String getMoeda() { return moeda; }
    public void setMoeda(String moeda) { this.moeda = moeda; }

    public String getFormasPagamento() { return formasPagamento; }
    public void setFormasPagamento(String formasPagamento) { this.formasPagamento = formasPagamento; }

    public String getRupturaStockModo() { return rupturaStockModo; }
    public void setRupturaStockModo(String rupturaStockModo) { this.rupturaStockModo = rupturaStockModo; }

    public String getCaixaTesourariaNome() { return caixaTesourariaNome; }
    public void setCaixaTesourariaNome(String caixaTesourariaNome) { this.caixaTesourariaNome = caixaTesourariaNome; }

    public String getObservacoes() { return observacoes; }
    public void setObservacoes(String observacoes) { this.observacoes = observacoes; }

    public String getTpaModo() { return tpaModo; }
    public void setTpaModo(String tpaModo) { this.tpaModo = tpaModo; }

    public String getTpaPorta() { return tpaPorta; }
    public void setTpaPorta(String tpaPorta) { this.tpaPorta = tpaPorta; }

    public Integer getTpaBaud() { return tpaBaud; }
    public void setTpaBaud(Integer tpaBaud) { this.tpaBaud = tpaBaud; }

    public String getTpaHost() { return tpaHost; }
    public void setTpaHost(String tpaHost) { this.tpaHost = tpaHost; }

    public Integer getTpaPortaTcp() { return tpaPortaTcp; }
    public void setTpaPortaTcp(Integer tpaPortaTcp) { this.tpaPortaTcp = tpaPortaTcp; }

    public Integer getTpaTimeoutMs() { return tpaTimeoutMs; }
    public void setTpaTimeoutMs(Integer tpaTimeoutMs) { this.tpaTimeoutMs = tpaTimeoutMs; }

    public String getBalancaModo() { return balancaModo; }
    public void setBalancaModo(String balancaModo) { this.balancaModo = balancaModo; }

    public String getBalancaPorta() { return balancaPorta; }
    public void setBalancaPorta(String balancaPorta) { this.balancaPorta = balancaPorta; }

    public Integer getBalancaBaud() { return balancaBaud; }
    public void setBalancaBaud(Integer balancaBaud) { this.balancaBaud = balancaBaud; }
}
