package ao.allon.kubata.core.license;

import ao.allon.kubata.core.domain.LicencaEdicao;
import ao.allon.kubata.core.domain.ModuloAtivo;
import ao.allon.kubata.core.domain.ModuloSistema;
import ao.allon.kubata.core.repository.LicencaEdicaoRepository;
import ao.allon.kubata.core.repository.ModuloAtivoRepository;
import ao.allon.kubata.core.repository.ModuloSistemaRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.PublicKey;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Gestão da edição ativa da instalação e da matriz de módulos licenciados.
 *
 * <p>Complementa o {@link ModuloLicencaService} (que é apenas de leitura, usado pelos
 * listeners) com as operações de escrita necessárias à ativação do produto:
 * definir a edição ativa ({@code adm_licenca}) e ligar/desligar módulos por edição
 * ({@code adm_modulos_ativos}).</p>
 */
@Service
public class LicencaEdicaoService {

    public static final String EDICAO_STARTER = "STARTER";
    public static final String EDICAO_POS = "POS";
    public static final String EDICAO_PROFESSIONAL = "PROFESSIONAL";
    public static final String EDICAO_POR_OMISSAO = "NAO_LICENCIADA";

    /** Nome comercial apresentável da edição (Starter / POS / Professional). */
    public static String nomeAmigavelEdicao(String edicao) {
        if (edicao == null || edicao.isBlank()) {
            return "Não licenciada";
        }
        return switch (edicao.trim().toUpperCase(Locale.ROOT)) {
            case EDICAO_STARTER -> "Kubata Starter";
            case EDICAO_POS -> "Kubata POS";
            case EDICAO_PROFESSIONAL -> "Kubata Professional";
            case EDICAO_POR_OMISSAO -> "Não licenciada";
            default -> "Kubata " + edicao.trim();
        };
    }

    private final LicencaEdicaoRepository licencaEdicaoRepository;
    private final ModuloAtivoRepository moduloAtivoRepository;
    private final String segredo;
    private final PublicKey chavePublica;

    @Autowired(required = false)
    private ModuloSistemaRepository moduloSistemaRepository;

    /** Permite injetar opcionalmente o repositório de {@code adm_modulo_sistema} (ex.: testes). */
    public void setModuloSistemaRepository(ModuloSistemaRepository moduloSistemaRepository) {
        this.moduloSistemaRepository = moduloSistemaRepository;
    }

    @Autowired(required = false)
    private Environment environment;

    /** Definição canónica dos módulos controlados pelas edições Kubata. */
    public record ModuloEdicaoDef(String codigo, String nome, String descricao, int ordem) {}

    public static final List<ModuloEdicaoDef> CATALOGO_MODULOS_EDICAO = List.of(
            new ModuloEdicaoDef("VENDAS", "Vendas & Faturação", "Gestão comercial, clientes, faturas e documentos de venda.", 1),
            new ModuloEdicaoDef("POS", "POS / Frente de Loja", "Terminal de venda rápida, caixa e operação de balcão.", 2),
            new ModuloEdicaoDef("STOCK", "Stock & Inventário", "Artigos, categorias, armazéns, lotes e movimentos de stock.", 3),
            new ModuloEdicaoDef("COMPRAS", "Compras & Fornecedores", "Encomendas, receções e faturas de fornecedores.", 4),
            new ModuloEdicaoDef("FINANCEIRO", "Financeiro & Tesouraria", "Contas a pagar/receber, tesouraria, bancos e caixa.", 5),
            new ModuloEdicaoDef("CONTABILIDADE", "Contabilidade Geral", "Plano de contas, diários, lançamentos e balancetes.", 6),
            new ModuloEdicaoDef("RH", "Recursos Humanos", "Colaboradores, assiduidade, férias e processamento salarial.", 7),
            new ModuloEdicaoDef("FISCAL", "Fiscal & AGT", "Obrigações fiscais, SAF-T, séries e integração AGT.", 8)
    );

