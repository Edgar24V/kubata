package ao.allon.kubata.faturacao.ui.reports;

import ao.allon.kubata.faturacao.ui.util.AlertUtils;
import atlantafx.base.theme.Styles;
import atlantafx.base.theme.Tweaks;
import javafx.application.Platform;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.concurrent.Task;
import javafx.embed.swing.SwingFXUtils;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.Window;
import net.sf.jasperreports.engine.*;
import net.sf.jasperreports.engine.export.*;
import net.sf.jasperreports.engine.export.ooxml.JRDocxExporter;
import net.sf.jasperreports.engine.export.ooxml.JRXlsxExporter;
import net.sf.jasperreports.export.*;
import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.material2.Material2AL;
import org.kordamp.ikonli.material2.Material2MZ;

import javax.print.PrintService;
import javax.print.PrintServiceLookup;
import javax.print.attribute.HashPrintRequestAttributeSet;
import javax.print.attribute.PrintRequestAttributeSet;
import javax.print.attribute.standard.Copies;
import javax.print.attribute.standard.PageRanges;
import java.awt.image.BufferedImage;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Visualizador profissional e responsivo de relatórios JasperReports.
 *
 * <p>Recursos: barra de ferramentas adaptativa para qualquer ecrã, botão de
 * impressão moderno com diálogo integrado (impressora, cópias, intervalo de
 * páginas e impressão rápida), zoom preciso (sem dupla escala), navegação
 * completa, miniaturas com numeração, pesquisa, exportação multi-formato,
 * atalhos de teclado e barra de estado informativa.
 */
public class JasperViewerPane extends BorderPane {

    private static final int THUMBNAIL_WIDTH = 112;
    private static final double ZOOM_MIN = 0.25;
    private static final double ZOOM_MAX = 4.0;
    private static final float RENDER_DPI_SCALE = 2.0f;
    private static final double COMPACT_BREAKPOINT = 900.0;
    private static final Double[] ZOOM_LEVELS = {0.25, 0.5, 0.75, 1.0, 1.25, 1.5, 2.0, 2.5, 3.0, 4.0};

    private static final ExecutorService THREAD_POOL = Executors.newFixedThreadPool(3, r -> {
        Thread t = new Thread(r, "kubata-jasper-viewer");
        t.setDaemon(true);
        return t;
    });

    private JasperPrint jasperPrint;
    private int paginaAtual = 0;
    private final DoubleProperty zoomFactor = new SimpleDoubleProperty(1.0);
    private String nomeRelatorio = "Relatório";
    private boolean updatingZoomControls = false;
    private boolean autoCollapsedThumbnails = false;

    // UI Components (renderização nativa fiel ao JRXML via Java2D -> ImageView)
    private ScrollPane pageScrollPane;
    private StackPane pageCanvasHost;
    private StackPane paperPane;
    private ImageView pageImageView;
    private Pane highlightLayer;
    private SplitPane splitPane;
    private ListView<Integer> thumbnailsList;
    private TextField txtBusca;
    private Label lblStatus, lblInfoDocumento, lblZoom;
    private ProgressBar progressBar;
    private Label lblContadorPagina;
    private ComboBox<Double> cmbZoom;
    private FlowPane toolbarPane;

    // Navigation & Action Controls
    private Button btnPrimeira, btnAnterior, btnProxima, btnUltima;
    private Button btnZoomIn, btnZoomOut, btnFitWidth, btnFitPage;
    private ToggleButton btnToggleThumbnails;
    private SplitMenuButton btnImprimir;

    // Export callback
    private Consumer<File> onExportCallback;

    // Cache
    private final Map<Integer, Image> thumbnailCache = new HashMap<>();
    private final Map<Integer, Image> pageImageCache = new HashMap<>();
    private String lastSearchTerm = "";

    private boolean atalhosConfigurados = false;
    private int lastRenderedPage = -1;

    public JasperViewerPane(JasperPrint jasperPrint) {
        this.jasperPrint = jasperPrint;
        if (jasperPrint != null && jasperPrint.getName() != null && !jasperPrint.getName().isBlank()) {
            this.nomeRelatorio = jasperPrint.getName();
        }
        inicializarComponentes();
        configurarLayout();
        configurarResponsividade();
        configurarAtalhosTeclado();
        carregarRelatorio();
    }

