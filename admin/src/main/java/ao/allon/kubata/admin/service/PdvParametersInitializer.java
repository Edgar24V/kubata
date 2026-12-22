package ao.allon.kubata.admin.service;

import ao.allon.kubata.core.domain.ParametroSistema;
import ao.allon.kubata.core.repository.ParametroSistemaRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Garante de forma idempotente os parâmetros globais essenciais do PDV em
 * {@code adm_parametro_sistema} para operação em produção.
 */
@Service
public class PdvParametersInitializer {

    private static final Logger log = LoggerFactory.getLogger(PdvParametersInitializer.class);

    public record PdvParamDef(String chave, String valorPadrao, String tipo, String descricao) {}

    private static final List<PdvParamDef> DEFAULT_PARAMS = List.of(
            new PdvParamDef(
                    "PDV_FECHO_CEGO_TOLERANCIA",
                    "0.00",
                    "DECIMAL",
                    "Tolerância máxima (Kz) de diferença no fecho de caixa cego sem exigir justificativa."
            ),
            new PdvParamDef(
                    "PDV_PERMITIR_STOCK_NEGATIVO_GLOBAL",
                    "false",
                    "BOOLEAN",
                    "Política global de venda com stock negativo (usada quando o posto PDV não sobrepõe)."
            ),
            new PdvParamDef(
                    "PDV_INTEGRACAO_CONTABIL_TEMPO_REAL",
                    "true",
                    "BOOLEAN",
                    "Integração contabilística das vendas PDV em tempo real (true = INTEGRADO, false = RASCUNHO/lote diário)."
            ),
            new PdvParamDef(
                    "PDV_CONTINGENCIA_MODO_OFFLINE",
                    "false",
                    "BOOLEAN",
                    "Autoriza fila local em caso de perda de ligação à base de dados central (desactivado por defeito)."
            ),
            new PdvParamDef(
                    "PDV_DESCONTO_MAX_PADRAO",
                    "10.00",
                    "DECIMAL",
                    "Percentagem máxima de desconto permitida por defeito quando o posto PDV não define limite próprio."
            )
    );

    private final ParametroSistemaRepository parametroRepository;

    public PdvParametersInitializer(ParametroSistemaRepository parametroRepository) {
        this.parametroRepository = parametroRepository;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        try {
            int created = ensurePdvParameters();
            if (created > 0) {
                log.info("Parâmetros globais do PDV inicializados: {} criados.", created);
            }
        } catch (Exception ex) {
            log.warn("Não foi possível inicializar parâmetros PDV no arranque: {}", ex.getMessage());
        }
    }

    /**
     * Insere apenas os parâmetros em falta, preservando os valores já configurados.
     *
     * @return número de novos parâmetros criados
     */
    @Transactional
    public int ensurePdvParameters() {
        int created = 0;
        for (PdvParamDef def : DEFAULT_PARAMS) {
            if (parametroRepository.findByChaveAndEmpresaIdIsNull(def.chave()).isPresent()) {
                continue;
            }
            ParametroSistema p = ParametroSistema.builder()
                    .empresa(null)
                    .chave(def.chave())
                    .valor(def.valorPadrao())
                    .tipoValor(def.tipo())
                    .descricao(def.descricao())
                    .grupo("PDV")
                    .editavel(true)
                    .atualizadoEm(LocalDateTime.now())
                    .atualizadoPor("SYSTEM")
                    .build();
            parametroRepository.save(p);
            created++;
        }
        return created;
    }
}
