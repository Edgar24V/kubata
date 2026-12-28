package ao.allon.kubata.licenca;

import ao.allon.kubata.core.license.LicencaChaveV2;
import ao.allon.kubata.core.license.LicencaEdicaoService;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.KeyPair;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Interface visual exclusiva do fornecedor (**Kubata Licença**) com o mesmo
 * sistema de design, paleta verde e componentes do Kubata Administrator
 * ({@code kubata-licenses-*}, {@code kubata-license-wizard-*}, {@code button-primary},
 * {@code button-outlined} e {@code kubata-license-badge-*}).
 *
 * <p><b>Segurança:</b> este módulo nunca deve ser distribuído no instalador do cliente.</p>
 */
public class GeradorLicencasView extends VBox {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final List<String> TODOS_MODULOS = List.of(
            "VENDAS", "POS", "STOCK", "COMPRAS", "FINANCEIRO", "CONTABILIDADE", "RH", "FISCAL"
    );

    private final TextArea privateKeyArea = new TextArea();
    private final TextArea publicKeyArea = new TextArea();
    private final TextArea verifyPublicKeyArea = new TextArea();

    private final Label kpiChavesValue = new Label("Não geradas");
    private final Label kpiEdicaoValue = new Label(LicencaEdicaoService.EDICAO_POS);
    private final Label kpiModulosValue = new Label("3");
    private final Label kpiMaquinaValue = new Label(shortFingerprint(LicencaChaveV2.fingerprintMaquina()));

    private final Label statusLabel = new Label("Pronto · Comece no separador \"1 · Chaves Ed25519\" ou carregue uma chave existente.");
    private final Label statusBadge = new Label("PRONTO");

    private final List<Button> stepButtons = new ArrayList<>();
    private final List<Node> stepPages = new ArrayList<>();
    private final StackPane contentHost = new StackPane();

    public GeradorLicencasView(String publicKeyInicial) {
        setSpacing(0);
        setPadding(Insets.EMPTY);
        getStyleClass().add("kubata-licenses-page");

        if (publicKeyInicial != null && !publicKeyInicial.isBlank()) {
            publicKeyArea.setText(publicKeyInicial.trim());
            verifyPublicKeyArea.setText(publicKeyInicial.trim());
            kpiChavesValue.setText("Pública");
        }

        VBox header = buildHeader();
        HBox stepperBar = buildStepperBar();

        Node pageChaves = scroll(buildChavesTab());
        Node pageGerar = scroll(buildGerarTab());
        Node pageVerificar = scroll(buildVerificarTab());
        stepPages.addAll(List.of(pageChaves, pageGerar, pageVerificar));
        contentHost.getChildren().addAll(pageChaves, pageGerar, pageVerificar);
        contentHost.setPadding(new Insets(14, 18, 14, 18));
        VBox.setVgrow(contentHost, Priority.ALWAYS);

        selectStep(0);

        getChildren().addAll(header, stepperBar, contentHost, buildStatusBar());
    }

    private VBox buildHeader() {
        VBox header = new VBox(11);
        header.setPadding(new Insets(18, 22, 14, 22));
        header.getStyleClass().add("kubata-licenses-header");

        HBox titleLine = new HBox(12);
        titleLine.setAlignment(Pos.CENTER_LEFT);

        javafx.scene.image.ImageView logoView = ao.allon.kubata.core.ui.util.KubataBrand.createLogoView(40);
        Label icon = logoView.getImage() != null
                ? new Label("", logoView)
                : new Label("", icon(Feather.SHIELD, 24));
        if (logoView.getImage() == null) {
            icon.getStyleClass().add("kubata-licenses-title-icon");
        }

        VBox titleBox = new VBox(2);
        Label title = new Label("Kubata Licença");
        title.getStyleClass().add("kubata-licenses-title");

        Label subtitle = new Label(
                "Central do fornecedor para gerar chaves Ed25519 e emitir/verificar ficheiros .lic (KB2) de todo o ecossistema Kubata."
        );
        subtitle.getStyleClass().add("kubata-licenses-subtitle");
        subtitle.setWrapText(true);
        titleBox.getChildren().addAll(title, subtitle);

        Pane spacer = new Pane();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Label formatMeta = new Label("Formato: KB2 · Ed25519");
        formatMeta.getStyleClass().add("kubata-licenses-header-meta");

        Label internalBadge = badge("USO INTERNO", "kubata-license-badge-danger");

        titleLine.getChildren().addAll(icon, titleBox, spacer, formatMeta, internalBadge);

        HBox kpis = new HBox(10,
                kpi("CHAVES ED25519", Feather.KEY, kpiChavesValue),
                kpi("EDIÇÃO ACTIVA", Feather.PACKAGE, kpiEdicaoValue),
                kpi("MÓDULOS INCLUÍDOS", Feather.LAYERS, kpiModulosValue),
                kpi("FINGERPRINT LOCAL", Feather.CPU, kpiMaquinaValue)
        );

        header.getChildren().addAll(titleLine, kpis);
        return header;
    }