    /** Módulos incluídos por omissão em cada edição do produto. */
    public static List<String> modulosPadraoDaEdicao(String edicao) {
        if (edicao == null || edicao.isBlank()) {
            return List.of();
        }
        return switch (edicao.trim().toUpperCase(Locale.ROOT)) {
            case EDICAO_STARTER -> List.of("VENDAS", "STOCK");
            case EDICAO_POS -> List.of("VENDAS", "POS", "STOCK");
            case EDICAO_PROFESSIONAL -> CATALOGO_MODULOS_EDICAO.stream().map(ModuloEdicaoDef::codigo).toList();
            default -> List.of();
        };
    }

    /** Normaliza aliases legados de códigos de módulo em {@code adm_modulo_sistema}. */
    public static String normalizarCodigoModulo(String codigo) {
        if (codigo == null) {
            return "";
        }
        String c = codigo.trim().toUpperCase(Locale.ROOT);
        return switch (c) {
            case "BILLING", "FATURACAO", "FATURAÇÃO" -> "VENDAS";
            case "HR", "RECURSOS_HUMANOS" -> "RH";
            case "INVENTARIO", "ESTOQUE" -> "STOCK";
            case "PDV" -> "POS";
            default -> c;
        };
    }

    /** Resumo do estado atual do licenciamento da instalação para UI/diagnóstico. */
    public record ResumoEstado(
            String edicao,
            String titular,
            LocalDate validade,
            Long diasRestantes,
            LicencaChaveV2.EstadoLicenca estado,
            String formato,
            String fingerprintLocal,
            boolean configurada
    ) {
    }

    public LicencaEdicaoService(LicencaEdicaoRepository licencaEdicaoRepository,
                                ModuloAtivoRepository moduloAtivoRepository,
                                String segredo) {
        this(licencaEdicaoRepository, moduloAtivoRepository, segredo, "");
    }

    @Autowired
    public LicencaEdicaoService(LicencaEdicaoRepository licencaEdicaoRepository,
                                ModuloAtivoRepository moduloAtivoRepository,
                                @Value("${kubata.licenca.secret:kubata-licenca-desenvolvimento}") String segredo,
                                @Value("${kubata.licenca.public-key:}") String chavePublicaBase64) {
        this.licencaEdicaoRepository = licencaEdicaoRepository;
        this.moduloAtivoRepository = moduloAtivoRepository;
        this.segredo = segredo;
        this.chavePublica = (chavePublicaBase64 == null || chavePublicaBase64.isBlank())
                ? null
                : LicencaChaveV2.carregarChavePublica(chavePublicaBase64);
    }

    @Transactional(readOnly = true)
    public Optional<LicencaEdicao> licencaAtiva() {
        return licencaEdicaoRepository.findFirstByAtivaTrueOrderByIdAsc();
    }

    /** Edição ativa da instalação; sem licença válida devolve {@link #EDICAO_POR_OMISSAO}. */
    @Transactional(readOnly = true)
    public String edicaoAtiva() {
        return licencaAtiva().map(LicencaEdicao::getEdicao).orElse(EDICAO_POR_OMISSAO);
    }

    @Transactional(readOnly = true)
    public boolean isEdicaoAtiva(String edicao) {
        return edicao != null && edicaoAtiva().equalsIgnoreCase(edicao.trim());
    }

    /** Fingerprint estável da máquina local para binding de licenças KB2. */
    public String fingerprintLocal() {
        return LicencaChaveV2.fingerprintMaquina();
    }

    /** Valida (sem aplicar) uma chave legada {@code KB1} ou {@code KB2}; devolve {@code null} se inválida/expirada. */
    public LicencaChave.Conteudo validarChave(String chave, LocalDate hoje) {
        LicencaChaveV2.ResultadoValidacao res = validarChaveDetalhada(chave, hoje);
        if (!res.valida() || res.payload() == null) {
            return null;
        }
        return new LicencaChave.Conteudo(res.payload().edicao(), res.payload().titular(), res.payload().validade());
    }

    /** Valida (sem aplicar) uma chave {@code KB2} (Ed25519) ou {@code KB1} (HMAC), com detalhe completo. */
    public LicencaChaveV2.ResultadoValidacao validarChaveDetalhada(String chave, LocalDate hoje) {
        return LicencaChaveV2.validarComFallback(chave, chavePublica, segredo, hoje, fingerprintLocal());
    }

