package ao.allon.kubata.pdvui.service;

import ao.allon.kubata.faturacao.domain.Cliente;
import ao.allon.kubata.faturacao.domain.Fatura;
import ao.allon.kubata.faturacao.domain.ItemFatura;
import ao.allon.kubata.faturacao.domain.Produto;
import ao.allon.kubata.faturacao.enums.UnidadeMedida;
import ao.allon.kubata.faturacao.service.JasperReportService;
import ao.allon.kubata.faturacao.service.printer.PrinterService;
import ao.allon.kubata.faturacao.util.Qty;
import ao.allon.kubata.faturacao.service.report.InvoiceItemData;
import ao.allon.kubata.faturacao.service.report.InvoiceReportData;
import ao.allon.kubata.faturacao.service.report.InvoiceReportService;
import javafx.application.Platform;
import net.sf.jasperreports.engine.JRPrintElement;
import net.sf.jasperreports.engine.JRPrintPage;
import net.sf.jasperreports.engine.JRPrintText;
import net.sf.jasperreports.engine.JasperPrint;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.awt.Desktop;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Serviço de impressão pós-commit do PDV (talão térmico 80mm, PDF A4, 2ª Via e abertura de gaveta).
 * Executado apenas após o commit da transação na base de dados; falhas de impressora
 * nunca revertem a venda já registada.
 */
@Service
public class PdvImpressaoService {

    private static final Logger log = LoggerFactory.getLogger(PdvImpressaoService.class);
    private static final String CUSTOMER_COPY_LABEL = "CÓPIA DO CLIENTE";

    private final InvoiceReportService invoiceReportService;
    private final PrinterService printerService;
    private final JasperReportService jasperReportService;

    public PdvImpressaoService(InvoiceReportService invoiceReportService,
                               PrinterService printerService,
                               JasperReportService jasperReportService) {
        this.invoiceReportService = invoiceReportService;
        this.printerService = printerService;
        this.jasperReportService = jasperReportService;
    }

    /**
     * Imprime o talão térmico 80mm e, se aplicável, envia o comando de abertura de gaveta.
     *
     * @return null em caso de sucesso ou uma mensagem quando o talão não pôde ser preparado
     */
    public String imprimirTalaoPosCommit(Fatura fatura, String printerName, boolean abrirGaveta) {
        return imprimirTalaoPosCommit(fatura, printerName, abrirGaveta, false, false);
    }

    public String imprimirTalaoPosCommit(Fatura fatura, String printerName, boolean abrirGaveta,
                                         boolean imprimirCopiaCliente, boolean usarVisualizador) {
        if (fatura == null) return "Documento nulo.";
        try {
            InvoiceReportData header = toHeader(fatura);
            List<InvoiceItemData> items = toItems(fatura);
            JasperPrint documento = invoiceReportService.createInvoiceThermalPrint(header, items);
            if (imprimirCopiaCliente) {
                JasperPrint copiaCliente = invoiceReportService.createInvoiceThermalPrint(header, items);
                marcarCopiaCliente(copiaCliente);
                documento.getPages().addAll(copiaCliente.getPages());
            }
            if (usarVisualizador) {
                Platform.runLater(() -> jasperReportService.showReport(documento));
            } else {
                invoiceReportService.printJasper(documento, printerName);
            }
            if (abrirGaveta && !usarVisualizador) {
                printerService.abrirGaveta(printerName);
            }
            return null;
        } catch (Exception ex) {
            log.warn("Falha ao gerar, mostrar ou imprimir o talão da fatura {} (venda mantida íntegra para 2ª Via): {}",
                    fatura.getNumero(), ex.getMessage());
            return "Venda gravada, mas não foi possível gerar, mostrar ou imprimir o talão ("
                    + ex.getMessage() + "). Use Reimpressão (2ª Via).";
        }
    }

    static void marcarCopiaCliente(JasperPrint documento) {
        boolean marcada = false;
        for (JRPrintPage page : documento.getPages()) {
            for (JRPrintElement element : page.getElements()) {
                if (element instanceof JRPrintText text && "ORIGINAL".equals(text.getFullText())) {
                    text.setText(CUSTOMER_COPY_LABEL);
                    marcada = true;
                }
            }
        }
        if (!marcada) {
            throw new IllegalStateException("O relatório térmico não contém a indicação ORIGINAL para substituir.");
        }
    }

    /**
     * Exporta e abre o documento em PDF A4 (útil para 2ª Via em formato A4).
     */
    public Path gerarEAbrirPdfA4(Fatura fatura) throws Exception {
        InvoiceReportData header = toHeader(fatura);
        List<InvoiceItemData> items = toItems(fatura);
        byte[] pdf = invoiceReportService.generateInvoicePdf(header, items);
        String safeNo = fatura.getNumero() != null
                ? fatura.getNumero().replaceAll("[^A-Za-z0-9._-]", "_")
                : "documento";
        Path out = Files.createTempFile("kubata-pdv-" + safeNo + "-", ".pdf");
        Files.write(out, pdf);
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
            Desktop.getDesktop().open(out.toFile());
        }
        return out;
    }

    public boolean abrirGaveta(String printerName) {
        return printerService.abrirGaveta(printerName);
    }

    private InvoiceReportData toHeader(Fatura f) {
        Cliente c = f.getCliente();
        LocalDateTime emissao = f.getDataEmissao() != null
                ? f.getDataEmissao().atStartOfDay()
                : LocalDateTime.now();
        LocalDateTime systemEntry = f.getSystemEntryDate() != null ? f.getSystemEntryDate() : emissao;
        String operador = f.getUsuario() != null ? f.getUsuario().getNome() : "Operador PDV";
        return new InvoiceReportData(
                f.getNumero(),
                emissao,
                systemEntry,
                operador,
                c != null ? c.getNome() : "Consumidor Final",
                c != null && c.getNif() != null ? c.getNif() : "999999999",
                nz(f.getSubtotal()),
                nz(f.getIva()),
                nz(f.getTotal()),
                BigDecimal.ZERO,
                nz(f.getTotalRetencao()),
                f.getHash(),
                f.getHashAnterior()
        );
    }

    private List<InvoiceItemData> toItems(Fatura f) {
        List<InvoiceItemData> list = new ArrayList<>();
        if (f.getItens() == null) return list;
        for (ItemFatura item : f.getItens()) {
            Produto produto = item.getProduto();
            String code = produto != null && produto.getCodigo() != null
                    ? produto.getCodigo()
                    : "-";
            BigDecimal quantidade = Qty.qtyOrInt(item.getQuantidadeDecimal(), item.getQuantidade());
            list.add(new InvoiceItemData(
                    code,
                    item.getDescricao() != null ? item.getDescricao() : "",
                    quantidade,
                    unidade(produto),
                    nz(item.getPrecoUnitario()),
                    nz(item.getPercentualIva()),
                    nz(item.getTotal()),
                    item.getCodigoIsencao(),
                    item.getMotivoIsencao()
            ));
        }
        return list;
    }

    /** Unidade de medida impressa no talão (abreviaturas AGT/PDV). */
    private String unidade(Produto p) {
        UnidadeMedida u = p != null ? p.getUnidadeMedida() : null;
        if (u == null) return "UN";
        return switch (u) {
            case KILOGRAMA -> "KG";
            case LITRO -> "LT";
            case METRO -> "MT";
            case CAIXA -> "CX";
            case HORA -> "HR";
            case SERVICO -> "SV";
            default -> "UN";
        };
    }

    private BigDecimal nz(BigDecimal v) {
        return v != null ? v : BigDecimal.ZERO;
    }
}
