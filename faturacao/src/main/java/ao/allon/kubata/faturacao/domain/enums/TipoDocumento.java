package ao.allon.kubata.faturacao.domain.enums;

public enum TipoDocumento {
    FATURA("FT", "Fatura"),
    FATURA_RECIBO("FR", "Fatura/Recibo"),
    VENDA_A_DINHEIRO("VD", "Venda a Dinheiro"),
    RECIBO("RC", "Recibo"),
    NOTA_CREDITO("NC", "Nota de Crédito"),
    NOTA_DEBITO("ND", "Nota de Débito"),
    GUIA_TRANSPORTE("GT", "Guia de Transporte"),
    GUIA_REMESSA("GR", "Guia de Remessa"),
    AUTO_FATURA("AF", "Autofactura"),
    ENCOMENDA("EC", "Encomenda"),
    ORCAMENTO("OR", "Orçamento"),
    PRO_FORMA("PP", "Fatura Pró-Forma"),
    DOC_CONFERENCIA("DC", "Documento de Conferência"),
    OUTROS("OT", "Outros");

    private final String codigo;
    private final String descricao;

    TipoDocumento(String codigo, String descricao) {
        this.codigo = codigo;
        this.descricao = descricao;
    }

    public String getCodigo() {
        return codigo;
    }

    public String getDescricao() {
        return descricao;
    }

    /**
     * Indica se o documento é fiscal (sujeito a série sequencial, hash encadeado,
     * assinatura e comunicação SAF-T-AO / AGT).
     */
    public boolean isDocumentoFiscal() {
        return switch (this) {
            case FATURA, FATURA_RECIBO, VENDA_A_DINHEIRO, NOTA_CREDITO, NOTA_DEBITO, AUTO_FATURA -> true;
            default -> false;
        };
    }

    /**
     * Indica se é um documento informativo / de trabalho (sem valor fiscal de fatura).
     * Conforme normas da AGT, deve exibir a legenda "Este documento não serve de fatura".
     */
    public boolean isDocumentoInformativo() {
        return switch (this) {
            case ORCAMENTO, PRO_FORMA, ENCOMENDA, DOC_CONFERENCIA -> true;
            default -> false;
        };
    }

    /** Indica se é um documento de transporte / circulação de mercadorias (GT / GR). */
    public boolean isDocumentoTransporte() {
        return this == GUIA_TRANSPORTE || this == GUIA_REMESSA;
    }

    /** Indica se exige referência a um documento fiscal de origem (NC / ND). */
    public boolean exigeDocumentoOrigem() {
        return this == NOTA_CREDITO || this == NOTA_DEBITO;
    }

    /**
     * Indica se o documento admite emissão posterior de Recibo (RC).
     * FR e VD são liquidados no acto da emissão, pelo que não geram RC.
     */
    public boolean permiteRecibo() {
        return this == FATURA || this == NOTA_DEBITO;
    }

    /** Legenda obrigatória da AGT para documentos que não servem de fatura. */
    public String getLegendaAgt() {
        return isDocumentoInformativo() ? "Este documento não serve de fatura." : "";
    }

    /** Indica se o documento pode ser convertido directamente em Fatura (FT) ou Fatura-Recibo (FR). */
    public boolean podeConverterParaFatura() {
        return this == ORCAMENTO || this == PRO_FORMA || this == ENCOMENDA || this == GUIA_REMESSA;
    }

    @Override
    public String toString() {
        return descricao;
    }
}
