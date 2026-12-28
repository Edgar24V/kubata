package ao.allon.kubata.pdvui.service;

import ao.allon.kubata.faturacao.domain.Fatura;
import ao.allon.kubata.faturacao.service.JasperReportService;
import ao.allon.kubata.faturacao.service.printer.PrinterService;
import ao.allon.kubata.faturacao.service.report.InvoiceReportService;
import net.sf.jasperreports.engine.JRPrintElement;
import net.sf.jasperreports.engine.JasperPrint;
import net.sf.jasperreports.engine.JRPrintPage;
import net.sf.jasperreports.engine.JRPrintText;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.mock;

@ExtendWith(MockitoExtension.class)
class PdvImpressaoServiceTest {

    @Mock private InvoiceReportService invoiceReportService;
    @Mock private PrinterService printerService;
    @Mock private JasperReportService jasperReportService;

    private PdvImpressaoService impressaoService;

    @BeforeEach
    void setUp() {
        impressaoService = new PdvImpressaoService(invoiceReportService, printerService, jasperReportService);
    }

    @Test
    void imprimeOriginalEExemplarDoClienteNoMesmoTrabalho() throws Exception {
        JasperPrint original = new JasperPrint();
        original.addPage(mock(JRPrintPage.class));
        JasperPrint copiaCliente = new JasperPrint();
        JRPrintPage paginaCopia = mock(JRPrintPage.class);
        JRPrintText rotuloOriginal = mock(JRPrintText.class);
        List<JRPrintElement> elementosCopia = new ArrayList<>();
        elementosCopia.add(rotuloOriginal);
        when(paginaCopia.getElements()).thenReturn(elementosCopia);
        when(rotuloOriginal.getFullText()).thenReturn("ORIGINAL");
        copiaCliente.addPage(paginaCopia);

        when(invoiceReportService.createInvoiceThermalPrint(any(), anyList()))
                .thenReturn(original, copiaCliente);

        String aviso = impressaoService.imprimirTalaoPosCommit(
                new Fatura(), "Impressora POS", false, true, false);

        assertNull(aviso);
        assertEquals(2, original.getPages().size());
        verify(rotuloOriginal).setText("CÓPIA DO CLIENTE");
        verify(invoiceReportService).printJasper(original, "Impressora POS");
    }

}