    private void inicializarComponentes() {
        // Tamanho preferencial adaptativo ao ecrã atual
        javafx.geometry.Rectangle2D vb = Screen.getPrimary().getVisualBounds();
        setMinSize(360, 280);
        setPrefSize(
                Math.min(1200, Math.max(780, vb.getWidth() * 0.80)),
                Math.min(820, Math.max(540, vb.getHeight() * 0.82))
        );

        // Superfície de renderização nativa fiel ao JRXML (cores, fontes, bordas, linhas)
        pageImageView = new ImageView();
        pageImageView.setPreserveRatio(true);
        pageImageView.setSmooth(true);

        highlightLayer = new Pane();
        highlightLayer.setMouseTransparent(true);

        paperPane = new StackPane(pageImageView, highlightLayer);
        paperPane.setAlignment(Pos.TOP_LEFT);
        paperPane.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        paperPane.setStyle(
                "-fx-background-color: #ffffff;"
                        + "-fx-effect: dropshadow(gaussian, rgba(15, 23, 42, 0.24), 16, 0, 0, 3);"
        );

        pageCanvasHost = new StackPane(paperPane);
        pageCanvasHost.setAlignment(Pos.TOP_CENTER);
        pageCanvasHost.setPadding(new Insets(20));
        pageCanvasHost.setStyle("-fx-background-color: #e2e8f0;");

        pageScrollPane = new ScrollPane(pageCanvasHost);
        pageScrollPane.setFitToWidth(true);
        pageScrollPane.setFitToHeight(true);
        pageScrollPane.setPannable(true);
        pageScrollPane.setMinSize(200, 180);
        pageScrollPane.setStyle("-fx-background-color: #e2e8f0; -fx-background: #e2e8f0;");

        // Thumbnails
        thumbnailsList = new ListView<>();
        thumbnailsList.setCellFactory(param -> new ThumbnailListCell());
        thumbnailsList.getStyleClass().add(Styles.STRIPED);
        thumbnailsList.setMinWidth(THUMBNAIL_WIDTH + 28);
        thumbnailsList.setPrefWidth(THUMBNAIL_WIDTH + 34);
        thumbnailsList.setMaxWidth(210);
        thumbnailsList.managedProperty().bind(thumbnailsList.visibleProperty());

        thumbnailsList.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null && newVal != paginaAtual) {
                navegarPara(newVal);
            }
        });

        // Status bar
        lblStatus = new Label("Pronto");
        lblInfoDocumento = new Label("");
        lblZoom = new Label("100%");
        lblZoom.setMinWidth(42);
        lblZoom.setAlignment(Pos.CENTER);
        progressBar = new ProgressBar(0);
        progressBar.setVisible(false);
        progressBar.setManaged(false);
        progressBar.setPrefWidth(130);
        progressBar.setMaxWidth(150);

        // Zoom combo
        cmbZoom = new ComboBox<>();
        cmbZoom.getItems().addAll(ZOOM_LEVELS);
        cmbZoom.setValue(1.0);
        cmbZoom.setPrefWidth(78);
        cmbZoom.setEditable(false);
        cmbZoom.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(Double object) {
                return object == null ? "100%" : String.format("%.0f%%", object * 100);
            }

            @Override
            public Double fromString(String string) {
                if (string == null || string.isBlank()) return 1.0;
                try {
                    return Double.parseDouble(string.replace("%", "").trim()) / 100.0;
                } catch (NumberFormatException ex) {
                    return 1.0;
                }
            }
        });
    }

    private void configurarLayout() {
        setTop(criarBarraFerramentas());

        splitPane = new SplitPane();
        splitPane.getItems().addAll(thumbnailsList, pageScrollPane);
        splitPane.setDividerPositions(0.18);
        SplitPane.setResizableWithParent(thumbnailsList, false);

        setCenter(splitPane);
        setBottom(criarBarraStatus());

        getStyleClass().add("jasper-viewer-modern");
    }

    private void configurarResponsividade() {
        widthProperty().addListener((obs, oldW, newW) -> {
            double w = newW == null ? 0 : newW.doubleValue();
            if (w <= 0) return;

            boolean narrow = w < COMPACT_BREAKPOINT;
            if (narrow && btnToggleThumbnails.isSelected() && !autoCollapsedThumbnails) {
                autoCollapsedThumbnails = true;
                btnToggleThumbnails.setSelected(false);
            } else if (!narrow && autoCollapsedThumbnails) {
                autoCollapsedThumbnails = false;
                btnToggleThumbnails.setSelected(true);
            }

            if (txtBusca != null) {
                txtBusca.setPrefWidth(narrow ? 140 : 195);
            }
        });
    }

    private Node criarBarraFerramentas() {
        // Grupo 1: Sidebar + Navegação
        btnToggleThumbnails = new ToggleButton("", new FontIcon(Material2AL.GRID_ON));
        btnToggleThumbnails.setTooltip(new Tooltip("Mostrar/Ocultar Miniaturas (F4)"));
        btnToggleThumbnails.setSelected(true);
        btnToggleThumbnails.getStyleClass().addAll(Styles.BUTTON_ICON, Styles.FLAT);
        thumbnailsList.visibleProperty().bind(btnToggleThumbnails.selectedProperty());

        btnPrimeira = criarBotaoIcone(Material2AL.FIRST_PAGE, "Primeira Página (Ctrl+Home)", e -> navegarPara(0));
        btnAnterior = criarBotaoIcone(Material2AL.KEYBOARD_ARROW_LEFT, "Página Anterior (Page Up)", e -> navegarPara(paginaAtual - 1));

        lblContadorPagina = new Label("0 / 0");
        lblContadorPagina.getStyleClass().add(Styles.TEXT_BOLD);
        lblContadorPagina.setStyle("-fx-min-width: 56px; -fx-alignment: center; -fx-padding: 0 4 0 4;");

        btnProxima = criarBotaoIcone(Material2AL.KEYBOARD_ARROW_RIGHT, "Próxima Página (Page Down)", e -> navegarPara(paginaAtual + 1));
        btnUltima = criarBotaoIcone(Material2AL.LAST_PAGE, "Última Página (Ctrl+End)", e -> navegarPara(getTotalPaginas() - 1));

        HBox grpNav = new HBox(4,
                btnToggleThumbnails,
                new Separator(Orientation.VERTICAL),
                btnPrimeira, btnAnterior, lblContadorPagina, btnProxima, btnUltima);
        grpNav.setAlignment(Pos.CENTER_LEFT);

        // Grupo 2: Zoom
        btnZoomOut = criarBotaoIcone(Material2MZ.ZOOM_OUT, "Diminuir Zoom (Ctrl+-)", e -> aplicarZoom(-0.25));
        btnZoomIn = criarBotaoIcone(Material2MZ.ZOOM_IN, "Aumentar Zoom (Ctrl++)", e -> aplicarZoom(0.25));

        Button btnZoomReset = new Button("100%");
        btnZoomReset.setTooltip(new Tooltip("Repor Zoom a 100% (Ctrl+0)"));
        btnZoomReset.getStyleClass().addAll(Styles.BUTTON_OUTLINED);
        btnZoomReset.setStyle("-fx-font-size: 11px; -fx-padding: 3 8 3 8;");
        btnZoomReset.setOnAction(e -> definirZoom(1.0));

        btnFitWidth = criarBotaoIcone(Material2AL.ASPECT_RATIO, "Ajustar à Largura", e -> ajustarZoomLargura());
        btnFitPage = criarBotaoIcone(Material2AL.CROP_FREE, "Ajustar à Página", e -> ajustarZoomPagina());

        // Zoom rápido com Ctrl + Roda do rato
        pageScrollPane.addEventFilter(javafx.scene.input.ScrollEvent.SCROLL, event -> {
            if (event.isControlDown()) {
                aplicarZoom(event.getDeltaY() > 0 ? 0.15 : -0.15);
                event.consume();
            }
        });

        cmbZoom.valueProperty().addListener((obs, old, val) -> {
            if (!updatingZoomControls && val != null) {
                definirZoom(val);
            }
        });

        zoomFactor.addListener((obs, old, val) -> {
            double z = val.doubleValue();
            lblZoom.setText(String.format("%.0f%%", z * 100));
            updatingZoomControls = true;
            try {
                if (cmbZoom.getItems().contains(z)) {
                    cmbZoom.setValue(z);
                } else {
                    cmbZoom.setValue(null);
                }
            } finally {
                updatingZoomControls = false;
            }
        });

        HBox grpZoom = new HBox(4,
                btnZoomOut, cmbZoom, btnZoomIn, btnZoomReset, btnFitWidth, btnFitPage, lblZoom);
        grpZoom.setAlignment(Pos.CENTER_LEFT);

        // Grupo 3: Pesquisa
        txtBusca = new TextField();
        txtBusca.setPromptText("Pesquisar... (Ctrl+F)");
        txtBusca.setPrefWidth(190);
        txtBusca.setOnAction(e -> buscarTexto(txtBusca.getText()));
        Button btnBuscar = criarBotaoIcone(Material2MZ.SEARCH, "Pesquisar no documento", e -> buscarTexto(txtBusca.getText()));

        HBox grpBusca = new HBox(4, txtBusca, btnBuscar);
        grpBusca.setAlignment(Pos.CENTER_LEFT);

        // Grupo 4: Impressão (SplitMenuButton profissional e moderno) + Exportação
        btnImprimir = criarBotaoImprimir();

        MenuButton btnExportar = new MenuButton("Exportar");
        btnExportar.setGraphic(new FontIcon(Material2MZ.SAVE_ALT));
        btnExportar.getStyleClass().addAll(Styles.BUTTON_OUTLINED, Styles.SUCCESS);
        btnExportar.setTooltip(new Tooltip("Exportar relatório (Ctrl+S para PDF)"));

        MenuItem itemPdf = new MenuItem("PDF (.pdf)", new FontIcon(Material2MZ.PICTURE_AS_PDF));
        itemPdf.setOnAction(e -> exportarParaArquivo("pdf"));

        MenuItem itemExcel = new MenuItem("Excel (.xlsx)", new FontIcon(Material2AL.GRID_ON));
        itemExcel.setOnAction(e -> exportarParaArquivo("xlsx"));

        MenuItem itemWord = new MenuItem("Word (.docx)", new FontIcon(Material2AL.DESCRIPTION));
        itemWord.setOnAction(e -> exportarParaArquivo("docx"));

        MenuItem itemHtml = new MenuItem("HTML (.html)", new FontIcon(Material2AL.CODE));
        itemHtml.setOnAction(e -> exportarParaArquivo("html"));

        MenuItem itemCsv = new MenuItem("CSV (.csv)", new FontIcon(Material2AL.LIST));
        itemCsv.setOnAction(e -> exportarParaArquivo("csv"));

        MenuItem itemXml = new MenuItem("XML (.xml)", new FontIcon(Material2AL.ACCOUNT_TREE));
        itemXml.setOnAction(e -> exportarParaArquivo("xml"));

        btnExportar.getItems().addAll(itemPdf, itemExcel, itemWord, new SeparatorMenuItem(), itemHtml, itemCsv, itemXml);

        HBox grpAcoes = new HBox(8, btnImprimir, btnExportar);
        grpAcoes.setAlignment(Pos.CENTER_RIGHT);

        // FlowPane: nunca corta botões nem esconde ações em ecrãs pequenos
        toolbarPane = new FlowPane(10, 6);
        toolbarPane.setAlignment(Pos.CENTER_LEFT);
        toolbarPane.setPadding(new Insets(8, 12, 8, 12));
        toolbarPane.setStyle(
                "-fx-background-color: -color-bg-subtle;"
                        + "-fx-border-color: -color-border-muted;"
                        + "-fx-border-width: 0 0 1 0;"
        );

        toolbarPane.getChildren().addAll(
                grpNav,
                new Separator(Orientation.VERTICAL),
                grpZoom,
                new Separator(Orientation.VERTICAL),
                grpBusca,
                grpAcoes
        );

        return toolbarPane;
    }

    private SplitMenuButton criarBotaoImprimir() {
        SplitMenuButton smb = new SplitMenuButton();
        smb.setText("Imprimir");
        FontIcon iconPrint = new FontIcon(Material2MZ.PRINT);
        iconPrint.setIconColor(javafx.scene.paint.Color.WHITE);
        smb.setGraphic(iconPrint);
        smb.getStyleClass().addAll(Styles.ACCENT);
        smb.setStyle("-fx-font-weight: bold; -fx-cursor: hand;");
        smb.setTooltip(new Tooltip("Imprimir relatório com opções avançadas (Ctrl+P)"));
        smb.setOnAction(e -> abrirDialogoImpressao());

        MenuItem miDialogo = new MenuItem("Imprimir com opções...", new FontIcon(Material2MZ.PRINT));
        miDialogo.setOnAction(e -> abrirDialogoImpressao());

        MenuItem miRapida = new MenuItem("Impressão rápida (impressora padrão)", new FontIcon(Material2AL.FLASH_ON));
        miRapida.setOnAction(e -> imprimirRapido(null, 1, null, null));

        MenuItem miPaginaAtual = new MenuItem("Imprimir apenas página atual", new FontIcon(Material2AL.DESCRIPTION));
        miPaginaAtual.setOnAction(e -> imprimirRapido(null, 1, paginaAtual + 1, paginaAtual + 1));

        MenuItem miSistema = new MenuItem("Diálogo de impressão do Windows...", new FontIcon(Material2MZ.SETTINGS));
        miSistema.setOnAction(e -> imprimirComDialogoSistema());

        smb.getItems().addAll(
                miDialogo,
                miRapida,
                miPaginaAtual,
                new SeparatorMenuItem(),
                miSistema
        );

        return smb;
    }

    private void abrirDialogoImpressao() {
        if (jasperPrint == null || getTotalPaginas() == 0) {
            AlertUtils.showWarningAlert("Impressão", "Não há páginas disponíveis para imprimir.");
            return;
        }

        PrintService[] services = PrintServiceLookup.lookupPrintServices(null, null);
        PrintService defaultService = PrintServiceLookup.lookupDefaultPrintService();

        if (services == null || services.length == 0) {
            AlertUtils.showPrinterErrorModal(
                    "Nenhuma impressora encontrada",
                    "Nenhuma",
                    new IllegalStateException("Não existem impressoras instaladas ou disponíveis no Windows.")
            );
            return;
        }

        Stage dialog = new Stage();
        dialog.initModality(Modality.WINDOW_MODAL);
        if (getScene() != null && getScene().getWindow() != null) {
            dialog.initOwner(getScene().getWindow());
        }
        dialog.setTitle("Imprimir Relatório — " + nomeRelatorio);
        dialog.setResizable(false);

        VBox root = new VBox(14);
        root.setPadding(new Insets(18, 22, 18, 22));
        root.setStyle("-fx-background-color: -color-bg-default;");

        // Cabeçalho
        HBox header = new HBox(10);
        header.setAlignment(Pos.CENTER_LEFT);
        FontIcon hdrIcon = new FontIcon(Material2MZ.PRINT);
        hdrIcon.setIconSize(24);
        hdrIcon.getStyleClass().add(Styles.ACCENT);
        VBox hdrText = new VBox(2);
        Label lblTitle = new Label("Configurações de Impressão");
        lblTitle.getStyleClass().add(Styles.TITLE_4);
        Label lblSub = new Label(String.format("%s · %d página%s",
                nomeRelatorio, getTotalPaginas(), getTotalPaginas() == 1 ? "" : "s"));
        lblSub.getStyleClass().add(Styles.TEXT_MUTED);
        hdrText.getChildren().addAll(lblTitle, lblSub);
        header.getChildren().addAll(hdrIcon, hdrText);

        // Impressora
        ComboBox<PrintService> cmbPrinter = new ComboBox<>();
        cmbPrinter.setMaxWidth(Double.MAX_VALUE);
        cmbPrinter.getItems().addAll(services);
        cmbPrinter.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(PrintService ps) {
                if (ps == null) return "";
                boolean isDef = defaultService != null && ps.getName().equalsIgnoreCase(defaultService.getName());
                return ps.getName() + (isDef ? " (Predefinida)" : "");
            }

            @Override
            public PrintService fromString(String s) {
                return null;
            }
        });
        if (defaultService != null) {
            cmbPrinter.setValue(defaultService);
        } else {
            cmbPrinter.getSelectionModel().selectFirst();
        }

        // Aviso se impressora virtual for selecionada
        Label lblVirtualWarning = new Label();
        lblVirtualWarning.setWrapText(true);
        lblVirtualWarning.setStyle(
                "-fx-background-color: #FFFBEB; -fx-border-color: #FCD34D; -fx-border-radius: 6;"
                        + "-fx-background-radius: 6; -fx-padding: 8 10 8 10; -fx-font-size: 11.5px; -fx-text-fill: #92400E;"
        );
        Runnable checkVirtual = () -> {
            PrintService ps = cmbPrinter.getValue();
            String name = ps != null ? ps.getName().toLowerCase(Locale.ROOT) : "";
            boolean virtual = name.contains("pdf") || name.contains("onenote") || name.contains("xps") || name.contains("fax");
            lblVirtualWarning.setText(virtual
                    ? "Nota: \"" + ps.getName() + "\" é uma impressora virtual. Se ocorrer 'Acesso negado', use o botão Exportar → PDF."
                    : "");
            lblVirtualWarning.setVisible(virtual);
            lblVirtualWarning.setManaged(virtual);
        };
        cmbPrinter.valueProperty().addListener((o, ov, nv) -> checkVirtual.run());
        checkVirtual.run();

        // Cópias
        Spinner<Integer> spnCopias = new Spinner<>(1, 99, 1);
        spnCopias.setEditable(true);
        spnCopias.setPrefWidth(90);

        // Páginas
        ToggleGroup tgPaginas = new ToggleGroup();
        RadioButton rbTodas = new RadioButton("Todas as páginas (1–" + getTotalPaginas() + ")");
        rbTodas.setToggleGroup(tgPaginas);
        rbTodas.setSelected(true);

        RadioButton rbAtual = new RadioButton("Página atual (pág. " + (paginaAtual + 1) + ")");
        rbAtual.setToggleGroup(tgPaginas);

        RadioButton rbIntervalo = new RadioButton("Intervalo:");
        rbIntervalo.setToggleGroup(tgPaginas);

        Spinner<Integer> spnDe = new Spinner<>(1, getTotalPaginas(), 1);
        spnDe.setPrefWidth(72);
        spnDe.setEditable(true);
        Spinner<Integer> spnAte = new Spinner<>(1, getTotalPaginas(), getTotalPaginas());
        spnAte.setPrefWidth(72);
        spnAte.setEditable(true);
        spnDe.disableProperty().bind(rbIntervalo.selectedProperty().not());
        spnAte.disableProperty().bind(rbIntervalo.selectedProperty().not());

        HBox intervaloBox = new HBox(8, rbIntervalo, spnDe, new Label("até"), spnAte);
        intervaloBox.setAlignment(Pos.CENTER_LEFT);

        VBox pagesBox = new VBox(8, rbTodas, rbAtual, intervaloBox);

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(12);
        ColumnConstraints c1 = new ColumnConstraints();
        c1.setMinWidth(90);
        ColumnConstraints c2 = new ColumnConstraints();
        c2.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().addAll(c1, c2);

        grid.addRow(0, new Label("Impressora:"), cmbPrinter);
        grid.addRow(1, new Label("Cópias:"), spnCopias);
        grid.add(new Label("Páginas:"), 0, 2);
        grid.add(pagesBox, 1, 2);

        // Rodapé
        Button btnSysDialog = new Button("Diálogo do Windows...");
        btnSysDialog.getStyleClass().add(Styles.BUTTON_OUTLINED);
        btnSysDialog.setOnAction(e -> {
            dialog.close();
            imprimirComDialogoSistema();
        });

        Button btnCancelar = new Button("Cancelar");
        btnCancelar.getStyleClass().add(Styles.BUTTON_OUTLINED);
        btnCancelar.setOnAction(e -> dialog.close());

        Button btnConfirmar = new Button("Imprimir Agora", new FontIcon(Material2MZ.PRINT));
        btnConfirmar.getStyleClass().addAll(Styles.ACCENT);
        btnConfirmar.setDefaultButton(true);
        btnConfirmar.setOnAction(e -> {
            PrintService selected = cmbPrinter.getValue();
            int copias = spnCopias.getValue() != null ? spnCopias.getValue() : 1;
            Integer de = null, ate = null;
            if (rbAtual.isSelected()) {
                de = paginaAtual + 1;
                ate = paginaAtual + 1;
            } else if (rbIntervalo.isSelected()) {
                de = spnDe.getValue();
                ate = spnAte.getValue();
                if (de > ate) {
                    AlertUtils.showWarningAlert("Intervalo inválido", "A página inicial não pode ser maior que a página final.");
                    return;
                }
            }
            dialog.close();
            imprimirRapido(selected, copias, de, ate);
        });

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox footer = new HBox(8, btnSysDialog, spacer, btnCancelar, btnConfirmar);
        footer.setAlignment(Pos.CENTER_RIGHT);

        root.getChildren().addAll(header, new Separator(), grid, lblVirtualWarning, new Separator(), footer);

        Scene scene = new Scene(root, 490, 340);
        if (getScene() != null) {
            scene.getStylesheets().addAll(getScene().getStylesheets());
        }
        dialog.setScene(scene);
        dialog.centerOnScreen();
        dialog.showAndWait();
    }

    private void imprimirRapido(PrintService selectedService, int copias, Integer paginaInicial, Integer paginaFinal) {
        if (jasperPrint == null || getTotalPaginas() == 0) {
            AlertUtils.showWarningAlert("Impressão", "Não há páginas para imprimir.");
            return;
        }

        PrintService service = selectedService != null
                ? selectedService
                : PrintServiceLookup.lookupDefaultPrintService();

        if (service == null) {
            AlertUtils.showPrinterErrorModal(
                    "Nenhuma impressora encontrada",
                    "Nenhuma",
                    new IllegalStateException("Nenhuma impressora predefinida ou disponível no sistema.")
            );
            return;
        }

        final String printerName = service.getName();

        Task<Void> printTask = new Task<>() {
            @Override
            protected Void call() throws Exception {
                JRPrintServiceExporter exporter = new JRPrintServiceExporter();
                exporter.setExporterInput(new SimpleExporterInput(jasperPrint));

                SimplePrintServiceExporterConfiguration cfg = new SimplePrintServiceExporterConfiguration();
                cfg.setPrintService(service);
                cfg.setDisplayPageDialog(false);
                cfg.setDisplayPrintDialog(false);

                PrintRequestAttributeSet attrs = new HashPrintRequestAttributeSet();
                attrs.add(new Copies(Math.max(1, copias)));
                if (paginaInicial != null && paginaFinal != null) {
                    attrs.add(new PageRanges(paginaInicial, paginaFinal));
                }
                cfg.setPrintRequestAttributeSet(attrs);

                exporter.setConfiguration(cfg);
                exporter.exportReport();
                return null;
            }
        };

        printTask.setOnRunning(e -> {
            setPrintBusy(true, "A enviar para " + printerName + "...");
        });

        printTask.setOnSucceeded(e -> {
            setPrintBusy(false, "Impressão enviada para " + printerName + ".");
        });

        printTask.setOnFailed(e -> {
            Throwable ex = printTask.getException();
            setPrintBusy(false, "Falha na impressão.");
            AlertUtils.showPrinterErrorModal(
                    AlertUtils.isPrinterAccessDenied(ex)
                            ? "Impressora: Acesso negado"
                            : "Erro de Impressão",
                    printerName,
                    ex
            );
        });

        THREAD_POOL.submit(printTask);
    }

    private void imprimirComDialogoSistema() {
        if (jasperPrint == null || getTotalPaginas() == 0) {
            AlertUtils.showWarningAlert("Impressão", "Não há páginas para imprimir.");
            return;
        }

        Task<Void> printTask = new Task<>() {
            @Override
            protected Void call() throws Exception {
                JasperPrintManager.printReport(jasperPrint, true);
                return null;
            }
        };

        printTask.setOnRunning(e -> setPrintBusy(true, "A abrir diálogo de impressão..."));
        printTask.setOnSucceeded(e -> setPrintBusy(false, "Impressão concluída."));
        printTask.setOnFailed(e -> {
            Throwable ex = printTask.getException();
            setPrintBusy(false, "Falha na impressão.");
            if (ex != null) {
                AlertUtils.showPrinterErrorModal(
                        AlertUtils.isPrinterAccessDenied(ex)
                                ? "Impressora: Acesso negado"
                                : "Erro de Impressão",
                        "Impressora selecionada",
                        ex
                );
            }
        });

        THREAD_POOL.submit(printTask);
    }

    private void setPrintBusy(boolean busy, String statusMsg) {
        if (btnImprimir != null) {
            btnImprimir.setDisable(busy);
        }
        if (progressBar != null) {
            progressBar.setVisible(busy);
            progressBar.setManaged(busy);
            if (busy) progressBar.setProgress(-1);
        }
        if (lblStatus != null && statusMsg != null) {
            lblStatus.setText(statusMsg);
        }
    }

    private HBox criarBarraStatus() {
        lblInfoDocumento.setStyle("-fx-text-fill: -color-fg-muted; -fx-font-size: 11.5px;");
        atualizarInfoDocumento();

        HBox leftBox = new HBox(10, progressBar, lblStatus);
        leftBox.setAlignment(Pos.CENTER_LEFT);

        HBox rightBox = new HBox(10, lblInfoDocumento);
        rightBox.setAlignment(Pos.CENTER_RIGHT);

        HBox statusBar = new HBox(15, leftBox, rightBox);
        statusBar.setPadding(new Insets(6, 12, 6, 12));
        statusBar.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(rightBox, Priority.ALWAYS);
        statusBar.getStyleClass().add(Tweaks.ALT_ICON);
        statusBar.setStyle(
                "-fx-background-color: -color-bg-default;"
                        + "-fx-border-color: -color-border-muted;"
                        + "-fx-border-width: 1 0 0 0;"
        );
        return statusBar;
    }

    private void atualizarInfoDocumento() {
        if (jasperPrint == null) {
            lblInfoDocumento.setText("");
            return;
        }
        String data = new SimpleDateFormat("dd/MM/yyyy HH:mm").format(new Date());
        int totalPaginas = getTotalPaginas();
        String formato = jasperPrint.getPageWidth() <= 260
                ? "Térmico 80mm"
                : (jasperPrint.getPageWidth() > jasperPrint.getPageHeight() ? "A4 Paisagem" : "A4 Retrato");
        String info = String.format("%s  ·  %s  ·  %d página%s  ·  %s",
                nomeRelatorio,
                formato,
                totalPaginas,
                totalPaginas == 1 ? "" : "s",
                data);
        lblInfoDocumento.setText(info);
    }

    private Button criarBotaoIcone(org.kordamp.ikonli.Ikon icon, String tooltip,
                                   javafx.event.EventHandler<javafx.event.ActionEvent> action) {
        Button btn = new Button("", new FontIcon(icon));
        btn.setTooltip(new Tooltip(tooltip));
        btn.getStyleClass().addAll(Styles.BUTTON_ICON, Styles.FLAT);
        btn.setOnAction(action);
        return btn;
    }

    private void carregarRelatorio() {
        thumbnailCache.clear();
        pageImageCache.clear();
        lastRenderedPage = -1;
        paginaAtual = 0;
        lastSearchTerm = "";
        if (highlightLayer != null) {
            highlightLayer.getChildren().clear();
        }

        if (jasperPrint == null) {
            thumbnailsList.getItems().clear();
            pageImageView.setImage(null);
            atualizarControlesNavegacao();
            atualizarInfoDocumento();
            return;
        }

        if (jasperPrint.getName() != null && !jasperPrint.getName().isBlank()) {
            this.nomeRelatorio = jasperPrint.getName();
        }
        atualizarInfoDocumento();

        int totalPaginas = getTotalPaginas();
        thumbnailsList.getItems().clear();
        for (int i = 0; i < totalPaginas; i++) {
            thumbnailsList.getItems().add(i);
        }

        if (totalPaginas > 0) {
            navegarPara(0);
            // Ajusta automaticamente à largura após o primeiro layout se for página A4 larga
            Platform.runLater(() -> {
                if (jasperPrint != null && pageScrollPane.getWidth() > 0
                        && jasperPrint.getPageWidth() > pageScrollPane.getWidth() - 48) {
                    ajustarZoomLargura();
                }
            });
        } else {
            atualizarControlesNavegacao();
        }
    }

    private void navegarPara(int index) {
        if (index < 0 || index >= getTotalPaginas()) return;

        this.paginaAtual = index;
        atualizarControlesNavegacao();
        renderizarPagina(index);

        if (thumbnailsList.getSelectionModel().getSelectedIndex() != index) {
            thumbnailsList.getSelectionModel().select(index);
            thumbnailsList.scrollTo(index);
        }
    }

    private void aplicarEscalaNaPagina() {
        if (jasperPrint == null) return;
        double z = zoomFactor.get();
        double w = jasperPrint.getPageWidth() * z;
        double h = jasperPrint.getPageHeight() * z;
        pageImageView.setFitWidth(w);
        pageImageView.setFitHeight(h);
        highlightLayer.setPrefSize(w, h);
        highlightLayer.setMinSize(w, h);
        highlightLayer.setMaxSize(w, h);
        paperPane.setPrefSize(w, h);
        paperPane.setMinSize(w, h);
        paperPane.setMaxSize(w, h);
        atualizarHighlightsBusca();
    }

    private float calcularEscalaRenderizacao() {
        if (jasperPrint == null) return RENDER_DPI_SCALE;
        double maxDim = Math.max(jasperPrint.getPageWidth(), jasperPrint.getPageHeight());
        if (maxDim <= 0) return RENDER_DPI_SCALE;
        // Garante nitidez (até 2x/144+ dpi) sem consumir memória excessiva em páginas enormes.
        double safeMax = 2400.0;
        return (float) Math.min(RENDER_DPI_SCALE, Math.max(1.0, safeMax / maxDim));
    }

    private void renderizarPagina(int pageIndex) {
        if (lastRenderedPage == pageIndex && pageImageCache.containsKey(pageIndex)) {
            aplicarEscalaNaPagina();
            return;
        }

        if (pageImageCache.containsKey(pageIndex)) {
            lastRenderedPage = pageIndex;
            pageImageView.setImage(pageImageCache.get(pageIndex));
            aplicarEscalaNaPagina();
            lblStatus.setText("Página " + (pageIndex + 1) + " de " + getTotalPaginas());
            return;
        }

        final float renderScale = calcularEscalaRenderizacao();

        Task<Image> task = new Task<>() {
            @Override
            protected Image call() throws Exception {
                // Renderização nativa do JasperReports: preserva 100% das cores,
                // fontes, bordas, linhas, logotipos e posicionamento exato do JRXML.
                BufferedImage bufferedImage = (BufferedImage)
                        JasperPrintManager.printPageToImage(jasperPrint, pageIndex, renderScale);
                return SwingFXUtils.toFXImage(bufferedImage, null);
            }
        };

        task.setOnSucceeded(e -> {
            Image fxImage = task.getValue();
            pageImageCache.put(pageIndex, fxImage);
            if (paginaAtual == pageIndex) {
                lastRenderedPage = pageIndex;
                pageImageView.setImage(fxImage);
                aplicarEscalaNaPagina();
                lblStatus.setText("Página " + (pageIndex + 1) + " de " + getTotalPaginas());
            }
            progressBar.setVisible(false);
            progressBar.setManaged(false);
        });

        task.setOnRunning(e -> {
            lblStatus.setText("A renderizar página " + (pageIndex + 1) + "...");
            progressBar.setVisible(true);
            progressBar.setManaged(true);
            progressBar.setProgress(-1);
        });

        task.setOnFailed(e -> {
            lblStatus.setText("Erro ao renderizar página.");
            progressBar.setVisible(false);
            progressBar.setManaged(false);
            Throwable ex = task.getException();
            if (ex != null) {
                AlertUtils.showExceptionAlert("Erro ao Renderizar",
                        "Não foi possível renderizar a página " + (pageIndex + 1) + ".", ex);
            }
        });

        THREAD_POOL.submit(task);
    }

    private void aplicarZoom(double delta) {
        definirZoom(zoomFactor.get() + delta);
    }

    private void definirZoom(double valor) {
        double clamped = Math.max(ZOOM_MIN, Math.min(ZOOM_MAX, Math.round(valor * 100.0) / 100.0));
        zoomFactor.set(clamped);
        aplicarEscalaNaPagina();
        lblStatus.setText(String.format("Zoom: %.0f%%", clamped * 100));
    }

    private void ajustarZoomLargura() {
        if (jasperPrint == null) return;
        double larguraPagina = jasperPrint.getPageWidth();
        double larguraView = pageScrollPane.getWidth() - 60;
        if (larguraView > 0 && larguraPagina > 0) {
            definirZoom(larguraView / larguraPagina);
        }
    }

    private void ajustarZoomPagina() {
        if (jasperPrint == null) return;
        double alturaPagina = jasperPrint.getPageHeight();
        double alturaView = pageScrollPane.getHeight() - 56;
        double larguraPagina = jasperPrint.getPageWidth();
        double larguraView = pageScrollPane.getWidth() - 60;
        if (alturaView > 0 && alturaPagina > 0 && larguraView > 0 && larguraPagina > 0) {
            definirZoom(Math.min(alturaView / alturaPagina, larguraView / larguraPagina));
        }
    }

    private void configurarAtalhosTeclado() {
        if (atalhosConfigurados) {
            return;
        }
        if (getScene() == null) {
            sceneProperty().addListener((obs, oldScene, newScene) -> {
                if (newScene != null) {
                    configurarAtalhosTeclado();
                }
            });
            return;
        }
        atalhosConfigurados = true;

        var acc = getScene().getAccelerators();
        acc.put(KeyCombination.keyCombination("Ctrl+P"), this::abrirDialogoImpressao);
        acc.put(KeyCombination.keyCombination("Ctrl+S"), () -> exportarParaArquivo("pdf"));
        acc.put(KeyCombination.keyCombination("Ctrl+F"), () -> txtBusca.requestFocus());
        acc.put(KeyCombination.keyCombination("Ctrl+PLUS"), () -> aplicarZoom(0.25));
        acc.put(KeyCombination.keyCombination("Ctrl+EQUALS"), () -> aplicarZoom(0.25));
        acc.put(KeyCombination.keyCombination("Ctrl+MINUS"), () -> aplicarZoom(-0.25));
        acc.put(KeyCombination.keyCombination("Ctrl+0"), () -> definirZoom(1.0));
        acc.put(KeyCombination.keyCombination("F4"), () -> btnToggleThumbnails.setSelected(!btnToggleThumbnails.isSelected()));
        acc.put(KeyCombination.keyCombination("Page_Down"), () -> navegarPara(paginaAtual + 1));
        acc.put(KeyCombination.keyCombination("Page_Up"), () -> navegarPara(paginaAtual - 1));
        acc.put(KeyCombination.keyCombination("Ctrl+Home"), () -> navegarPara(0));
        acc.put(KeyCombination.keyCombination("Ctrl+End"), () -> navegarPara(getTotalPaginas() - 1));
    }

    private void buscarTexto(String texto) {
        if (jasperPrint == null || getTotalPaginas() == 0) return;
        String termo = texto == null ? "" : texto.trim();
        lastSearchTerm = termo;

        if (termo.isEmpty()) {
            highlightLayer.getChildren().clear();
            lblStatus.setText("Digite um termo para pesquisar.");
            return;
        }

        String lower = termo.toLowerCase(Locale.ROOT);
        int total = getTotalPaginas();

        // Procura a partir da página atual (com volta completa)
        for (int offset = 0; offset < total; offset++) {
            int pageIdx = (paginaAtual + offset) % total;
            List<JRPrintText> matches = encontrarTextosNaPagina(jasperPrint.getPages().get(pageIdx), lower);
            if (!matches.isEmpty()) {
                if (pageIdx != paginaAtual) {
                    navegarPara(pageIdx);
                } else {
                    atualizarHighlightsBusca();
                }
                lblStatus.setText(String.format("Encontrado na pág. %d (%d ocorrência%s).",
                        pageIdx + 1, matches.size(), matches.size() == 1 ? "" : "s"));
                return;
            }
        }

        highlightLayer.getChildren().clear();
        lblStatus.setText("Nenhuma ocorrência de \"" + termo + "\" no documento.");
    }

    private void atualizarHighlightsBusca() {
        if (highlightLayer == null) return;
        highlightLayer.getChildren().clear();
        if (jasperPrint == null || lastSearchTerm == null || lastSearchTerm.isBlank()
                || paginaAtual < 0 || paginaAtual >= getTotalPaginas()) {
            return;
        }
        String lower = lastSearchTerm.toLowerCase(Locale.ROOT);
        List<JRPrintElement> elements = jasperPrint.getPages().get(paginaAtual).getElements();
        double z = zoomFactor.get();
        desenharHighlights(elements, lower, 0, 0, z);
    }

    private List<JRPrintText> encontrarTextosNaPagina(JRPrintPage page, String lowerTerm) {
        List<JRPrintText> result = new ArrayList<>();
        if (page != null && page.getElements() != null) {
            coletarTextos(page.getElements(), lowerTerm, result);
        }
        return result;
    }

    private void coletarTextos(List<JRPrintElement> elements, String lowerTerm, List<JRPrintText> out) {
        for (JRPrintElement el : elements) {
            if (el instanceof JRPrintText txt) {
                String value = txt.getFullText();
                if (value != null && value.toLowerCase(Locale.ROOT).contains(lowerTerm)) {
                    out.add(txt);
                }
            } else if (el instanceof JRPrintFrame frame && frame.getElements() != null) {
                coletarTextos(frame.getElements(), lowerTerm, out);
            }
        }
    }

    private void desenharHighlights(List<JRPrintElement> elements, String lowerTerm,
                                    double offsetX, double offsetY, double z) {
        for (JRPrintElement el : elements) {
            if (el instanceof JRPrintText txt) {
                String value = txt.getFullText();
                if (value != null && value.toLowerCase(Locale.ROOT).contains(lowerTerm)) {
                    Rectangle r = new Rectangle(
                            (offsetX + txt.getX()) * z - 2,
                            (offsetY + txt.getY()) * z - 1,
                            txt.getWidth() * z + 4,
                            txt.getHeight() * z + 2
                    );
                    r.setFill(Color.rgb(250, 204, 21, 0.32));
                    r.setStroke(Color.rgb(202, 138, 4, 0.85));
                    r.setStrokeWidth(1.2);
                    r.setArcWidth(3);
                    r.setArcHeight(3);
                    highlightLayer.getChildren().add(r);
                }
            } else if (el instanceof JRPrintFrame frame && frame.getElements() != null) {
                desenharHighlights(frame.getElements(), lowerTerm,
                        offsetX + frame.getX(), offsetY + frame.getY(), z);
            }
        }
    }

    private void exportarParaArquivo(String formato) {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Exportar como " + formato.toUpperCase());

        String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date());
        String nomePadrao = nomeRelatorio.replaceAll("[^a-zA-Z0-9.-]", "_") + "_" + timestamp;

        switch (formato.toLowerCase(Locale.ROOT)) {
            case "pdf" -> {
                fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF (*.pdf)", "*.pdf"));
                fileChooser.setInitialFileName(nomePadrao + ".pdf");
            }
            case "xlsx" -> {
                fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel (*.xlsx)", "*.xlsx"));
                fileChooser.setInitialFileName(nomePadrao + ".xlsx");
            }
            case "docx" -> {
                fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Word (*.docx)", "*.docx"));
                fileChooser.setInitialFileName(nomePadrao + ".docx");
            }
            case "html" -> {
                fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("HTML (*.html)", "*.html"));
                fileChooser.setInitialFileName(nomePadrao + ".html");
            }
            case "csv" -> {
                fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV (*.csv)", "*.csv"));
                fileChooser.setInitialFileName(nomePadrao + ".csv");
            }
            case "xml" -> {
                fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("XML (*.xml)", "*.xml"));
                fileChooser.setInitialFileName(nomePadrao + ".xml");
            }
        }

        Window owner = getScene() != null ? getScene().getWindow() : null;
        File arquivo = fileChooser.showSaveDialog(owner);
        if (arquivo != null) {
            exportarComProgresso(formato, arquivo);
        }
    }

    private void exportarComProgresso(String formato, File arquivo) {
        Task<Void> task = new Task<>() {
            @Override
            protected Void call() throws Exception {
                switch (formato.toLowerCase(Locale.ROOT)) {
                    case "pdf" -> JasperExportManager.exportReportToPdfFile(jasperPrint, arquivo.getAbsolutePath());
                    case "xlsx" -> {
                        JRXlsxExporter xlsxExporter = new JRXlsxExporter();
                        xlsxExporter.setExporterInput(new SimpleExporterInput(jasperPrint));
                        xlsxExporter.setExporterOutput(new SimpleOutputStreamExporterOutput(arquivo));
                        SimpleXlsxReportConfiguration xlsxConfig = new SimpleXlsxReportConfiguration();
                        xlsxConfig.setDetectCellType(true);
                        xlsxConfig.setCollapseRowSpan(false);
                        xlsxConfig.setWhitePageBackground(false);
                        xlsxExporter.setConfiguration(xlsxConfig);
                        xlsxExporter.exportReport();
                    }
                    case "docx" -> {
                        JRDocxExporter docxExporter = new JRDocxExporter();
                        docxExporter.setExporterInput(new SimpleExporterInput(jasperPrint));
                        docxExporter.setExporterOutput(new SimpleOutputStreamExporterOutput(arquivo));
                        docxExporter.exportReport();
                    }
                    case "html" -> {
                        HtmlExporter htmlExporter = new HtmlExporter();
                        htmlExporter.setExporterInput(new SimpleExporterInput(jasperPrint));
                        htmlExporter.setExporterOutput(new SimpleHtmlExporterOutput(arquivo));
                        SimpleHtmlReportConfiguration htmlConfig = new SimpleHtmlReportConfiguration();
                        htmlConfig.setEmbedImage(true);
                        htmlExporter.setConfiguration(htmlConfig);
                        htmlExporter.exportReport();
                    }
                    case "csv" -> {
                        JRCsvExporter csvExporter = new JRCsvExporter();
                        csvExporter.setExporterInput(new SimpleExporterInput(jasperPrint));
                        csvExporter.setExporterOutput(new SimpleWriterExporterOutput(arquivo));
                        csvExporter.exportReport();
                    }
                    case "xml" -> {
                        JRXmlExporter xmlExporter = new JRXmlExporter();
                        xmlExporter.setExporterInput(new SimpleExporterInput(jasperPrint));
                        xmlExporter.setExporterOutput(new SimpleXmlExporterOutput(arquivo));
                        xmlExporter.exportReport();
                    }
                }

                if (onExportCallback != null) {
                    Platform.runLater(() -> onExportCallback.accept(arquivo));
                }
                return null;
            }
        };

        task.setOnSucceeded(e -> {
            lblStatus.setText("Exportado: " + arquivo.getName());
            progressBar.setVisible(false);
            progressBar.setManaged(false);
            AlertUtils.showInfoAlert("Exportação Concluída", "Ficheiro salvo em:\n" + arquivo.getAbsolutePath());
        });

        task.setOnRunning(e -> {
            lblStatus.setText("A exportar " + formato.toUpperCase() + "...");
            progressBar.setVisible(true);
            progressBar.setManaged(true);
            progressBar.setProgress(-1);
        });

        task.setOnFailed(e -> {
            lblStatus.setText("Erro na exportação.");
            progressBar.setVisible(false);
            progressBar.setManaged(false);
            Throwable ex = task.getException();
            if (ex != null) {
                AlertUtils.showExceptionAlert("Erro ao Exportar",
                        "Falha ao exportar para " + formato.toUpperCase() + ": " + ex.getMessage(), ex);
            }
        });

        THREAD_POOL.submit(task);
    }

    private void atualizarControlesNavegacao() {
        int total = getTotalPaginas();
        lblContadorPagina.setText(total == 0 ? "0 / 0" : String.format("%d / %d", paginaAtual + 1, total));

        btnPrimeira.setDisable(paginaAtual <= 0 || total == 0);
        btnAnterior.setDisable(paginaAtual <= 0 || total == 0);
        btnProxima.setDisable(paginaAtual >= total - 1 || total == 0);
        btnUltima.setDisable(paginaAtual >= total - 1 || total == 0);
    }

    private int getTotalPaginas() {
        return jasperPrint != null && jasperPrint.getPages() != null ? jasperPrint.getPages().size() : 0;
    }

    // --- Inner Classes ---

    private class ThumbnailListCell extends ListCell<Integer> {
        private final ImageView imageView = new ImageView();
        private final Label caption = new Label();
        private final VBox wrapper = new VBox(4, imageView, caption);

        public ThumbnailListCell() {
            imageView.setFitWidth(THUMBNAIL_WIDTH);
            imageView.setPreserveRatio(true);
            caption.setStyle("-fx-font-size: 10.5px; -fx-text-fill: -color-fg-muted;");
            wrapper.setAlignment(Pos.CENTER);
            wrapper.setPadding(new Insets(6));
            setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            setAlignment(Pos.CENTER);
        }

        @Override
        protected void updateItem(Integer pageIndex, boolean empty) {
            super.updateItem(pageIndex, empty);

            if (empty || pageIndex == null) {
                setGraphic(null);
                setTooltip(null);
            } else {
                caption.setText("Pág. " + (pageIndex + 1));
                if (thumbnailCache.containsKey(pageIndex)) {
                    imageView.setImage(thumbnailCache.get(pageIndex));
                } else {
                    imageView.setImage(null);
                    carregarThumbnail(pageIndex);
                }
                setGraphic(wrapper);
                setTooltip(new Tooltip("Ir para a página " + (pageIndex + 1)));
            }
        }

        private void carregarThumbnail(int index) {
            Task<Image> task = new Task<>() {
                @Override
                protected Image call() throws Exception {
                    BufferedImage bImg = (BufferedImage) JasperPrintManager.printPageToImage(jasperPrint, index, 0.25f);
                    return SwingFXUtils.toFXImage(bImg, null);
                }
            };

            task.setOnSucceeded(e -> {
                Image img = task.getValue();
                thumbnailCache.put(index, img);
                if (getItem() != null && getItem() == index) {
                    imageView.setImage(img);
                }
            });

            THREAD_POOL.submit(task);
        }
    }

    // --- API pública / retrocompatibilidade ---

    public void setJasperPrint(JasperPrint jasperPrint) {
        this.jasperPrint = jasperPrint;
        carregarRelatorio();
    }

    public void setOnExportCallback(Consumer<File> callback) {
        this.onExportCallback = callback;
    }

    /** @deprecated A renderização HTML é gerida internamente pelo {@link JasperViewerPane}. */
    @Deprecated
    public void setPageRenderer(java.util.function.Function<Integer, Task<Image>> pageRenderer) {
        // No-op intencional para retrocompatibilidade.
    }

    /** @deprecated A ação de impressão é gerida internamente pelo botão {@code SplitMenuButton}. */
    @Deprecated
    public Button getBtnImprimir() {
        return new Button();
    }

    /** @deprecated A exportação PDF é gerida internamente pela barra de ferramentas. */
    @Deprecated
    public MenuItem getItemExportarPDF() {
        return new MenuItem();
    }

    /** @deprecated A exportação Excel é gerida internamente pela barra de ferramentas. */
    @Deprecated
    public MenuItem getItemExportarExcel() {
        return new MenuItem();
    }
}