    /**
     * Calcula um resumo do estado de licenciamento atual para dashboards e ecrãs de administração.
     */
    @Transactional(readOnly = true)
    public ResumoEstado resumoEstado(LocalDate hoje) {
        LocalDate referencia = hoje == null ? LocalDate.now() : hoje;
        Optional<LicencaEdicao> opt = licencaAtiva();
        if (opt.isEmpty()) {
            return new ResumoEstado(
                    EDICAO_POR_OMISSAO,
                    null,
                    null,
                    null,
                    LicencaChaveV2.EstadoLicenca.SEM_LICENCA,
                    "OMISSAO",
                    fingerprintLocal(),
                    false
            );
        }
        LicencaEdicao l = opt.get();
        String chave = l.getChaveLicenca();
        String formato = (chave == null || chave.isBlank()) ? "MANUAL"
                : (chave.trim().startsWith(LicencaChaveV2.PREFIXO + ".") ? LicencaChaveV2.PREFIXO
                : (chave.trim().startsWith(LicencaChave.PREFIXO + ".") ? LicencaChave.PREFIXO : "DESCONHECIDO"));

        Long dias = l.getValidade() == null ? null : ChronoUnit.DAYS.between(referencia, l.getValidade());
        LicencaChaveV2.EstadoLicenca estado;
        if (l.getValidade() != null && l.getValidade().isBefore(referencia)) {
            estado = LicencaChaveV2.EstadoLicenca.EXPIRADA;
        } else if (isProduction()
                && (chave == null || !chave.trim().startsWith(LicencaChaveV2.PREFIXO + "."))) {
            estado = LicencaChaveV2.EstadoLicenca.INVALIDA;
        } else if (dias != null && dias <= 30) {
            estado = LicencaChaveV2.EstadoLicenca.A_EXPIRAR;
        } else {
            estado = LicencaChaveV2.EstadoLicenca.VALIDA;
        }

        return new ResumoEstado(
                l.getEdicao(),
                l.getTitular(),
                l.getValidade(),
                dias,
                estado,
                formato,
                fingerprintLocal(),
                true
        );
    }

    /**
     * Define a edição ativa sem chave assinada (uso administrativo interno/local)
     * e sincroniza os módulos em {@code adm_modulo_sistema}.
     */
    @Transactional
    public LicencaEdicao definirEdicao(String edicao, String titular, String chave, LocalDate validade) {
        if (isProduction()) {
            throw new IllegalStateException(
                    "A edição não pode ser ativada manualmente em produção. Utilize uma licença KB2 assinada pelo fornecedor."
            );
        }
        LicencaEdicao salva = persistirEdicao(edicao, titular, chave, validade);
        garantirMatrizPadraoSeVazia(salva.getEdicao());
        sincronizarModulosSistemaComEdicaoAtiva();
        return salva;
    }

    private LicencaEdicao persistirEdicao(String edicao, String titular, String chave, LocalDate validade) {
        desativarLicencasAtivas();
        LicencaEdicao nova = new LicencaEdicao();
        nova.setEdicao(normalizarEdicao(edicao));
        nova.setTitular(titular);
        nova.setChaveLicenca(chave);
        nova.setValidade(validade);
        nova.setAtiva(true);
        return licencaEdicaoRepository.save(nova);
    }

    private boolean isProduction() {
        return environment != null
                && java.util.Arrays.stream(environment.getActiveProfiles()).anyMatch("prod"::equalsIgnoreCase);
    }

