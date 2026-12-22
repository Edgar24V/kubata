package ao.allon.kubata.pdvservice.service;

import ao.allon.kubata.core.repository.EmpresaRepository;
import ao.allon.kubata.faturacao.domain.enums.TipoDocumento;
import ao.allon.kubata.faturacao.service.CaixaService;
import ao.allon.kubata.faturacao.service.ClienteService;
import ao.allon.kubata.faturacao.service.EstoqueService;
import ao.allon.kubata.faturacao.service.SerieService;
import ao.allon.kubata.pdvservice.domain.PostoPdv;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * Validação de prontidão operacional do POS/PDV (modelo PRIMAVERA V10).
 *
 * <p>Antes de abrir o terminal numa empresa nova, verifica os 6 pré-requisitos
 * essenciais: Empresa, Armazém, Série documental activa, Cliente padrão
 * (Consumidor Final), Posto de Venda configurado e estado da Caixa/Tesouraria.</p>
 */
@Service
public class PdvReadinessService {

    public record CheckItem(String area, String titulo, boolean ok, boolean obrigatorio, String detalhe) {}

    public record ReadinessReport(boolean prontoParaVender, boolean temAvisos, List<CheckItem> items) {
        public String toSummaryText() {
            StringBuilder sb = new StringBuilder();
            for (CheckItem item : items) {
                String badge = item.ok() ? "✅" : (item.obrigatorio() ? "❌" : "⚠️");
                sb.append(badge).append(" [").append(item.area()).append("] ").append(item.titulo())
                        .append("\n   ").append(item.detalhe()).append("\n\n");
            }
            return sb.toString().trim();
        }
    }

    private final EmpresaRepository empresaRepository;
    private final EstoqueService estoqueService;
    private final SerieService serieService;
    private final ClienteService clienteService;
    private final PostoPdvService postoPdvService;
    private final CaixaService caixaService;

    public PdvReadinessService(EmpresaRepository empresaRepository,
                               EstoqueService estoqueService,
                               SerieService serieService,
                               ClienteService clienteService,
                               PostoPdvService postoPdvService,
                               CaixaService caixaService) {
        this.empresaRepository = empresaRepository;
        this.estoqueService = estoqueService;
        this.serieService = serieService;
        this.clienteService = clienteService;
        this.postoPdvService = postoPdvService;
        this.caixaService = caixaService;
    }

    @Transactional(readOnly = true)
    public ReadinessReport verificar() {
        List<CheckItem> items = new ArrayList<>();

        // 1. Empresa
        boolean empresaOk = false;
        String empresaDet = "Nenhuma empresa configurada. Aceda ao Kubata Administrator → Gestão → Empresa.";
        try {
            var empresas = empresaRepository.findAll();
            if (!empresas.isEmpty()) {
                var e = empresas.get(0);
                empresaOk = e.getNif() != null && !e.getNif().isBlank();
                empresaDet = empresaOk
                        ? e.getNome() + " (NIF: " + e.getNif() + ")"
                        : e.getNome() + " encontrada, mas sem NIF fiscal preenchido.";
            }
        } catch (Exception ex) {
            empresaDet = "Não foi possível consultar empresas: " + ex.getMessage();
        }
        items.add(new CheckItem("Admin", "Empresa & NIF fiscal", empresaOk, true, empresaDet));

        // 2. Documento de Venda & Série Activa
        boolean serieOk = false;
        String serieDet = "Nenhuma série activa para Fatura-Recibo (FR). Configure em Tabelas > Séries / Administrator.";
        try {
            var serie = serieService.findPadrao(TipoDocumento.FATURA_RECIBO);
            if (serie.isPresent() && serie.get().isAtiva()) {
                serieOk = true;
                serieDet = "Série padrão activa: " + serie.get().getDesignacao() + " (" + serie.get().getAno() + ")";
            } else {
                var ativas = serieService.findAtivas();
                if (!ativas.isEmpty()) {
                    serieOk = true;
                    serieDet = ativas.size() + " série(s) activa(s) disponível(is).";
                }
            }
        } catch (Exception ex) {
            serieDet = "Erro ao verificar séries: " + ex.getMessage();
        }
        items.add(new CheckItem("Fiscal", "Documento de Venda & Série", serieOk, true, serieDet));

        // 3. Cliente Padrão (Consumidor Final)
        boolean clienteOk = false;
        String clienteDet = "Cliente 'Consumidor Final' não encontrado (será criado automaticamente na 1ª venda, ou configure no Assistente POS).";
        try {
            var consumidor = clienteService.findAll().stream()
                    .filter(c -> c.getNome() != null && c.getNome().toLowerCase().contains("consumidor final"))
                    .findFirst();
            if (consumidor.isPresent()) {
                clienteOk = true;
                clienteDet = consumidor.get().getNome() + " (NIF: " + consumidor.get().getNif() + ")";
            }
        } catch (Exception ex) {
            clienteDet = "Erro ao verificar cliente padrão: " + ex.getMessage();
        }
        items.add(new CheckItem("Vendas", "Cliente Padrão (Consumidor Final)", clienteOk, false, clienteDet));

        // 4. Armazém (Logística)
        boolean armazemOk = false;
        String armazemDet = "Nenhum armazém configurado. Configure um armazém de loja em Logística/Inventário.";
        try {
            var armazem = estoqueService.getArmazemPrincipal();
            if (armazem != null) {
                armazemOk = true;
                armazemDet = "Armazém principal: " + armazem.getNome();
            }
        } catch (Exception ex) {
            armazemDet = "Armazém principal não encontrado: " + ex.getMessage();
        }
        items.add(new CheckItem("Logística", "Armazém de Saída", armazemOk, true, armazemDet));

        // 5. Posto de Venda (postos_pdv)
        boolean postoOk = false;
        String postoDet = "Nenhum Posto PDV activo encontrado. Configure em Kubata Administrator → Gestão → Postos PDV.";
        try {
            List<PostoPdv> ativos = postoPdvService.findAtivos();
            if (!ativos.isEmpty()) {
                PostoPdv p = ativos.get(0);
                postoOk = true;
                postoDet = ativos.size() + " posto(s) activo(s) (ex.: " + p.getCodigo() + " — " + p.getNome()
                        + ", doc: " + (p.getTipoDocumento() != null ? p.getTipoDocumento() : "FR")
                        + ", moeda: " + (p.getMoeda() != null ? p.getMoeda() : "AOA") + ").";
            }
        } catch (Exception ex) {
            postoDet = "Erro ao verificar postos_pdv: " + ex.getMessage();
        }
        items.add(new CheckItem("POS", "Posto de Venda (postos_pdv)", postoOk, true, postoDet));

        // 6. Caixa / Tesouraria
        boolean caixaOk = false;
        String caixaDet = "Nenhum turno de caixa aberto no momento. Clique em 'Abertura' para iniciar com fundo de maneio.";
        try {
            var aberto = caixaService.findCaixaAberto();
            if (aberto.isPresent()) {
                caixaOk = true;
                caixaDet = "Turno de caixa ABERTO (ID " + aberto.get().getId() + ").";
            }
        } catch (Exception ex) {
            caixaDet = "Erro ao consultar tesouraria/caixa: " + ex.getMessage();
        }
        items.add(new CheckItem("Tesouraria", "Turno de Caixa / Fundo de Maneio", caixaOk, false, caixaDet));

        boolean pronto = items.stream().filter(CheckItem::obrigatorio).allMatch(CheckItem::ok);
        boolean avisos = items.stream().anyMatch(i -> !i.ok());
        return new ReadinessReport(pronto, avisos, items);
    }
}