    private VBox kpi(String title, Feather feather, Label value) {
        VBox card = new VBox(2);
        card.getStyleClass().add("kubata-licenses-kpi");
        card.setPadding(new Insets(10, 14, 10, 14));
        card.setMinWidth(175);
        HBox.setHgrow(card, Priority.ALWAYS);

        HBox line = new HBox(7);
        line.setAlignment(Pos.CENTER_LEFT);

        Label i = new Label("", icon(feather, 14));
        i.getStyleClass().add("kubata-licenses-kpi-icon");

        Label t = new Label(title);
        t.getStyleClass().add("kubata-licenses-kpi-title");

        line.getChildren().addAll(i, t);
        value.getStyleClass().add("kubata-licenses-kpi-value");

        card.getChildren().addAll(line, value);
        return card;
    }

    private HBox buildStepperBar() {
        HBox bar = new HBox(8);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(9, 18, 9, 18));
        bar.getStyleClass().add("kubata-licenses-filter-bar");

        String[] labels = {
                "1 · Chaves Ed25519",
                "2 · Emitir Licença KB2",
                "3 · Verificar Licença"
        };

        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            Button step = new Button(labels[i]);
            step.getStyleClass().add("kubata-license-wizard-step");
            step.setOnAction(e -> selectStep(index));
            stepButtons.add(step);
            bar.getChildren().add(step);
        }

        Pane spacer = new Pane();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Label hint = new Label("Nunca inclua este módulo no instalador do cliente");
        hint.getStyleClass().add("kubata-licenses-filter-hint");
        bar.getChildren().addAll(spacer, hint);

        return bar;
    }

    private void selectStep(int index) {
        for (int i = 0; i < stepPages.size(); i++) {
            boolean active = (i == index);
            stepPages.get(i).setVisible(active);
            stepPages.get(i).setManaged(active);

            Button btn = stepButtons.get(i);
            btn.getStyleClass().remove("kubata-license-wizard-step-active");
            if (active) {
                btn.getStyleClass().add("kubata-license-wizard-step-active");
            }
        }
    }

    private VBox buildChavesTab() {
        VBox page = new VBox(12);
        page.getStyleClass().add("kubata-license-wizard-page");
        page.setPadding(new Insets(16));

        VBox introCard = new VBox(6);
        introCard.getStyleClass().add("kubata-licenses-info-card");
        Label introTitle = new Label("Gestão de Chaves Assimétricas (Ed25519)");
        introTitle.getStyleClass().add("kubata-licenses-section-title");
        Label introText = new Label(
                "Gere o par de chaves uma única vez. A Chave Privada fica apenas consigo para emitir licenças. "
                        + "A Chave Pública deve ser configurada nas aplicações do cliente via KUBATA_LICENCA_PUBLIC_KEY."
        );
        introText.setWrapText(true);
        introText.getStyleClass().add("kubata-licenses-policy-text");
        introCard.getChildren().addAll(introTitle, introText);

        Button btnGerar = new Button("Gerar novo par de chaves", icon(Feather.KEY, 13));
        btnGerar.getStyleClass().add("button-primary");
        btnGerar.setOnAction(e -> {
            KeyPair par = LicencaChaveV2.gerarParDeChaves();
            privateKeyArea.setText(LicencaChaveV2.codificarChavePrivada(par.getPrivate()));
            publicKeyArea.setText(LicencaChaveV2.codificarChavePublica(par.getPublic()));
            kpiChavesValue.setText("Completa");
            setStatus("Novo par de chaves Ed25519 gerado. Guarde a chave privada em local seguro!", "GERADAS", "kubata-license-badge-success");
        });

        Button btnIrEmitir = new Button("Avançar para Emissão", icon(Feather.ARROW_RIGHT, 13));
        btnIrEmitir.getStyleClass().add("button-outlined");
        btnIrEmitir.setOnAction(e -> selectStep(1));

        // Secção Chave Privada
        VBox privSection = wizardSection(
                "Chave Privada (SECRETA — apenas fornecedor)",
                "Usada exclusivamente para assinar ficheiros .lic e chaves KB2. Nunca partilhe nem coloque no repositório."
        );
        privateKeyArea.setPromptText("Chave privada Ed25519 (Base64URL)...");
        privateKeyArea.setWrapText(true);
        privateKeyArea.setPrefRowCount(3);
        privateKeyArea.textProperty().addListener((obs, old, val) -> updateChavesKpi());

        Button btnCopiarPriv = outlinedButton("Copiar privada", Feather.COPY);
        btnCopiarPriv.setOnAction(e -> copiarTexto(privateKeyArea.getText(), "Chave privada copiada."));
        Button btnGuardarPriv = outlinedButton("Guardar .priv", Feather.SAVE);
        btnGuardarPriv.setOnAction(e -> guardarFicheiro(privateKeyArea.getText(), "kubata.priv", "Chave privada (*.priv)", "*.priv"));
        Button btnCarregarPriv = outlinedButton("Carregar .priv", Feather.UPLOAD);
        btnCarregarPriv.setOnAction(e -> carregarFicheiro(privateKeyArea, "Chave privada (*.priv)", "*.priv", "Chave privada carregada."));
        privSection.getChildren().addAll(privateKeyArea, new HBox(8, btnCopiarPriv, btnGuardarPriv, btnCarregarPriv));

        // Secção Chave Pública
        VBox pubSection = wizardSection(
                "Chave Pública (configurar nas apps do cliente)",
                "Defina esta chave em KUBATA_LICENCA_PUBLIC_KEY no Administrator, Faturação e PDV."
        );
        publicKeyArea.setPromptText("Chave pública Ed25519 (Base64URL)...");
        publicKeyArea.setWrapText(true);
        publicKeyArea.setPrefRowCount(3);
        publicKeyArea.textProperty().addListener((obs, old, val) -> {
            verifyPublicKeyArea.setText(val);
            updateChavesKpi();
        });

        Button btnCopiarPub = outlinedButton("Copiar pública", Feather.COPY);
        btnCopiarPub.setOnAction(e -> copiarTexto(publicKeyArea.getText(), "Chave pública copiada."));
        Button btnGuardarPub = outlinedButton("Guardar .pub", Feather.SAVE);
        btnGuardarPub.setOnAction(e -> guardarFicheiro(publicKeyArea.getText(), "kubata.pub", "Chave pública (*.pub)", "*.pub"));
        Button btnCopiarEnv = outlinedButton("Copiar PowerShell (sessão)", Feather.TERMINAL);
        btnCopiarEnv.setOnAction(e -> {
            String pub = publicKeyArea.getText() == null ? "" : publicKeyArea.getText().trim();
            if (pub.isBlank()) {
                setStatus("Gere ou cole uma chave pública primeiro.", "ATENÇÃO", "kubata-license-badge-warning");
                return;
            }
            copiarTexto("$env:KUBATA_LICENCA_PUBLIC_KEY=\"" + pub + "\"",
                    "Comando PowerShell (apenas sessão actual) copiado.");
        });
        Button btnCopiarEnvPerm = new Button("Copiar PowerShell (permanente)", icon(Feather.TERMINAL, 12));
        btnCopiarEnvPerm.getStyleClass().add("button-primary");
        btnCopiarEnvPerm.setOnAction(e -> {
            String pub = publicKeyArea.getText() == null ? "" : publicKeyArea.getText().trim();
            if (pub.isBlank()) {
                setStatus("Gere ou cole uma chave pública primeiro.", "ATENÇÃO", "kubata-license-badge-warning");
                return;
            }
            copiarTexto(
                    "[Environment]::SetEnvironmentVariable(\"KUBATA_LICENCA_PUBLIC_KEY\", \"" + pub + "\", \"User\")",
                    "Comando PowerShell permanente copiado! Feche e reabra o IDE/terminal após executar.");
        });
        Button btnCopiarEnvCheck = outlinedButton("Copiar verificação", Feather.CHECK_SQUARE);
        btnCopiarEnvCheck.setOnAction(e -> copiarTexto(
                "[Environment]::GetEnvironmentVariable(\"KUBATA_LICENCA_PUBLIC_KEY\", \"User\")",
                "Comando de verificação copiado para a área de transferência."));
        pubSection.getChildren().addAll(
                publicKeyArea,
                new FlowPane(8, 8, btnCopiarPub, btnGuardarPub, btnCopiarEnvPerm, btnCopiarEnv, btnCopiarEnvCheck)
        );

        HBox footer = new HBox(8, btnGerar, new Pane(), btnIrEmitir);
        HBox.setHgrow(footer.getChildren().get(1), Priority.ALWAYS);
        footer.getStyleClass().add("kubata-license-wizard-footer");
        footer.setAlignment(Pos.CENTER_LEFT);

        page.getChildren().addAll(introCard, privSection, pubSection, footer);
        return page;
    }

    private VBox buildGerarTab() {
        VBox page = new VBox(12);
        page.getStyleClass().add("kubata-license-wizard-page");
        page.setPadding(new Insets(16));

        VBox dadosSection = wizardSection(
                "Dados da licença",
                "Defina a edição, titular, validade, limites comerciais e (opcionalmente) o fingerprint da máquina do cliente."
        );

        ComboBox<String> edicaoBox = new ComboBox<>(FXCollections.observableArrayList(
                LicencaEdicaoService.EDICAO_STARTER,
                LicencaEdicaoService.EDICAO_POS,
                LicencaEdicaoService.EDICAO_PROFESSIONAL
        ));
        edicaoBox.setValue(LicencaEdicaoService.EDICAO_POS);
        edicaoBox.setMaxWidth(Double.MAX_VALUE);

        TextField titularField = new TextField();
        titularField.setPromptText("Ex.: Supermercado Luanda, Lda");

        TextField nifField = new TextField();
        nifField.setPromptText("Ex.: 5000123456 (opcional)");

        CheckBox perpetuaCheck = new CheckBox("Licença perpétua (sem expiração)");
        DatePicker validadePicker = new DatePicker(LocalDate.now().plusYears(1));
        validadePicker.setPrefWidth(190);
        perpetuaCheck.selectedProperty().addListener((obs, old, sel) -> validadePicker.setDisable(sel));

        Spinner<Integer> empresasSpinner = new Spinner<>(0, 9999, 1);
        empresasSpinner.setEditable(true);
        empresasSpinner.setPrefWidth(115);
        CheckBox empresasIlimCheck = new CheckBox("Ilimitadas");
        empresasIlimCheck.selectedProperty().addListener((obs, old, sel) -> empresasSpinner.setDisable(sel));

        Spinner<Integer> usersSpinner = new Spinner<>(0, 9999, 5);
        usersSpinner.setEditable(true);
        usersSpinner.setPrefWidth(115);
        CheckBox usersIlimCheck = new CheckBox("Ilimitados");
        usersIlimCheck.selectedProperty().addListener((obs, old, sel) -> usersSpinner.setDisable(sel));

        TextField fpField = new TextField();
        fpField.setPromptText("XXXX-XXXX-XXXX-XXXX (vazio = qualquer máquina)");
        HBox.setHgrow(fpField, Priority.ALWAYS);
        Button btnFpLocal = outlinedButton("Usar desta máquina", Feather.CPU);
        btnFpLocal.setOnAction(e -> {
            fpField.setText(LicencaChaveV2.fingerprintMaquina());
            setStatus("Fingerprint desta máquina preenchido.", "INFO", "kubata-license-badge-neutral");
        });
        HBox fpRow = new HBox(8, fpField, btnFpLocal);
        fpRow.setAlignment(Pos.CENTER_LEFT);

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(9);
        ColumnConstraints c1 = new ColumnConstraints();
        c1.setPrefWidth(145);
        ColumnConstraints c2 = new ColumnConstraints();
        c2.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().addAll(c1, c2);

        grid.add(fieldLabel("Edição *"), 0, 0);
        grid.add(edicaoBox, 1, 0);
        grid.add(fieldLabel("Titular *"), 0, 1);
        grid.add(titularField, 1, 1);
        grid.add(fieldLabel("NIF"), 0, 2);
        grid.add(nifField, 1, 2);
        grid.add(fieldLabel("Validade"), 0, 3);
        grid.add(new HBox(10, validadePicker, perpetuaCheck), 1, 3);
        grid.add(fieldLabel("Máx. empresas"), 0, 4);
        grid.add(new HBox(10, empresasSpinner, empresasIlimCheck), 1, 4);
        grid.add(fieldLabel("Máx. utilizadores"), 0, 5);
        grid.add(new HBox(10, usersSpinner, usersIlimCheck), 1, 5);
        grid.add(fieldLabel("Fingerprint"), 0, 6);
        grid.add(fpRow, 1, 6);

        dadosSection.getChildren().add(grid);

        // Secção Módulos
        VBox modulosSection = wizardSection(
                "Módulos incluídos na licença",
                "Pré-seleccionados automaticamente consoante a edição escolhida; pode personalizar antes de emitir."
        );
        FlowPane modulosPane = new FlowPane(16, 10);
        List<CheckBox> moduloChecks = new ArrayList<>();
        for (String codigo : TODOS_MODULOS) {
            CheckBox cb = new CheckBox(codigo);
            cb.setUserData(codigo);
            cb.selectedProperty().addListener((obs, old, val) -> updateModulosKpi(moduloChecks));
            moduloChecks.add(cb);
            modulosPane.getChildren().add(cb);
        }
        Runnable aplicarMatrizPorEdicao = () -> {
            String ed = edicaoBox.getValue();
            kpiEdicaoValue.setText(ed);
            for (CheckBox cb : moduloChecks) {
                String cod = (String) cb.getUserData();
                boolean ativo = switch (ed) {
                    case LicencaEdicaoService.EDICAO_STARTER -> cod.equals("VENDAS") || cod.equals("STOCK");
                    case LicencaEdicaoService.EDICAO_POS -> cod.equals("VENDAS") || cod.equals("POS") || cod.equals("STOCK");
                    default -> true;
                };
                cb.setSelected(ativo);
            }
            updateModulosKpi(moduloChecks);
        };
        aplicarMatrizPorEdicao.run();
        edicaoBox.valueProperty().addListener((obs, old, val) -> aplicarMatrizPorEdicao.run());
        modulosSection.getChildren().add(modulosPane);

        // Secção Saída
        VBox outSection = wizardSection(
                "Chave gerada (KB2 · Ed25519)",
                "Copie o texto ou guarde como ficheiro .lic para entregar ao cliente."
        );
        TextArea resultadoArea = new TextArea();
        resultadoArea.setPromptText("A chave KB2 assinada aparecerá aqui...");
        resultadoArea.setEditable(false);
        resultadoArea.setWrapText(true);
        resultadoArea.setPrefRowCount(4);

        Button btnEmitir = new Button("Emitir Licença KB2", icon(Feather.CHECK_CIRCLE, 13));
        btnEmitir.getStyleClass().add("button-primary");
        btnEmitir.setOnAction(e -> {
            String privB64 = privateKeyArea.getText() == null ? "" : privateKeyArea.getText().trim();
            if (privB64.isBlank()) {
                setStatus("Defina ou gere uma Chave Privada no separador \"1 · Chaves Ed25519\".", "ERRO", "kubata-license-badge-danger");
                return;
            }
            String titular = titularField.getText() == null ? "" : titularField.getText().trim();
            if (titular.isBlank()) {
                setStatus("Indique o nome do Titular da licença.", "ATENÇÃO", "kubata-license-badge-warning");
                return;
            }
            LocalDate validade = perpetuaCheck.isSelected() ? null : validadePicker.getValue();
            if (!perpetuaCheck.isSelected() && validade == null) {
                setStatus("Escolha uma data de validade ou marque \"Licença perpétua\".", "ATENÇÃO", "kubata-license-badge-warning");
                return;
            }
            try {
                PrivateKey privateKey = LicencaChaveV2.carregarChavePrivada(privB64);
                List<String> modulos = new ArrayList<>();
                for (CheckBox cb : moduloChecks) {
                    if (cb.isSelected()) modulos.add((String) cb.getUserData());
                }
                Integer limEmp = empresasIlimCheck.isSelected() ? null : empresasSpinner.getValue();
                Integer limUsr = usersIlimCheck.isSelected() ? null : usersSpinner.getValue();
                String fp = fpField.getText() == null || fpField.getText().isBlank() ? null : fpField.getText().trim();

                LicencaChaveV2.LicencaPayload payload = new LicencaChaveV2.LicencaPayload(
                        null,
                        edicaoBox.getValue(),
                        titular,
                        nifField.getText(),
                        validade == null ? LicencaChaveV2.TIPO_PERPETUA : LicencaChaveV2.TIPO_SUBSCRICAO,
                        LocalDate.now(),
                        validade,
                        modulos,
                        limEmp,
                        limUsr,
                        fp
                );
                resultadoArea.setText(LicencaChaveV2.gerar(payload, privateKey));
                setStatus("Licença KB2 emitida para \"" + titular + "\" (" + payload.edicao() + ").", "VÁLIDA", "kubata-license-badge-success");
            } catch (Exception ex) {
                setStatus("Erro ao emitir licença: " + ex.getMessage(), "ERRO", "kubata-license-badge-danger");
            }
        });

        Button btnCopiarChave = outlinedButton("Copiar chave", Feather.COPY);
        btnCopiarChave.setOnAction(e -> copiarTexto(resultadoArea.getText(), "Chave KB2 copiada."));

        Button btnGuardarLic = outlinedButton("Guardar ficheiro .lic", Feather.SAVE);
        btnGuardarLic.setOnAction(e -> {
            String slug = titularField.getText() == null ? "cliente"
                    : titularField.getText().trim().toLowerCase().replaceAll("[^a-z0-9]+", "_");
            if (slug.isBlank()) slug = "cliente";
            guardarFicheiro(resultadoArea.getText(), slug + ".lic", "Ficheiro de licença (*.lic)", "*.lic");
        });

        outSection.getChildren().addAll(resultadoArea, new HBox(8, btnEmitir, btnCopiarChave, btnGuardarLic));

        page.getChildren().addAll(dadosSection, modulosSection, outSection);
        return page;
    }

    private VBox buildVerificarTab() {
        VBox page = new VBox(12);
        page.getStyleClass().add("kubata-license-wizard-page");
        page.setPadding(new Insets(16));

        VBox inputSection = wizardSection(
                "Entrada para verificação",
                "Valide uma chave KB2 ou ficheiro .lic usando a chave pública Ed25519."
        );

        verifyPublicKeyArea.setPromptText("Chave pública Ed25519 (preenchida automaticamente do separador 1 ou cole aqui)...");
        verifyPublicKeyArea.setWrapText(true);
        verifyPublicKeyArea.setPrefRowCount(3);

        TextArea chaveArea = new TextArea();
        chaveArea.setPromptText("Cole a chave KB2... ou carregue um ficheiro .lic...");
        chaveArea.setWrapText(true);
        chaveArea.setPrefRowCount(4);

        VBox resultSection = new VBox(8);
        resultSection.getStyleClass().add("kubata-licenses-info-card");
        Label resultTitle = new Label("Resultado da verificação");
        resultTitle.getStyleClass().add("kubata-licenses-section-title");
        Label resultBadge = badge("AGUARDANDO", "kubata-license-badge-neutral");
        HBox resultHeader = new HBox(10, resultTitle, new Pane(), resultBadge);
        HBox.setHgrow(resultHeader.getChildren().get(1), Priority.ALWAYS);
        resultHeader.setAlignment(Pos.CENTER_LEFT);

        VBox reviewRows = new VBox(2);
        Label emptyMsg = new Label("Nenhuma verificação executada ainda.");
        emptyMsg.getStyleClass().add("kubata-licenses-policy-text");
        reviewRows.getChildren().add(emptyMsg);
        resultSection.getChildren().addAll(resultHeader, reviewRows);

        Button btnCarregarLic = outlinedButton("Carregar ficheiro .lic", Feather.UPLOAD);
        btnCarregarLic.setOnAction(e -> carregarFicheiro(chaveArea, "Ficheiro de licença (*.lic)", "*.lic", "Ficheiro .lic carregado."));

        Button btnValidar = new Button("Validar Licença", icon(Feather.SHIELD, 13));
        btnValidar.getStyleClass().add("button-primary");
        btnValidar.setOnAction(e -> {
            reviewRows.getChildren().clear();
            String chave = chaveArea.getText() == null ? "" : chaveArea.getText().trim();
            String pubB64 = verifyPublicKeyArea.getText() == null ? "" : verifyPublicKeyArea.getText().trim();
            if (chave.isBlank()) {
                applyBadge(resultBadge, "INVÁLIDA", "kubata-license-badge-danger");
                reviewRows.getChildren().add(reviewRow("Motivo", "Cole uma chave ou carregue um ficheiro .lic."));
                setStatus("Nenhuma chave para validar.", "ATENÇÃO", "kubata-license-badge-warning");
                return;
            }
            try {
                PublicKey pub = pubB64.isBlank() ? null : LicencaChaveV2.carregarChavePublica(pubB64);
                LicencaChaveV2.ResultadoValidacao res = LicencaChaveV2.validar(
                        chave, pub, LocalDate.now(), LicencaChaveV2.fingerprintMaquina());

                if (!res.valida() || res.payload() == null) {
                    applyBadge(resultBadge, res.estado().name(), "kubata-license-badge-danger");
                    reviewRows.getChildren().addAll(
                            reviewRow("Estado", res.estado().name()),
                            reviewRow("Motivo", res.motivo())
                    );
                    setStatus("Validação concluída: inválida (" + res.estado() + ").", "INVÁLIDA", "kubata-license-badge-danger");
                    return;
                }

                LicencaChaveV2.LicencaPayload p = res.payload();
                String badgeClass = res.estado() == LicencaChaveV2.EstadoLicenca.A_EXPIRAR
                        ? "kubata-license-badge-warning" : "kubata-license-badge-success";
                applyBadge(resultBadge, res.estado().name(), badgeClass);
                reviewRows.getChildren().addAll(
                        reviewRow("Formato", res.formato()),
                        reviewRow("ID da licença", p.id()),
                        reviewRow("Edição", p.edicao()),
                        reviewRow("Titular", p.titular() + (p.nif() != null ? "  ·  NIF: " + p.nif() : "")),
                        reviewRow("Tipo", p.tipo()),
                        reviewRow("Emissão", p.emissao() == null ? "—" : p.emissao().format(DATE_FMT)),
                        reviewRow("Validade", p.validade() == null ? "Perpétua" : p.validade().format(DATE_FMT)),
                        reviewRow("Módulos", p.modulos().isEmpty() ? "(matriz da edição)" : String.join(", ", p.modulos())),
                        reviewRow("Empresas", p.limiteEmpresas() == null ? "Ilimitadas" : String.valueOf(p.limiteEmpresas())),
                        reviewRow("Utilizadores", p.limiteUtilizadores() == null ? "Ilimitados" : String.valueOf(p.limiteUtilizadores())),
                        reviewRow("Fingerprint", p.fingerprint() == null ? "Qualquer máquina" : p.fingerprint())
                );
                setStatus("Licença KB2 válida!", "VÁLIDA", "kubata-license-badge-success");
            } catch (Exception ex) {
                applyBadge(resultBadge, "ERRO", "kubata-license-badge-danger");
                reviewRows.getChildren().add(reviewRow("Erro", ex.getMessage()));
                setStatus("Erro ao validar: " + ex.getMessage(), "ERRO", "kubata-license-badge-danger");
            }
        });

        inputSection.getChildren().addAll(
                fieldLabel("Chave pública Ed25519"),
                verifyPublicKeyArea,
                fieldLabel("Chave de licença ou ficheiro .lic"),
                chaveArea,
                new HBox(8, btnCarregarLic, btnValidar)
        );

        page.getChildren().addAll(inputSection, resultSection);
        return page;
    }

    private HBox buildStatusBar() {
        HBox bar = new HBox(10);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(8, 18, 8, 18));
        bar.getStyleClass().add("kubata-licenses-statusbar");

        applyBadge(statusBadge, "PRONTO", "kubata-license-badge-neutral");
        statusLabel.getStyleClass().add("kubata-licenses-status-text");

        Pane spacer = new Pane();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Label hint = new Label("Kubata Licença · Ferramenta interna do fornecedor");
        hint.getStyleClass().add("kubata-licenses-status-hint");

        bar.getChildren().addAll(statusBadge, statusLabel, spacer, hint);
        return bar;
    }

    private VBox wizardSection(String title, String description) {
        VBox section = new VBox(8);
        section.getStyleClass().add("kubata-license-wizard-section");

        Label t = new Label(title);
        t.getStyleClass().add("kubata-license-wizard-section-title");

        Label d = new Label(description);
        d.setWrapText(true);
        d.getStyleClass().add("kubata-license-wizard-section-description");

        section.getChildren().addAll(t, d);
        return section;
    }

    private Label fieldLabel(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("kubata-licenses-detail-label");
        return l;
    }

    private HBox reviewRow(String label, String value) {
        HBox row = new HBox(10);
        row.getStyleClass().add("kubata-license-review-row");
        row.setAlignment(Pos.CENTER_LEFT);

        Label l = new Label(label);
        l.getStyleClass().add("kubata-license-review-label");
        l.setMinWidth(120);

        Label v = new Label(value == null || value.isBlank() ? "—" : value);
        v.setWrapText(true);
        v.getStyleClass().add("kubata-licenses-detail-value");

        row.getChildren().addAll(l, v);
        HBox.setHgrow(v, Priority.ALWAYS);
        return row;
    }

    private Button outlinedButton(String text, Feather feather) {
        Button b = new Button(text, icon(feather, 12));
        b.getStyleClass().add("button-outlined");
        return b;
    }

    private Label badge(String text, String styleClass) {
        Label l = new Label(text);
        applyBadge(l, text, styleClass);
        return l;
    }

    private void applyBadge(Label label, String text, String styleClass) {
        label.setText(text);
        label.getStyleClass().removeAll(
                "kubata-license-badge",
                "kubata-license-badge-success",
                "kubata-license-badge-warning",
                "kubata-license-badge-danger",
                "kubata-license-badge-neutral"
        );
        label.getStyleClass().addAll("kubata-license-badge", styleClass);
    }

    private FontIcon icon(Feather feather, int size) {
        FontIcon fi = new FontIcon(feather);
        fi.setIconSize(size);
        return fi;
    }

    private ScrollPane scroll(Node content) {
        ScrollPane sp = new ScrollPane(content);
        sp.setFitToWidth(true);
        sp.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        sp.getStyleClass().add("kubata-licenses-details-wrapper");
        return sp;
    }

    private void updateChavesKpi() {
        boolean hasPriv = privateKeyArea.getText() != null && !privateKeyArea.getText().isBlank();
        boolean hasPub = publicKeyArea.getText() != null && !publicKeyArea.getText().isBlank();
        if (hasPriv && hasPub) {
            kpiChavesValue.setText("Completa");
        } else if (hasPriv) {
            kpiChavesValue.setText("Só privada");
        } else if (hasPub) {
            kpiChavesValue.setText("Só pública");
        } else {
            kpiChavesValue.setText("Não geradas");
        }
    }

    private void updateModulosKpi(List<CheckBox> checks) {
        long count = checks.stream().filter(CheckBox::isSelected).count();
        kpiModulosValue.setText(String.valueOf(count));
    }

    private static String shortFingerprint(String fp) {
        if (fp == null || fp.length() < 9) return fp == null ? "—" : fp;
        return fp.substring(0, 9) + "…";
    }

    private void copiarTexto(String texto, String msgOk) {
        if (texto == null || texto.isBlank()) {
            setStatus("Nada para copiar.", "ATENÇÃO", "kubata-license-badge-warning");
            return;
        }
        ClipboardContent content = new ClipboardContent();
        content.putString(texto.trim());
        Clipboard.getSystemClipboard().setContent(content);
        setStatus(msgOk, "COPIADO", "kubata-license-badge-success");
    }

    private void guardarFicheiro(String conteudo, String nomeSugerido, String descFiltro, String ext) {
        if (conteudo == null || conteudo.isBlank()) {
            setStatus("Nada para guardar.", "ATENÇÃO", "kubata-license-badge-warning");
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setInitialFileName(nomeSugerido);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(descFiltro, ext));
        Window window = getScene() != null ? getScene().getWindow() : null;
        File destino = chooser.showSaveDialog(window);
        if (destino != null) {
            try {
                Files.writeString(destino.toPath(), conteudo.trim() + System.lineSeparator(), StandardCharsets.UTF_8);
                setStatus("Guardado em: " + destino.getAbsolutePath(), "GUARDADO", "kubata-license-badge-success");
            } catch (Exception ex) {
                setStatus("Erro ao guardar ficheiro: " + ex.getMessage(), "ERRO", "kubata-license-badge-danger");
            }
        }
    }

    private void carregarFicheiro(TextArea destino, String descFiltro, String ext, String msgOk) {
        FileChooser chooser = new FileChooser();
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter(descFiltro, ext),
                new FileChooser.ExtensionFilter("Todos os ficheiros (*.*)", "*.*")
        );
        Window window = getScene() != null ? getScene().getWindow() : null;
        File origem = chooser.showOpenDialog(window);
        if (origem != null) {
            try {
                destino.setText(Files.readString(origem.toPath(), StandardCharsets.UTF_8).trim());
                setStatus(msgOk, "CARREGADO", "kubata-license-badge-success");
            } catch (Exception ex) {
                setStatus("Erro ao ler ficheiro: " + ex.getMessage(), "ERRO", "kubata-license-badge-danger");
            }
        }
    }

    private void setStatus(String mensagem, String badgeText, String badgeClass) {
        statusLabel.setText(mensagem);
        applyBadge(statusBadge, badgeText, badgeClass);
    }
}