    /**
     * Valida a chave de licença assinada ({@code KB2} Ed25519 ou {@code KB1} HMAC)
     * e aplica a edição, titular, validade e (quando presentes) módulos nela contidos.
     *
     * @throws IllegalArgumentException se a chave for inválida, ilegível, expirada ou vinculada a outra máquina
     */
    @Transactional
    public LicencaEdicao ativarComChave(String chave, LocalDate hoje) {
        if (isProduction() && (chave == null || !chave.trim().startsWith(LicencaChaveV2.PREFIXO + "."))) {
            throw new IllegalArgumentException("Em produção só são aceites licenças KB2 assinadas com Ed25519.");
        }
        LicencaChaveV2.ResultadoValidacao res = validarChaveDetalhada(chave, hoje);
        if (!res.valida() || res.payload() == null) {
            throw new IllegalArgumentException(res.motivo());
        }
        LicencaChaveV2.LicencaPayload payload = res.payload();
        if (isProduction() && (payload.modulos() == null || payload.modulos().isEmpty())) {
            throw new IllegalArgumentException(
                    "A licença KB2 de produção deve declarar explicitamente os módulos autorizados."
            );
        }
        LicencaEdicao salva = persistirEdicao(
                payload.edicao(), payload.titular(), chave.trim(), payload.validade());

        if (!payload.modulos().isEmpty()) {
            List<ModuloAtivo> existentes = moduloAtivoRepository.findByEdicaoOrderByCodigoModuloAsc(salva.getEdicao());
            for (ModuloAtivo existente : existentes) {
                boolean licenciado = payload.modulos().contains(existente.getCodigoModulo().toUpperCase(Locale.ROOT));
                if (!Boolean.valueOf(licenciado).equals(existente.getAtivo())) {
                    existente.setAtivo(licenciado);
                    moduloAtivoRepository.save(existente);
                }
            }
            for (String codigo : payload.modulos()) {
                definirModuloAtivoSemSync(salva.getEdicao(), codigo, true);
            }
        } else {
            garantirMatrizPadraoSeVazia(salva.getEdicao());
        }
        sincronizarModulosSistemaComEdicaoAtiva();
        return salva;
    }

    /**
     * Lê um ficheiro {@code .lic} em UTF-8 e ativa a licença contida nele.
     */
    @Transactional
    public LicencaEdicao ativarDeFicheiro(Path ficheiro, LocalDate hoje) {
        if (ficheiro == null || !Files.isRegularFile(ficheiro)) {
            throw new IllegalArgumentException("Ficheiro de licença não encontrado.");
        }
        try {
            String conteudo = Files.readString(ficheiro, StandardCharsets.UTF_8).trim();
            return ativarComChave(conteudo, hoje);
        } catch (IOException e) {
            throw new IllegalArgumentException("Não foi possível ler o ficheiro de licença: " + e.getMessage(), e);
        }
    }

    @Transactional(readOnly = true)
    public List<ModuloAtivo> modulosDaEdicao(String edicao) {
        if (edicao == null || edicao.isBlank()
                || EDICAO_POR_OMISSAO.equalsIgnoreCase(edicao.trim())) {
            return List.of();
        }
        return moduloAtivoRepository.findByEdicaoOrderByCodigoModuloAsc(normalizarEdicao(edicao));
    }

    /** Liga/desliga um módulo para uma edição (cria o registo se não existir) e sincroniza {@code adm_modulo_sistema}. */
    @Transactional
    public void definirModuloAtivo(String edicao, String codigoModulo, boolean ativo) {
        String edicaoNormalizada = normalizarEdicao(edicao);
        definirModuloAtivoSemSync(edicaoNormalizada, codigoModulo, ativo);
        if (isEdicaoAtiva(edicaoNormalizada)) {
            sincronizarModulosSistemaComEdicaoAtiva();
        }
    }

    private void definirModuloAtivoSemSync(String edicaoNormalizada, String codigoModulo, boolean ativo) {
        String codigo = codigoModulo == null ? "" : codigoModulo.trim().toUpperCase(Locale.ROOT);
        if (isProduction() && ativo) {
            exigirModuloIncluidoNaLicencaAssinada(edicaoNormalizada, codigo);
        }
        ModuloAtivo flag = moduloAtivoRepository
                .findByEdicaoAndCodigoModuloIgnoreCase(edicaoNormalizada, codigo)
                .orElseGet(() -> new ModuloAtivo(edicaoNormalizada, codigo, ativo));
        flag.setAtivo(ativo);
        moduloAtivoRepository.save(flag);
    }

    /**
     * Devolve o mapa {@code codigoModulo -> ativo} para a edição indicada,
     * preenchendo com os padrões da edição caso ainda não existam registos em {@code adm_modulos_ativos}.
     */
    @Transactional(readOnly = true)
    public Map<String, Boolean> mapaModulosDaEdicao(String edicao) {
        Map<String, Boolean> mapa = new LinkedHashMap<>();
        if (edicao == null || edicao.isBlank() || EDICAO_POR_OMISSAO.equalsIgnoreCase(edicao.trim())) {
            for (ModuloEdicaoDef def : CATALOGO_MODULOS_EDICAO) {
                mapa.put(def.codigo(), false);
            }
            return mapa;
        }
        String edicaoNorm = normalizarEdicao(edicao);
        List<ModuloAtivo> flags = moduloAtivoRepository.findByEdicaoOrderByCodigoModuloAsc(edicaoNorm);
        Set<String> padroes = new LinkedHashSet<>(modulosPadraoDaEdicao(edicaoNorm));
        for (ModuloEdicaoDef def : CATALOGO_MODULOS_EDICAO) {
            mapa.put(def.codigo(), flags.isEmpty() && padroes.contains(def.codigo()));
        }
        for (ModuloAtivo flag : flags) {
            if (flag.getCodigoModulo() != null) {
                mapa.put(flag.getCodigoModulo().trim().toUpperCase(Locale.ROOT), Boolean.TRUE.equals(flag.getAtivo()));
            }
        }
        return mapa;
    }

    /**
     * Sincroniza a tabela {@code adm_modulo_sistema} com a edição/licença activa:
     * ativa os módulos incluídos na licença (gravando chave resumida e validade)
     * e desactiva os restantes módulos controlados por edição.
     *
     * @return número de registos de {@code adm_modulo_sistema} criados ou actualizados
     */
    @Transactional
    public int sincronizarModulosSistemaComEdicaoAtiva() {
        if (moduloSistemaRepository == null) {
            return 0;
        }

        Optional<LicencaEdicao> licencaOpt = licencaAtiva();
        String edicao = licencaOpt.map(LicencaEdicao::getEdicao).orElse(EDICAO_POR_OMISSAO);
        Map<String, Boolean> modulosEdicao = mapaModulosDaEdicao(edicao);
        boolean temLicenca = licencaOpt.isPresent();
        String chaveResumo = licencaOpt.map(l -> resumirChaveParaModulo(l.getChaveLicenca(), l.getEdicao())).orElse(null);
        LocalDateTime validadeModulo = licencaOpt
                .map(LicencaEdicao::getValidade)
                .map(d -> d.atTime(23, 59, 59))
                .orElse(null);

        int alterados = 0;
        Set<String> codigosCanonicos = new LinkedHashSet<>();

        for (ModuloEdicaoDef def : CATALOGO_MODULOS_EDICAO) {
            codigosCanonicos.add(def.codigo());
            boolean ativo = temLicenca && Boolean.TRUE.equals(modulosEdicao.get(def.codigo()));

            ModuloSistema ms = moduloSistemaRepository.findByCodigoIgnoreCase(def.codigo())
                    .orElseGet(() -> ModuloSistema.builder()
                            .codigo(def.codigo())
                            .nome(def.nome())
                            .descricao(def.descricao())
                            .versao("1.0.0")
                            .ordemMenu(def.ordem())
                            .obrigatorio(def.codigo().equals("VENDAS"))
                            .build());

            if (aplicarEstadoLicencaNoModulo(ms, ativo, chaveResumo, validadeModulo)) {
                moduloSistemaRepository.save(ms);
                alterados++;
            }
        }

        // Actualiza também eventuais aliases legados já existentes em adm_modulo_sistema
        for (ModuloSistema existente : moduloSistemaRepository.findAll()) {
            String raw = existente.getCodigo() == null ? "" : existente.getCodigo().trim().toUpperCase(Locale.ROOT);
            String canonico = normalizarCodigoModulo(raw);
            if (!raw.equals(canonico) && codigosCanonicos.contains(canonico)) {
                boolean ativo = temLicenca && Boolean.TRUE.equals(modulosEdicao.get(canonico));
                if (aplicarEstadoLicencaNoModulo(existente, ativo, chaveResumo, validadeModulo)) {
                    moduloSistemaRepository.save(existente);
                    alterados++;
                }
            }
        }

        return alterados;
    }

    private void garantirMatrizPadraoSeVazia(String edicao) {
        String edicaoNorm = normalizarEdicao(edicao);
        List<ModuloAtivo> existentes = moduloAtivoRepository.findByEdicaoOrderByCodigoModuloAsc(edicaoNorm);
        if (!existentes.isEmpty()) {
            return;
        }
        Set<String> padroes = new LinkedHashSet<>(modulosPadraoDaEdicao(edicaoNorm));
        for (ModuloEdicaoDef def : CATALOGO_MODULOS_EDICAO) {
            moduloAtivoRepository.save(new ModuloAtivo(edicaoNorm, def.codigo(), padroes.contains(def.codigo())));
        }
    }

    private boolean aplicarEstadoLicencaNoModulo(ModuloSistema ms,
                                                 boolean ativo,
                                                 String chaveResumo,
                                                 LocalDateTime validadeModulo) {
        ModuloSistema.EstadoModulo novoEstado = ativo
                ? ModuloSistema.EstadoModulo.ACTIVO
                : ModuloSistema.EstadoModulo.INACTIVO;
        String novaChave = ativo ? chaveResumo : null;
        LocalDateTime novaValidade = ativo ? validadeModulo : null;

        boolean mudou = ms.getId() == null
                || ms.getEstado() != novoEstado
                || !java.util.Objects.equals(ms.getLicencaChave(), novaChave)
                || !java.util.Objects.equals(ms.getLicencaValidade(), novaValidade);

        ms.setEstado(novoEstado);
        ms.setLicencaChave(novaChave);
        ms.setLicencaValidade(novaValidade);
        if (ativo) {
            ms.setDesactivadoEm(null);
            if (ms.getInstaladoEm() == null) {
                ms.setInstaladoEm(LocalDateTime.now());
            }
        } else if (mudou) {
            ms.setDesactivadoEm(LocalDateTime.now());
        }
        return mudou;
    }

    private String resumirChaveParaModulo(String chave, String edicao) {
        if (chave == null || chave.isBlank()) {
            return "EDICAO:" + (edicao == null ? EDICAO_POR_OMISSAO : edicao.trim().toUpperCase(Locale.ROOT));
        }
        String limpa = chave.trim();
        if (limpa.length() <= 200) {
            return limpa;
        }
        return limpa.substring(0, 48) + "..." + limpa.substring(limpa.length() - 24);
    }

    private void exigirModuloIncluidoNaLicencaAssinada(String edicao, String codigoModulo) {
        LicencaEdicao licenca = licencaEdicaoRepository.findFirstByAtivaTrueOrderByIdAsc()
                .orElseThrow(() -> new IllegalStateException("Não existe licença ativa para autorizar módulos."));
        String chave = licenca.getChaveLicenca();
        if (!edicao.equalsIgnoreCase(licenca.getEdicao())
                || chave == null || !chave.trim().startsWith(LicencaChaveV2.PREFIXO + ".")) {
            throw new IllegalStateException("Apenas módulos declarados numa licença KB2 da edição ativa podem ser ativados.");
        }
        LicencaChaveV2.ResultadoValidacao resultado = validarChaveDetalhada(chave, LocalDate.now());
        if (!resultado.valida() || resultado.payload() == null
                || !resultado.payload().modulos().contains(codigoModulo)) {
            throw new IllegalStateException("O módulo " + codigoModulo + " não está incluído na licença KB2 ativa.");
        }
    }

    private void desativarLicencasAtivas() {
        for (LicencaEdicao existente : licencaEdicaoRepository.findAll()) {
            if (Boolean.TRUE.equals(existente.getAtiva())) {
                existente.setAtiva(false);
                licencaEdicaoRepository.save(existente);
            }
        }
    }

    private String normalizarEdicao(String edicao) {
        String valor = edicao == null ? "" : edicao.trim().toUpperCase(Locale.ROOT);
        if (valor.isBlank()) {
            throw new IllegalArgumentException("A edição da licença é obrigatória.");
        }
        if (!List.of(EDICAO_STARTER, EDICAO_POS, EDICAO_PROFESSIONAL).contains(valor)) {
            throw new IllegalArgumentException("Edição Kubata desconhecida: " + valor);
        }
        return valor;
    }
}
