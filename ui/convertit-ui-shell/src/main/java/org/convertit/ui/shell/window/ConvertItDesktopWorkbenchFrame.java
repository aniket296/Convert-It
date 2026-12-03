package org.convertit.ui.shell.window;

import org.convertit.core.services.detection.FormatDetectionService;
import org.convertit.core.services.orchestrator.AdaptiveResourceGovernor;
import org.convertit.core.services.orchestrator.JobOrchestratorService;
import org.convertit.core.services.security.TransientCredentialService;
import org.convertit.core.services.storage.StorageLocationsConfig;
import org.convertit.core.services.vfs.DecompressionBombPolicy;
import org.convertit.core.services.vfs.ReadOnlyFileInputSource;
import org.convertit.core.services.vfs.StagingAndScratchService;
import org.convertit.modules.basic.archive.ArchiveExtractorModuleProvider;
import org.convertit.modules.basic.crypto.CryptoHashModuleProvider;
import org.convertit.modules.basic.data.DataTabularModuleProvider;
import org.convertit.modules.basic.office.OfficeSheetModuleProvider;
import org.convertit.modules.basic.office.OfficeWordModuleProvider;
import org.convertit.modules.basic.pdf.PdfCoreModuleProvider;
import org.convertit.modules.master.dev.binary.BinaryInspectModuleProvider;
import org.convertit.modules.master.dev.database.DatabaseInspectModuleProvider;
import org.convertit.modules.master.dev.devtools.DevUtilitiesModuleProvider;
import org.convertit.modules.master.dev.diskimage.DiskImageModuleProvider;
import org.convertit.modules.master.specialist.beta.OptInBetaModules;
import org.convertit.modules.master.specialist.cad.Cad3dModuleProvider;
import org.convertit.modules.master.specialist.gis.GisGeospatialModuleProvider;
import org.convertit.modules.master.specialist.recovery.RecoveryCarverModuleProvider;
import org.convertit.modules.master.specialist.scientific.ScientificSpecialistModuleProvider;
import org.convertit.modules.pro.analysis.CryptoVaultModuleProvider;
import org.convertit.modules.pro.analysis.DiffDuplicateModuleProvider;
import org.convertit.modules.pro.analysis.SearchMetadataModuleProvider;
import org.convertit.modules.pro.analysis.WorkflowEngineModuleProvider;
import org.convertit.modules.pro.media.ImageCoreModuleProvider;
import org.convertit.modules.pro.media.MediaConverterModuleProvider;
import org.convertit.modules.pro.office.DataStructuredModuleProvider;
import org.convertit.modules.pro.office.OfficePresentEbookModuleProvider;
import org.convertit.modules.pro.pdf.OcrTesseractModuleProvider;
import org.convertit.modules.pro.pdf.PdfSecurityModuleProvider;
import org.convertit.packaging.installer.bootstrapper.OfficialCatalogueSeeder;
import org.convertit.packaging.resolver.dag.ModuleDependencyResolver;
import org.convertit.sdk.api.ConvertItModuleProvider;
import org.convertit.sdk.api.format.SupportLevel;
import org.convertit.sdk.api.io.InputSource;
import org.convertit.sdk.api.manifest.InstallationProfile;
import org.convertit.sdk.api.manifest.ModuleManifest;
import org.convertit.sdk.api.manifest.ReleaseChannel;
import org.convertit.sdk.api.operation.OperationHandler;
import org.convertit.sdk.api.options.OptionDescriptor;
import org.convertit.sdk.api.options.OptionValues;
import org.convertit.ui.shell.ConvertItShellLauncher;
import org.convertit.ui.shell.catalogue.CatalogueOperationItem;
import org.convertit.ui.shell.catalogue.ModuleAvailabilityStatus;
import org.convertit.ui.shell.theme.AppTheme;

import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.WindowConstants;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.plaf.basic.BasicButtonUI;
import javax.swing.plaf.basic.BasicScrollBarUI;
import javax.swing.table.DefaultTableModel;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.datatransfer.DataFlavor;
import java.awt.dnd.DnDConstants;
import java.awt.dnd.DropTarget;
import java.awt.dnd.DropTargetAdapter;
import java.awt.dnd.DropTargetDropEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.geom.RoundRectangle2D;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Modern Windows 11 Fluent / iLovePDF-Inspired Desktop Workbench UI for Convert It v1.0.0.
 *
 * <p>Features custom-rendered anti-aliased cards, category navigation rail, pill badges for
 * {@link SupportLevel} and {@link InstallationProfile}, animated 8-stage workflow stepper header,
 * drag-and-drop file dropzone, live search-as-you-type, and multi-theme dark/light palette engine.
 */
public final class ConvertItDesktopWorkbenchFrame {

    private static final Map<String, OperationHandler> LIVE_HANDLERS_BY_ID = new LinkedHashMap<>();
    private static final String FONT_UI = "Segoe UI";
    private static final String FONT_MONO = "Consolas";

    private record ThemePalette(
            Color bgPrimary,
            Color bgSecondary,
            Color bgCard,
            Color bgCardHover,
            Color bgCardSelected,
            Color borderSubtle,
            Color borderActive,
            Color textPrimary,
            Color textMuted,
            Color accentPrimary,
            Color accentHover,
            Color badgeFull,
            Color badgeLimited,
            Color badgeReadOnly,
            Color badgeRecovery
    ) {
        static ThemePalette forTheme(AppTheme theme) {
            return switch (theme) {
                case LIGHT_PRIMER -> new ThemePalette(
                        new Color(0xF6F8FA), new Color(0xFFFFFF), new Color(0xFFFFFF),
                        new Color(0xF0F6FC), new Color(0xE7F0FD), new Color(0xD0D7DE),
                        new Color(0x0969DA), new Color(0x1F2328), new Color(0x59636E),
                        new Color(0x0969DA), new Color(0x0550AE),
                        new Color(0x1A7F37), new Color(0x9A6700), new Color(0x0969DA), new Color(0x8250DF)
                );
                case NORD_DARK -> new ThemePalette(
                        new Color(0x242933), new Color(0x2E3440), new Color(0x3B4252),
                        new Color(0x434C5E), new Color(0x4C566A), new Color(0x4C566A),
                        new Color(0x88C0D0), new Color(0xECEFF4), new Color(0xD8DEE9),
                        new Color(0x5E81AC), new Color(0x81A1C1),
                        new Color(0xA3BE8C), new Color(0xEBCB8B), new Color(0x88C0D0), new Color(0xB48EAD)
                );
                case HIGH_CONTRAST_DARK -> new ThemePalette(
                        new Color(0x000000), new Color(0x0A0A0A), new Color(0x121212),
                        new Color(0x1F1F1F), new Color(0x262600), new Color(0xFFFFFF),
                        new Color(0xFFD700), new Color(0xFFFFFF), new Color(0xE0E0E0),
                        new Color(0xFFD700), new Color(0xFFA500),
                        new Color(0x00FF7F), new Color(0xFFD700), new Color(0x00BFFF), new Color(0xFF77FF)
                );
                case DARK_PRIMER -> new ThemePalette(
                        new Color(0x0B0F17), new Color(0x111827), new Color(0x1A2234),
                        new Color(0x232E45), new Color(0x1E2D4A), new Color(0x2B364B),
                        new Color(0x3B82F6), new Color(0xF3F4F6), new Color(0x9CA3AF),
                        new Color(0x3B82F6), new Color(0x2563EB),
                        new Color(0x10B981), new Color(0xF59E0B), new Color(0x38BDF8), new Color(0xA855F7)
                );
            };
        }
    }

    private ConvertItDesktopWorkbenchFrame() {
    }

    public static void main(String[] args) throws Exception {
        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("swing.aatext", "true");

        ConvertItShellLauncher shell = new ConvertItShellLauncher();
        registerAll26ModulesIntoCatalogue(shell);

        if (GraphicsEnvironment.isHeadless() || (args.length > 0 && "--verify-launch".equals(args[0]))) {
            try (shell) {
                int count = shell.catalogueService().listAll().size();
                if (count != LIVE_HANDLERS_BY_ID.size()) {
                    throw new IllegalStateException(
                            "Catalogue/handler mismatch: catalogue has " + count
                                    + " items but LIVE_HANDLERS_BY_ID has " + LIVE_HANDLERS_BY_ID.size()
                    );
                }
                System.out.println("CONVERT_IT_DESKTOP_WORKBENCH_READY: Loaded " + count
                        + " live operations across all 26 modules (100% offline, zero history).");
            }
            return;
        }

        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
        }

        Path scratchRoot = resolveScratchRoot();
        StagingAndScratchService scratchService = new StagingAndScratchService(scratchRoot, DecompressionBombPolicy.defaults());
        TransientCredentialService credService = new TransientCredentialService();
        JobOrchestratorService orchestrator = new JobOrchestratorService(
                scratchService, credService, AdaptiveResourceGovernor.withDefaults()
        );
        FormatDetectionService formatDetector = new FormatDetectionService();

        SwingUtilities.invokeLater(() -> {
            JFrame frame = buildMainWindow(shell, scratchService, orchestrator, formatDetector, true);
            frame.setVisible(true);
            frame.toFront();
        });
    }

    /**
     * Resolves the ephemeral session scratch workspace via {@link StorageLocationsConfig}
     * ({@code %LOCALAPPDATA%\ConvertIt\Scratch}), falling back to {@code java.io.tmpdir/ConvertItScratch}
     * only when {@code LOCALAPPDATA} is unavailable. Never persists user file paths or history.
     */
    static Path resolveScratchRoot() {
        String localAppData = System.getenv("LOCALAPPDATA");
        String roamingAppData = System.getenv("APPDATA");
        if (localAppData != null && !localAppData.isBlank()) {
            Path localPath = Path.of(localAppData);
            Path roamingPath = (roamingAppData != null && !roamingAppData.isBlank())
                    ? Path.of(roamingAppData)
                    : localPath;
            return StorageLocationsConfig.defaultForBaseDir(roamingPath, localPath).scratchRootPath();
        }
        return Path.of(System.getProperty("java.io.tmpdir"), "ConvertItScratch");
    }

    private static void registerAll26ModulesIntoCatalogue(ConvertItShellLauncher shell) {
        ModuleDependencyResolver resolver = new ModuleDependencyResolver();
        OfficialCatalogueSeeder.populateOfficialCatalogue(resolver);
        Map<String, ModuleManifest> manifests = resolver.catalogueById();

        List<ConvertItModuleProvider> allProviders = List.of(
                new PdfCoreModuleProvider(),
                new OfficeWordModuleProvider(),
                new OfficeSheetModuleProvider(),
                new ArchiveExtractorModuleProvider(),
                new DataTabularModuleProvider(),
                new CryptoHashModuleProvider(),
                new PdfSecurityModuleProvider(),
                new OcrTesseractModuleProvider(),
                new OfficePresentEbookModuleProvider(),
                new DataStructuredModuleProvider(),
                new ImageCoreModuleProvider(),
                new MediaConverterModuleProvider(),
                new DiffDuplicateModuleProvider(),
                new CryptoVaultModuleProvider(),
                new SearchMetadataModuleProvider(),
                new WorkflowEngineModuleProvider(),
                new BinaryInspectModuleProvider(),
                new DatabaseInspectModuleProvider(),
                new DevUtilitiesModuleProvider(),
                new DiskImageModuleProvider(),
                new Cad3dModuleProvider(),
                new GisGeospatialModuleProvider(),
                new ScientificSpecialistModuleProvider(),
                new RecoveryCarverModuleProvider(),
                new OptInBetaModules.ImageRawHeicBetaModuleProvider(),
                new OptInBetaModules.OfficeLegacyOleBetaModuleProvider()
        );

        for (ConvertItModuleProvider provider : allProviders) {
            ModuleManifest manifest = manifests.get(provider.moduleId());
            if (manifest == null) continue;
            InstallationProfile minProfile = manifest.profiles().contains(InstallationProfile.BASIC)
                    ? InstallationProfile.BASIC
                    : manifest.profiles().contains(InstallationProfile.PRO)
                    ? InstallationProfile.PRO
                    : manifest.profiles().contains(InstallationProfile.MASTER)
                    ? InstallationProfile.MASTER
                    : InstallationProfile.CUSTOMIZED;
            ModuleAvailabilityStatus status = manifest.channel() == ReleaseChannel.STABLE
                    ? ModuleAvailabilityStatus.INSTALLED_READY
                    : ModuleAvailabilityStatus.AVAILABLE_IN_CATALOGUE;

            for (OperationHandler handler : provider.registerOperations()) {
                LIVE_HANDLERS_BY_ID.put(handler.descriptor().operationId(), handler);
                shell.catalogueService().registerOperation(new CatalogueOperationItem(
                        handler.descriptor(),
                        manifest.displayName(),
                        status,
                        minProfile,
                        manifest.channel()
                ));
            }
        }
    }

    public static JFrame buildMainWindow(
            ConvertItShellLauncher shell,
            StagingAndScratchService scratchService,
            JobOrchestratorService orchestrator,
            FormatDetectionService formatDetector,
            boolean isPrimaryWindow
    ) {
        JFrame frame = new JFrame("Convert It v1.0.0 — Offline-First Windows Document Toolkit & Universal File Extractor");
        frame.setDefaultCloseOperation(isPrimaryWindow ? WindowConstants.EXIT_ON_CLOSE : WindowConstants.DISPOSE_ON_CLOSE);
        frame.setSize(new Dimension(1440, 880));
        frame.setMinimumSize(new Dimension(1180, 740));
        frame.setLocationRelativeTo(null);

        if (isPrimaryWindow) {
            frame.addWindowListener(new WindowAdapter() {
                @Override
                public void windowClosing(WindowEvent e) {
                    try {
                        orchestrator.close();
                        scratchService.close();
                        shell.close();
                    } catch (Exception ignored) {
                    }
                }
            });
        }

        final ThemePalette[] paletteRef = {ThemePalette.forTheme(shell.themeManager().activeTheme())};
        final String[] activeCategoryFilter = {""};
        final CatalogueOperationItem[] selectedOperationRef = {null};
        final int[] activeWorkflowStage = {1}; // 1..8
        final List<Path> selectedInputFiles = new ArrayList<>();
        final List<Path> latestStagedArtifacts = new ArrayList<>();
        final JobOrchestratorService.CompletedJobSession[] activeStagedSession = {null};
        final List<Runnable> themeListeners = new ArrayList<>();

        // Root Container
        JPanel root = new JPanel(new BorderLayout(0, 0));
        themeListeners.add(() -> root.setBackground(paletteRef[0].bgPrimary()));

        // =====================================================================================
        // 1. TOP HEADER BAR (Brand Gradient Badge + 8-Stage Stepper + Quick Action Toolbar)
        // =====================================================================================
        JPanel topHeaderContainer = new JPanel(new BorderLayout(0, 0));
        themeListeners.add(() -> {
            topHeaderContainer.setBackground(paletteRef[0].bgSecondary());
            topHeaderContainer.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, paletteRef[0].borderSubtle()));
        });

        // 1A. Brand & Global Controls Row
        JPanel brandBar = new JPanel(new BorderLayout(16, 0));
        brandBar.setOpaque(false);
        brandBar.setBorder(new EmptyBorder(14, 22, 10, 22));

        JPanel brandLeft = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        brandLeft.setOpaque(false);
        JComponent logoBadge = new JComponent() {
            @Override
            public Dimension getPreferredSize() { return new Dimension(42, 42); }
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                enableQualityRendering(g2);
                g2.setPaint(new GradientPaint(0, 0, new Color(0x3B82F6), 42, 42, new Color(0x8B5CF6)));
                g2.fill(new RoundRectangle2D.Double(0, 0, 42, 42, 14, 14));
                g2.setColor(Color.WHITE);
                g2.setFont(new Font(FONT_UI, Font.BOLD, 17));
                FontMetrics fm = g2.getFontMetrics();
                String txt = "CI";
                g2.drawString(txt, (42 - fm.stringWidth(txt)) / 2, ((42 - fm.getHeight()) / 2) + fm.getAscent());
                g2.dispose();
            }
        };
        JPanel titleStack = new JPanel();
        titleStack.setOpaque(false);
        titleStack.setLayout(new BoxLayout(titleStack, BoxLayout.Y_AXIS));
        JLabel appTitleLabel = new JLabel("Convert It");
        appTitleLabel.setFont(new Font(FONT_UI, Font.BOLD, 20));
        JLabel appSubtitleLabel = new JLabel("Offline-First Document Toolkit & Universal File Extractor  •  100% Local  •  Zero History");
        appSubtitleLabel.setFont(new Font(FONT_UI, Font.PLAIN, 12));
        themeListeners.add(() -> {
            appTitleLabel.setForeground(paletteRef[0].textPrimary());
            appSubtitleLabel.setForeground(paletteRef[0].textMuted());
        });
        titleStack.add(appTitleLabel);
        titleStack.add(appSubtitleLabel);
        brandLeft.add(logoBadge);
        brandLeft.add(titleStack);

        // Search & Action Controls on Right of Header
        JPanel headerControls = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 2));
        headerControls.setOpaque(false);

        JTextField searchField = new JTextField(20);
        searchField.setFont(new Font(FONT_UI, Font.PLAIN, 13));
        searchField.setToolTipText("Search 30 operations by name, format (.pdf, .7z, .docx, .sqlite, .dcm, .stl), or verb...");

        JCheckBox installedOnlyCheck = new JCheckBox("Installed Only (STABLE)", false);
        installedOnlyCheck.setOpaque(false);
        installedOnlyCheck.setFont(new Font(FONT_UI, Font.PLAIN, 12));

        JComboBox<AppTheme> themeCombo = new JComboBox<>(AppTheme.values());
        themeCombo.setFont(new Font(FONT_UI, Font.PLAIN, 12));

        JButton modMgrBtn = createModernButton("Module Manager (34)", false, paletteRef);
        JButton newWinBtn = createModernButton("+ New Window", false, paletteRef);
        JButton diagBtn = createModernButton("Diagnostics", false, paletteRef);

        JLabel searchIconLabel = new JLabel("Search:");
        searchIconLabel.setFont(new Font(FONT_UI, Font.BOLD, 12));
        themeListeners.add(() -> {
            ThemePalette p = paletteRef[0];
            searchIconLabel.setForeground(p.textMuted());
            searchField.setBackground(p.bgCard());
            searchField.setForeground(p.textPrimary());
            searchField.setCaretColor(p.textPrimary());
            searchField.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(p.borderSubtle(), 1, true),
                    new EmptyBorder(6, 10, 6, 10)
            ));
            installedOnlyCheck.setForeground(p.textPrimary());
        });

        headerControls.add(searchIconLabel);
        headerControls.add(searchField);
        headerControls.add(installedOnlyCheck);
        headerControls.add(themeCombo);
        headerControls.add(modMgrBtn);
        headerControls.add(newWinBtn);
        headerControls.add(diagBtn);

        brandBar.add(brandLeft, BorderLayout.WEST);
        brandBar.add(headerControls, BorderLayout.EAST);

        // 1B. Custom Painted 8-Stage Pipeline Stepper Bar
        String[] stageTitles = {
                "1. Open App", "2. Select Tool", "3. Add Files", "4. Configure",
                "5. Validate", "6. Process", "7. Preview", "8. Save Output"
        };
        JComponent stepperBar = new JComponent() {
            @Override
            public Dimension getPreferredSize() { return new Dimension(900, 44); }
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                enableQualityRendering(g2);
                ThemePalette p = paletteRef[0];
                int w = getWidth();
                int h = getHeight();
                int count = stageTitles.length;
                int slotW = Math.max(110, (w - 44) / count);
                int startX = 22;

                for (int i = 0; i < count; i++) {
                    int stageNum = i + 1;
                    int x = startX + i * slotW;
                    int pillW = slotW - 10;
                    int pillH = 28;
                    int y = (h - pillH) / 2;

                    boolean isCompleted = stageNum < activeWorkflowStage[0];
                    boolean isCurrent = stageNum == activeWorkflowStage[0];

                    Color fill = isCurrent ? p.accentPrimary()
                            : isCompleted ? blend(p.badgeFull(), p.bgCard(), 0.28f)
                            : p.bgCard();
                    Color border = isCurrent ? p.accentPrimary()
                            : isCompleted ? p.badgeFull()
                            : p.borderSubtle();
                    Color fg = isCurrent ? (p.accentPrimary().getRed() > 200 ? Color.BLACK : Color.WHITE)
                            : isCompleted ? p.textPrimary()
                            : p.textMuted();

                    g2.setColor(fill);
                    g2.fill(new RoundRectangle2D.Double(x, y, pillW, pillH, 14, 14));
                    g2.setColor(border);
                    g2.setStroke(new BasicStroke(isCurrent ? 1.6f : 1.0f));
                    g2.draw(new RoundRectangle2D.Double(x, y, pillW, pillH, 14, 14));

                    g2.setColor(fg);
                    g2.setFont(new Font(FONT_UI, isCurrent || isCompleted ? Font.BOLD : Font.PLAIN, 12));
                    FontMetrics fm = g2.getFontMetrics();
                    String label = isCompleted ? "✓ " + stageTitles[i] : stageTitles[i];
                    int tx = x + (pillW - fm.stringWidth(label)) / 2;
                    int ty = y + ((pillH - fm.getHeight()) / 2) + fm.getAscent();
                    g2.drawString(label, Math.max(x + 6, tx), ty);
                }
                g2.dispose();
            }
        };

        topHeaderContainer.add(brandBar, BorderLayout.NORTH);
        topHeaderContainer.add(stepperBar, BorderLayout.SOUTH);
        root.add(topHeaderContainer, BorderLayout.NORTH);

        // =====================================================================================
        // 2. LEFT NAVIGATION RAIL (Category Pills + Security/Privacy Guarantee Card)
        // =====================================================================================
        JPanel navRail = new JPanel(new BorderLayout(0, 12));
        navRail.setPreferredSize(new Dimension(225, 600));
        navRail.setBorder(new EmptyBorder(16, 14, 16, 14));
        themeListeners.add(() -> {
            navRail.setBackground(paletteRef[0].bgSecondary());
            navRail.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 0, 1, paletteRef[0].borderSubtle()),
                    new EmptyBorder(16, 14, 16, 14)
            ));
        });

        JPanel navButtonsStack = new JPanel();
        navButtonsStack.setOpaque(false);
        navButtonsStack.setLayout(new BoxLayout(navButtonsStack, BoxLayout.Y_AXIS));

        JLabel navSectionHeader = new JLabel("TOOL CATEGORIES");
        navSectionHeader.setFont(new Font(FONT_UI, Font.BOLD, 11));
        navSectionHeader.setBorder(new EmptyBorder(0, 8, 10, 0));
        themeListeners.add(() -> navSectionHeader.setForeground(paletteRef[0].textMuted()));
        navButtonsStack.add(navSectionHeader);

        String[][] categories = {
                {"", "All Toolkit Operations"},
                {"cat.pdf", "PDF & Document Suite"},
                {"cat.office", "Office, Word & Sheets"},
                {"cat.archive", "Universal Extractor"},
                {"cat.data", "Data & AI-Ready Corpus"},
                {"cat.media", "Image, Audio & Video"},
                {"cat.security", "Crypto, Hash & Vault"},
                {"cat.analysis", "Diff, Search & Metadata"},
                {"cat.automation", "Visual DAG Workflows"},
                {"cat.dev", "Binary & Dev Inspector"},
                {"cat.database", "SQLite & DB Analyzer"},
                {"cat.cad_gis", "3D Mesh, CAD & GIS"},
                {"cat.scientific", "Medical DICOM & Sci"},
                {"cat.recovery", "File Carving & Repair"}
        };

        List<JButton> categoryButtons = new ArrayList<>();
        Runnable[] refreshCatalogueRef = {null};

        for (String[] cat : categories) {
            String catId = cat[0];
            String catLabel = cat[1];
            JButton btn = new JButton(catLabel) {
                @Override
                protected void paintComponent(Graphics g) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    enableQualityRendering(g2);
                    ThemePalette p = paletteRef[0];
                    boolean active = activeCategoryFilter[0].equals(catId);
                    boolean hover = getModel().isRollover();
                    if (active) {
                        g2.setColor(p.accentPrimary());
                        g2.fill(new RoundRectangle2D.Double(0, 1, getWidth() - 1, getHeight() - 2, 10, 10));
                        setForeground(p.accentPrimary().getRed() > 200 ? Color.BLACK : Color.WHITE);
                    } else if (hover) {
                        g2.setColor(p.bgCardHover());
                        g2.fill(new RoundRectangle2D.Double(0, 1, getWidth() - 1, getHeight() - 2, 10, 10));
                        setForeground(p.textPrimary());
                    } else {
                        setForeground(p.textMuted());
                    }
                    g2.dispose();
                    super.paintComponent(g);
                }
            };
            btn.setUI(new BasicButtonUI());
            btn.setOpaque(false);
            btn.setContentAreaFilled(false);
            btn.setBorderPainted(false);
            btn.setFocusPainted(false);
            btn.setHorizontalAlignment(SwingConstants.LEFT);
            btn.setFont(new Font(FONT_UI, Font.BOLD, 13));
            btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            btn.setMaximumSize(new Dimension(205, 34));
            btn.setPreferredSize(new Dimension(195, 34));
            btn.setBorder(new EmptyBorder(6, 12, 6, 10));
            btn.addActionListener(e -> {
                activeCategoryFilter[0] = catId;
                categoryButtons.forEach(Component::repaint);
                if (refreshCatalogueRef[0] != null) {
                    refreshCatalogueRef[0].run();
                }
            });
            categoryButtons.add(btn);
            navButtonsStack.add(btn);
            navButtonsStack.add(Box.createVerticalStrut(3));
        }

        // Privacy Shield Badge at Bottom of Sidebar
        JPanel privacyCard = new RoundedCardPanel(paletteRef, 14);
        privacyCard.setLayout(new BoxLayout(privacyCard, BoxLayout.Y_AXIS));
        privacyCard.setBorder(new EmptyBorder(12, 12, 12, 12));
        JLabel privTitle = new JLabel("Offline Privacy Shield");
        privTitle.setFont(new Font(FONT_UI, Font.BOLD, 12));
        JLabel privLine1 = new JLabel("• 100% Air-Gapped Local");
        JLabel privLine2 = new JLabel("• Read-Only Source Files");
        JLabel privLine3 = new JLabel("• Zero Operation History");
        JLabel privLine4 = new JLabel("• Zeroized char[] Secrets");
        for (JLabel l : List.of(privLine1, privLine2, privLine3, privLine4)) {
            l.setFont(new Font(FONT_UI, Font.PLAIN, 11));
        }
        themeListeners.add(() -> {
            privTitle.setForeground(paletteRef[0].badgeFull());
            for (JLabel l : List.of(privLine1, privLine2, privLine3, privLine4)) {
                l.setForeground(paletteRef[0].textMuted());
            }
        });
        privacyCard.add(privTitle);
        privacyCard.add(Box.createVerticalStrut(6));
        privacyCard.add(privLine1);
        privacyCard.add(privLine2);
        privacyCard.add(privLine3);
        privacyCard.add(privLine4);

        navRail.add(navButtonsStack, BorderLayout.NORTH);
        navRail.add(privacyCard, BorderLayout.SOUTH);
        root.add(navRail, BorderLayout.WEST);

        // =====================================================================================
        // 3. CENTER: RESPONSIVE OPERATION CARDS GRID (iLovePDF-Style Visual Tool Cards)
        // =====================================================================================
        JPanel catalogueContainer = new JPanel(new BorderLayout(0, 10));
        catalogueContainer.setBorder(new EmptyBorder(16, 18, 16, 10));
        themeListeners.add(() -> catalogueContainer.setBackground(paletteRef[0].bgPrimary()));

        JLabel catalogueCountLabel = new JLabel("Showing 33 Toolkit Operations");
        catalogueCountLabel.setFont(new Font(FONT_UI, Font.BOLD, 14));
        themeListeners.add(() -> catalogueCountLabel.setForeground(paletteRef[0].textPrimary()));
        catalogueContainer.add(catalogueCountLabel, BorderLayout.NORTH);

        JPanel cardsGridPanel = new JPanel(new GridLayout(0, 2, 12, 12));
        themeListeners.add(() -> cardsGridPanel.setBackground(paletteRef[0].bgPrimary()));

        JPanel cardsTopAnchor = new JPanel(new BorderLayout());
        cardsTopAnchor.add(cardsGridPanel, BorderLayout.NORTH);
        themeListeners.add(() -> cardsTopAnchor.setBackground(paletteRef[0].bgPrimary()));

        JScrollPane cardsScroll = new JScrollPane(cardsTopAnchor);
        cardsScroll.setBorder(BorderFactory.createEmptyBorder());
        cardsScroll.getVerticalScrollBar().setUnitIncrement(18);
        styleModernScrollBar(cardsScroll, paletteRef);
        themeListeners.add(() -> cardsScroll.getViewport().setBackground(paletteRef[0].bgPrimary()));
        catalogueContainer.add(cardsScroll, BorderLayout.CENTER);

        // =====================================================================================
        // 4. RIGHT WORKBENCH INSPECTOR (Interactive 8-Stage Pipeline + Drag-and-Drop Dropzone)
        // =====================================================================================
        JPanel inspectorContainer = new JPanel(new BorderLayout(0, 12));
        inspectorContainer.setBorder(new EmptyBorder(16, 10, 16, 20));
        themeListeners.add(() -> inspectorContainer.setBackground(paletteRef[0].bgPrimary()));

        // 4A. Selected Operation Hero Banner Card
        RoundedCardPanel heroCard = new RoundedCardPanel(paletteRef, 16);
        heroCard.setLayout(new BorderLayout(12, 6));
        heroCard.setBorder(new EmptyBorder(16, 18, 16, 18));

        JLabel selectedOpTitleLabel = new JLabel("Select an Operation Card");
        selectedOpTitleLabel.setFont(new Font(FONT_UI, Font.BOLD, 18));
        JLabel selectedOpSummaryLabel = new JLabel("Choose any tool from the catalogue grid to configure options and process files.");
        selectedOpSummaryLabel.setFont(new Font(FONT_UI, Font.PLAIN, 13));
        JLabel selectedOpBadgesLabel = new JLabel("MODULE: —   |   PROFILE: —   |   SUPPORT: —");
        selectedOpBadgesLabel.setFont(new Font(FONT_MONO, Font.BOLD, 11));

        themeListeners.add(() -> {
            selectedOpTitleLabel.setForeground(paletteRef[0].textPrimary());
            selectedOpSummaryLabel.setForeground(paletteRef[0].textMuted());
            selectedOpBadgesLabel.setForeground(paletteRef[0].accentPrimary());
        });

        JPanel heroTextStack = new JPanel();
        heroTextStack.setOpaque(false);
        heroTextStack.setLayout(new BoxLayout(heroTextStack, BoxLayout.Y_AXIS));
        heroTextStack.add(selectedOpBadgesLabel);
        heroTextStack.add(Box.createVerticalStrut(4));
        heroTextStack.add(selectedOpTitleLabel);
        heroTextStack.add(Box.createVerticalStrut(4));
        heroTextStack.add(selectedOpSummaryLabel);
        heroCard.add(heroTextStack, BorderLayout.CENTER);

        // 4B. Stage 3 Drag & Drop File Dropzone + Stage 4 Options Card
        RoundedCardPanel pipelineConfigCard = new RoundedCardPanel(paletteRef, 16);
        pipelineConfigCard.setLayout(new BorderLayout(12, 12));
        pipelineConfigCard.setBorder(new EmptyBorder(16, 18, 16, 18));

        JLabel filesBadgeLabel = new JLabel("0 Input Files Selected  •  Opened Strictly READ-ONLY (SHA-256 Preserved)");
        filesBadgeLabel.setFont(new Font(FONT_UI, Font.BOLD, 12));

        // Custom Dashed Drag-and-Drop Zone
        JPanel dropZonePanel = new JPanel(new BorderLayout(8, 6)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                enableQualityRendering(g2);
                ThemePalette p = paletteRef[0];
                g2.setColor(blend(p.accentPrimary(), p.bgSecondary(), 0.10f));
                g2.fill(new RoundRectangle2D.Double(1, 1, getWidth() - 3, getHeight() - 3, 14, 14));
                g2.setColor(p.borderActive());
                g2.setStroke(new BasicStroke(
                        1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10.0f, new float[]{6.0f, 6.0f}, 0.0f
                ));
                g2.draw(new RoundRectangle2D.Double(1, 1, getWidth() - 3, getHeight() - 3, 14, 14));
                g2.dispose();
            }
        };
        dropZonePanel.setOpaque(false);
        dropZonePanel.setBorder(new EmptyBorder(14, 18, 14, 18));

        JLabel dropHintTitle = new JLabel("Stage 3: Drag & Drop Files Here — or Click 'Browse Files'", SwingConstants.CENTER);
        dropHintTitle.setFont(new Font(FONT_UI, Font.BOLD, 14));
        themeListeners.add(() -> {
            dropHintTitle.setForeground(paletteRef[0].textPrimary());
            filesBadgeLabel.setForeground(paletteRef[0].badgeFull());
        });

        JPanel dropButtonsRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 0));
        dropButtonsRow.setOpaque(false);
        JButton browseFilesBtn = createModernButton("Browse Input File(s)...", true, paletteRef);
        JButton generateSampleBtn = createModernButton("Load Built-In Demo Fixture", false, paletteRef);
        JButton clearFilesBtn = createModernButton("Clear Inputs", false, paletteRef);
        dropButtonsRow.add(browseFilesBtn);
        dropButtonsRow.add(generateSampleBtn);
        dropButtonsRow.add(clearFilesBtn);

        dropZonePanel.add(dropHintTitle, BorderLayout.NORTH);
        dropZonePanel.add(dropButtonsRow, BorderLayout.CENTER);
        dropZonePanel.add(filesBadgeLabel, BorderLayout.SOUTH);

        // Enable real Windows Explorer Drag-and-Drop onto dropZonePanel
        new DropTarget(dropZonePanel, DnDConstants.ACTION_COPY, new DropTargetAdapter() {
            @Override
            @SuppressWarnings("unchecked")
            public void drop(DropTargetDropEvent dtde) {
                try {
                    dtde.acceptDrop(DnDConstants.ACTION_COPY);
                    Object transferable = dtde.getTransferable().getTransferData(DataFlavor.javaFileListFlavor);
                    if (transferable instanceof List<?> fileList) {
                        for (Object o : fileList) {
                            if (o instanceof File f && f.isFile()) {
                                selectedInputFiles.add(f.toPath());
                            }
                        }
                        activeWorkflowStage[0] = Math.max(activeWorkflowStage[0], 3);
                        stepperBar.repaint();
                        filesBadgeLabel.setText(selectedInputFiles.size() + " File(s) Queued [READ-ONLY]: "
                                + selectedInputFiles.get(selectedInputFiles.size() - 1).getFileName());
                    }
                    dtde.dropComplete(true);
                } catch (Exception ex) {
                    dtde.dropComplete(false);
                }
            }
        }, true);

        // Stage 4 Options & Transient Password Form Grid
        JPanel optionsGrid = new JPanel(new GridBagLayout());
        optionsGrid.setOpaque(false);
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(4, 4, 4, 8);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        JLabel optKeyLbl = new JLabel("Stage 4 Option Key:");
        optKeyLbl.setFont(new Font(FONT_UI, Font.BOLD, 12));
        JTextField optionKeyField = new JTextField("", 13);
        optionKeyField.setFont(new Font(FONT_MONO, Font.PLAIN, 13));

        JLabel optValLbl = new JLabel("Option Value:");
        optValLbl.setFont(new Font(FONT_UI, Font.BOLD, 12));
        JTextField optionValField = new JTextField("", 14);
        optionValField.setFont(new Font(FONT_MONO, Font.PLAIN, 13));

        JLabel pwdLbl = new JLabel("Transient Password (char[] Zeroized):");
        pwdLbl.setFont(new Font(FONT_UI, Font.BOLD, 12));
        JPasswordField transientPasswordField = new JPasswordField(14);
        transientPasswordField.setFont(new Font(FONT_MONO, Font.PLAIN, 13));

        themeListeners.add(() -> {
            ThemePalette p = paletteRef[0];
            for (JLabel l : List.of(optKeyLbl, optValLbl, pwdLbl)) {
                l.setForeground(p.textMuted());
            }
            for (JTextField tf : List.of(optionKeyField, optionValField, transientPasswordField)) {
                tf.setBackground(p.bgSecondary());
                tf.setForeground(p.textPrimary());
                tf.setCaretColor(p.textPrimary());
                tf.setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(p.borderSubtle(), 1, true),
                        new EmptyBorder(6, 8, 6, 8)
                ));
            }
        });

        gbc.gridx = 0; gbc.gridy = 0; gbc.weightx = 0; optionsGrid.add(optKeyLbl, gbc);
        gbc.gridx = 1; gbc.gridy = 0; gbc.weightx = 0.5; optionsGrid.add(optionKeyField, gbc);
        gbc.gridx = 2; gbc.gridy = 0; gbc.weightx = 0; optionsGrid.add(optValLbl, gbc);
        gbc.gridx = 3; gbc.gridy = 0; gbc.weightx = 0.5; optionsGrid.add(optionValField, gbc);

        gbc.gridx = 0; gbc.gridy = 1; gbc.weightx = 0; optionsGrid.add(pwdLbl, gbc);
        gbc.gridx = 1; gbc.gridy = 1; gbc.gridwidth = 3; gbc.weightx = 1.0; optionsGrid.add(transientPasswordField, gbc);
        gbc.gridwidth = 1;

        // Stage 5, 6 & 8 Action Bar + Animated Progress Bar
        JPanel executionActionRow = new JPanel(new BorderLayout(12, 6));
        executionActionRow.setOpaque(false);

        JPanel execButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        execButtons.setOpaque(false);
        JButton runStagedBtn = createModernButton("▶  Stage 5 & 6: Validate & Process to Staging", true, paletteRef);
        JButton saveOutputBtn = createModernButton("💾  Stage 8: Save Staged Output (Collision-Safe)...", false, paletteRef);
        saveOutputBtn.setEnabled(false);
        execButtons.add(runStagedBtn);
        execButtons.add(saveOutputBtn);

        JProgressBar jobProgressBar = new JProgressBar(0, 100);
        jobProgressBar.setValue(0);
        jobProgressBar.setStringPainted(true);
        jobProgressBar.setString("Idle — Ready for Offline Execution");
        jobProgressBar.setFont(new Font(FONT_UI, Font.BOLD, 11));
        jobProgressBar.setPreferredSize(new Dimension(200, 22));

        executionActionRow.add(execButtons, BorderLayout.WEST);
        executionActionRow.add(jobProgressBar, BorderLayout.CENTER);

        pipelineConfigCard.add(dropZonePanel, BorderLayout.NORTH);
        pipelineConfigCard.add(optionsGrid, BorderLayout.CENTER);
        pipelineConfigCard.add(executionActionRow, BorderLayout.SOUTH);

        // 4C. Stage 7 Preview & Offline Documentation Tabbed Console
        JTabbedPane outputTabs = new JTabbedPane();
        outputTabs.setFont(new Font(FONT_UI, Font.BOLD, 12));

        JTextArea previewArea = new JTextArea();
        previewArea.setEditable(false);
        previewArea.setFont(new Font(FONT_MONO, Font.PLAIN, 13));
        previewArea.setLineWrap(true);
        previewArea.setWrapStyleWord(true);
        previewArea.setBorder(new EmptyBorder(12, 14, 12, 14));
        previewArea.setText("""
                ╭───────────────────────────────────────────────────────────────────────────────────╮
                │  STAGE 7: ISOLATED STAGING PREVIEW & DIAGNOSTIC INSPECTOR                         │
                ╰───────────────────────────────────────────────────────────────────────────────────╯
                • Select any operation card on the left.
                • Drag & drop files into the Stage 3 dropzone — or click 'Load Built-In Demo Fixture'
                  to instantly test the selected operation with an auto-generated valid sample file!
                • Click '▶ Stage 5 & 6: Validate & Process to Staging' to execute 100% offline.
                """);

        JTextArea helpArea = new JTextArea();
        helpArea.setEditable(false);
        helpArea.setFont(new Font(FONT_MONO, Font.PLAIN, 13));
        helpArea.setLineWrap(true);
        helpArea.setWrapStyleWord(true);
        helpArea.setBorder(new EmptyBorder(12, 14, 12, 14));

        JScrollPane previewScroll = new JScrollPane(previewArea);
        JScrollPane helpScroll = new JScrollPane(helpArea);
        styleModernScrollBar(previewScroll, paletteRef);
        styleModernScrollBar(helpScroll, paletteRef);

        themeListeners.add(() -> {
            ThemePalette p = paletteRef[0];
            for (JTextArea ta : List.of(previewArea, helpArea)) {
                ta.setBackground(p.bgCard());
                ta.setForeground(p.textPrimary());
            }
            previewScroll.setBorder(BorderFactory.createLineBorder(p.borderSubtle(), 1, true));
            helpScroll.setBorder(BorderFactory.createLineBorder(p.borderSubtle(), 1, true));
        });

        outputTabs.addTab("Stage 7: Live Staging Preview & Execution Output", previewScroll);
        outputTabs.addTab("Offline Operation Manual & Format Support Matrix", helpScroll);

        JPanel inspectorTopStack = new JPanel(new BorderLayout(0, 12));
        inspectorTopStack.setOpaque(false);
        inspectorTopStack.add(heroCard, BorderLayout.NORTH);
        inspectorTopStack.add(pipelineConfigCard, BorderLayout.CENTER);

        inspectorContainer.add(inspectorTopStack, BorderLayout.NORTH);
        inspectorContainer.add(outputTabs, BorderLayout.CENTER);

        // Main Split Pane between Card Grid (Left) and Workbench Inspector (Right)
        JSplitPane mainSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, catalogueContainer, inspectorContainer);
        mainSplit.setDividerLocation(590);
        mainSplit.setDividerSize(6);
        mainSplit.setBorder(BorderFactory.createEmptyBorder());
        root.add(mainSplit, BorderLayout.CENTER);

        // =====================================================================================
        // 5. INTERACTIVE CALLBACKS & CARD SELECTION LOGIC
        // =====================================================================================
        Runnable selectCardCallback = () -> {
            CatalogueOperationItem sel = selectedOperationRef[0];
            if (sel == null) return;
            activeWorkflowStage[0] = Math.max(activeWorkflowStage[0], 2);
            stepperBar.repaint();

            selectedOpTitleLabel.setText(sel.descriptor().title());
            selectedOpSummaryLabel.setText(sel.descriptor().shortSummary());
            selectedOpBadgesLabel.setText(String.format(
                    "MODULE: %s   •   PROFILE: %s   •   CHANNEL: %s   •   SUPPORT: %s",
                    sel.moduleDisplayName().toUpperCase(Locale.ROOT),
                    sel.minimumProfile().name(),
                    sel.channel().name(),
                    sel.primarySupportLevel().badgeLabel().toUpperCase(Locale.ROOT)
            ));
            helpArea.setText(shell.helpService().renderOperationHelpMarkdown(sel));
            helpArea.setCaretPosition(0);

            List<OptionDescriptor<?>> opts = sel.descriptor().options();
            if (!opts.isEmpty()) {
                OptionDescriptor<?> first = opts.get(0);
                optionKeyField.setText(first.key());
                optionValField.setText(String.valueOf(first.defaultValue()));
            } else {
                optionKeyField.setText("");
                optionValField.setText("");
            }
            cardsGridPanel.repaint();
        };

        refreshCatalogueRef[0] = () -> {
            List<CatalogueOperationItem> matches = shell.catalogueService().search(
                    searchField.getText(), activeCategoryFilter[0], null, installedOnlyCheck.isSelected()
            );
            catalogueCountLabel.setText(String.format(
                    "Operation Catalogue  •  %d Tool%s Available", matches.size(), matches.size() == 1 ? "" : "s"
            ));
            cardsGridPanel.removeAll();
            for (CatalogueOperationItem item : matches) {
                JComponent card = createOperationTileCard(item, selectedOperationRef, paletteRef, selectCardCallback);
                cardsGridPanel.add(card);
            }
            if (!matches.isEmpty()) {
                if (selectedOperationRef[0] == null || !matches.contains(selectedOperationRef[0])) {
                    selectedOperationRef[0] = matches.get(0);
                }
                selectCardCallback.run();
            }
            cardsGridPanel.revalidate();
            cardsGridPanel.repaint();
        };

        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { refreshCatalogueRef[0].run(); }
            @Override public void removeUpdate(DocumentEvent e) { refreshCatalogueRef[0].run(); }
            @Override public void changedUpdate(DocumentEvent e) { refreshCatalogueRef[0].run(); }
        });
        installedOnlyCheck.addActionListener(e -> refreshCatalogueRef[0].run());

        browseFilesBtn.addActionListener(e -> {
            JFileChooser chooser = new JFileChooser();
            chooser.setMultiSelectionEnabled(true);
            chooser.setDialogTitle("Stage 3: Select Input File(s) — Opened Strictly Read-Only (REQ-SAF-001)");
            if (chooser.showOpenDialog(frame) == JFileChooser.APPROVE_OPTION) {
                for (File f : chooser.getSelectedFiles()) {
                    selectedInputFiles.add(f.toPath());
                }
                activeWorkflowStage[0] = 3;
                stepperBar.repaint();
                filesBadgeLabel.setText(selectedInputFiles.size() + " File(s) Selected [READ-ONLY]: "
                        + selectedInputFiles.get(selectedInputFiles.size() - 1).getFileName());
            }
        });

        // One-Click Built-In Demo Fixture Generator so the user can test any of the 30 operations immediately!
        generateSampleBtn.addActionListener(e -> {
            CatalogueOperationItem sel = selectedOperationRef[0];
            if (sel == null) return;
            try {
                Path demoFile = createDemoFixtureForOperation(sel.descriptor().operationId(), scratchService.sessionRoot());
                selectedInputFiles.clear();
                selectedInputFiles.add(demoFile);
                activeWorkflowStage[0] = 4;
                stepperBar.repaint();
                filesBadgeLabel.setText("Loaded Built-In Demo Fixture [READ-ONLY]: " + demoFile.getFileName());
                previewArea.setText("Loaded ready-to-run demo fixture: " + demoFile.getFileName()
                        + " (" + Files.size(demoFile) + " bytes)\n"
                        + "Click '▶ Stage 5 & 6: Validate & Process to Staging' to execute '"
                        + sel.descriptor().title() + "' now!");
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(frame, "Could not create demo fixture: " + ex.getMessage());
            }
        });

        clearFilesBtn.addActionListener(e -> {
            selectedInputFiles.clear();
            activeWorkflowStage[0] = 2;
            stepperBar.repaint();
            filesBadgeLabel.setText("0 Input Files Selected  •  Opened Strictly READ-ONLY (SHA-256 Preserved)");
        });

        runStagedBtn.addActionListener(e -> {
            CatalogueOperationItem sel = selectedOperationRef[0];
            if (sel == null) {
                JOptionPane.showMessageDialog(frame, "Select an operation card first.");
                return;
            }
            if (selectedInputFiles.isEmpty()) {
                JOptionPane.showMessageDialog(frame,
                        "No input files selected yet.\nClick 'Browse Input File(s)...' or click 'Load Built-In Demo Fixture' to test immediately!");
                return;
            }
            OperationHandler handler = LIVE_HANDLERS_BY_ID.get(sel.descriptor().operationId());
            if (handler == null) return;

            if (sel.descriptor().requiresConfirmation()) {
                int ans = JOptionPane.showConfirmDialog(
                        frame,
                        "Operation '" + sel.descriptor().title() + "' performs irreversible content redaction.\n"
                                + "Source files remain read-only; output is staged in scratch. Proceed?",
                        "Confirm Irreversible Action (REQ-SAF-004)",
                        JOptionPane.YES_NO_OPTION
                );
                if (ans != JOptionPane.YES_OPTION) return;
            }

            try {
                activeWorkflowStage[0] = 5;
                jobProgressBar.setValue(35);
                jobProgressBar.setString("Stage 5 & 6: Validating Magic Bytes & Processing in Virtual Thread...");
                stepperBar.repaint();

                List<InputSource> inputs = new ArrayList<>();
                int idx = 0;
                for (Path p : selectedInputFiles) {
                    String fmtId = formatDetector.detectFormatId(p);
                    inputs.add(new ReadOnlyFileInputSource("item-" + (++idx), p, fmtId));
                }

                Map<String, Object> optMap = new LinkedHashMap<>();
                if (!optionKeyField.getText().isBlank() && !optionValField.getText().isBlank()) {
                    String rawVal = optionValField.getText().trim();
                    if ("true".equalsIgnoreCase(rawVal) || "false".equalsIgnoreCase(rawVal)) {
                        optMap.put(optionKeyField.getText().trim(), Boolean.parseBoolean(rawVal));
                    } else {
                        try {
                            optMap.put(optionKeyField.getText().trim(), Integer.parseInt(rawVal));
                        } catch (NumberFormatException nfe) {
                            optMap.put(optionKeyField.getText().trim(), rawVal);
                        }
                    }
                }

                char[] pwdChars = transientPasswordField.getPassword();
                transientPasswordField.setText("");
                Map<String, char[]> secretMap = new LinkedHashMap<>();
                if (pwdChars != null && pwdChars.length > 0) {
                    secretMap.put("password", Arrays.copyOf(pwdChars, pwdChars.length));
                    secretMap.put("pdfPassword", Arrays.copyOf(pwdChars, pwdChars.length));
                    secretMap.put("archivePassword", pwdChars);
                }

                if (activeStagedSession[0] != null) {
                    try { activeStagedSession[0].close(); } catch (Exception ignored) {}
                    activeStagedSession[0] = null;
                }

                var handle = orchestrator.submitJob(handler, inputs, new OptionValues(optMap), secretMap);
                JobOrchestratorService.CompletedJobSession completed = handle.future().get(15, TimeUnit.SECONDS);
                activeStagedSession[0] = completed;
                latestStagedArtifacts.clear();
                latestStagedArtifacts.addAll(completed.stagedArtifactPaths());

                StringBuilder previewText = new StringBuilder();
                previewText.append("╭───────────────────────────────────────────────────────────────────────────────────╮\n");
                previewText.append("│  STAGE 7: STAGED EXECUTION COMPLETED  •  READ-ONLY PREVIEW                        │\n");
                previewText.append("╰───────────────────────────────────────────────────────────────────────────────────╯\n");
                previewText.append("• Operation:                 ").append(sel.descriptor().title()).append(" (").append(sel.descriptor().operationId()).append(")\n");
                previewText.append("• Final Job State:           ").append(completed.finalState()).append("\n");
                previewText.append("• Structured Result:         ").append(completed.result()).append("\n");
                previewText.append("• Transient Secrets Wiped:   true (char[] zeroized in finally{} per REQ-SAF-010)\n");
                previewText.append("• Staged Artifacts Produced: ").append(latestStagedArtifacts.size()).append("\n\n");

                if (!latestStagedArtifacts.isEmpty()) {
                    Path firstArtifact = latestStagedArtifacts.get(0);
                    previewText.append("─── STAGED ARTIFACT PREVIEW: ").append(firstArtifact.getFileName())
                            .append(" (").append(Files.size(firstArtifact)).append(" bytes) ───\n\n");
                    byte[] sampleBytes = Files.readAllBytes(firstArtifact);
                    String snippet = new String(sampleBytes, 0, Math.min(sampleBytes.length, 4096), StandardCharsets.UTF_8);
                    previewText.append(snippet).append("\n");

                    saveOutputBtn.setEnabled(true);
                    activeWorkflowStage[0] = 7;
                    jobProgressBar.setValue(100);
                    jobProgressBar.setString("Stage 7: Staged Preview Ready — Click 'Save Staged Output' to Commit");
                } else {
                    saveOutputBtn.setEnabled(false);
                    activeWorkflowStage[0] = 6;
                    jobProgressBar.setValue(100);
                    jobProgressBar.setString("Stage 6: Finished with Failure Diagnostic");
                }
                stepperBar.repaint();
                outputTabs.setSelectedIndex(0);
                previewArea.setText(previewText.toString());
                previewArea.setCaretPosition(0);
            } catch (Exception ex) {
                jobProgressBar.setValue(0);
                jobProgressBar.setString("Execution Failed");
                JOptionPane.showMessageDialog(frame, "Execution error: " + ex.getMessage(),
                        "Operation Error", JOptionPane.ERROR_MESSAGE);
            }
        });

        saveOutputBtn.addActionListener(e -> {
            if (latestStagedArtifacts.isEmpty()) return;
            Path stagedFile = latestStagedArtifacts.get(0);
            JFileChooser saver = new JFileChooser();
            saver.setDialogTitle("Stage 8: Save Staged Output (Automatic Collision Rename Enabled — REQ-SAF-003)");
            saver.setSelectedFile(new File(stagedFile.getFileName().toString()));
            if (saver.showSaveDialog(frame) == JFileChooser.APPROVE_OPTION) {
                try {
                    Path committed = scratchService.commitStagedArtifact(
                            stagedFile, saver.getSelectedFile().toPath(), true, false
                    );
                    activeWorkflowStage[0] = 8;
                    stepperBar.repaint();
                    jobProgressBar.setString("Stage 8: Saved to " + committed.getFileName());
                    JOptionPane.showMessageDialog(frame,
                            "Committed staged output safely (zero automatic overwrite) to:\n" + committed.toAbsolutePath(),
                            "Stage 8: Output Saved", JOptionPane.INFORMATION_MESSAGE);
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(frame, "Failed to save output: " + ex.getMessage(),
                            "Save Error", JOptionPane.ERROR_MESSAGE);
                }
            }
        });

        modMgrBtn.addActionListener(e -> showModernModuleManagerDialog(frame, paletteRef[0]));
        newWinBtn.addActionListener(e ->
                buildMainWindow(shell, scratchService, orchestrator, formatDetector, false).setVisible(true));
        diagBtn.addActionListener(e -> {
            String report = shell.diagnosticsExporter().buildPreviewableReport(
                    List.copyOf(LIVE_HANDLERS_BY_ID.keySet())
            );
            JTextArea area = new JTextArea(report, 20, 78);
            area.setEditable(false);
            area.setFont(new Font(FONT_MONO, Font.PLAIN, 12));
            area.setBackground(paletteRef[0].bgCard());
            area.setForeground(paletteRef[0].textPrimary());
            JOptionPane.showMessageDialog(frame, new JScrollPane(area),
                    "Sanitized Diagnostic Report Preview (REQ-PRV-007 — Paths Automatically Redacted)",
                    JOptionPane.INFORMATION_MESSAGE);
        });

        themeCombo.addActionListener(e -> {
            AppTheme selected = (AppTheme) themeCombo.getSelectedItem();
            if (selected != null) {
                shell.themeManager().setActiveTheme(selected);
                paletteRef[0] = ThemePalette.forTheme(selected);
                themeListeners.forEach(Runnable::run);
                SwingUtilities.updateComponentTreeUI(frame);
                frame.repaint();
            }
        });

        // Initialize theme and catalogue
        themeCombo.setSelectedItem(AppTheme.DARK_PRIMER);
        themeListeners.forEach(Runnable::run);
        refreshCatalogueRef[0].run();
        frame.setContentPane(root);
        return frame;
    }

    // =========================================================================================
    // Custom Painted Operation Tile Card (iLovePDF / Windows 11 Fluent Card)
    // =========================================================================================
    private static JComponent createOperationTileCard(
            CatalogueOperationItem item,
            CatalogueOperationItem[] selectedRef,
            ThemePalette[] paletteRef,
            Runnable onSelect
    ) {
        JPanel card = new JPanel() {
            private boolean hovered = false;
            {
                setOpaque(false);
                setPreferredSize(new Dimension(255, 118));
                setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                addMouseListener(new MouseAdapter() {
                    @Override public void mouseEntered(MouseEvent e) { hovered = true; repaint(); }
                    @Override public void mouseExited(MouseEvent e) { hovered = false; repaint(); }
                    @Override public void mouseClicked(MouseEvent e) {
                        selectedRef[0] = item;
                        onSelect.run();
                    }
                });
            }

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                enableQualityRendering(g2);
                ThemePalette p = paletteRef[0];
                boolean isSelected = item.equals(selectedRef[0]);
                int w = getWidth();
                int h = getHeight();

                Color bg = isSelected ? p.bgCardSelected() : hovered ? p.bgCardHover() : p.bgCard();
                Color border = isSelected ? p.borderActive() : hovered ? p.accentPrimary() : p.borderSubtle();

                g2.setColor(bg);
                g2.fill(new RoundRectangle2D.Double(1, 1, w - 3, h - 3, 16, 16));
                g2.setColor(border);
                g2.setStroke(new BasicStroke(isSelected ? 2.0f : 1.0f));
                g2.draw(new RoundRectangle2D.Double(1, 1, w - 3, h - 3, 16, 16));

                // Left Accent Stripe on Selected Card
                Color domainColor = colorForCategory(item.descriptor().categoryId(), p);
                g2.setColor(domainColor);
                g2.fill(new RoundRectangle2D.Double(10, 14, 36, 24, 8, 8));
                g2.setColor(Color.WHITE);
                g2.setFont(new Font(FONT_UI, Font.BOLD, 10));
                String shortTag = shortBadgeForCategory(item.descriptor().categoryId());
                FontMetrics fmTag = g2.getFontMetrics();
                g2.drawString(shortTag, 10 + (36 - fmTag.stringWidth(shortTag)) / 2, 14 + 16);

                // Profile & Support Level Pill Badges (Top Right)
                SupportLevel sup = item.primarySupportLevel();
                Color supColor = switch (sup) {
                    case FULL -> p.badgeFull();
                    case LIMITED, EXPERIMENTAL -> p.badgeLimited();
                    case READ_ONLY -> p.badgeReadOnly();
                    case PARTIAL_RECOVERY, UNSUPPORTED -> p.badgeRecovery();
                };
                String pillText = item.minimumProfile().name() + " • " + sup.name();
                g2.setFont(new Font(FONT_MONO, Font.BOLD, 10));
                int pillW = g2.getFontMetrics().stringWidth(pillText) + 14;
                int pillX = w - pillW - 12;
                g2.setColor(blend(supColor, bg, 0.22f));
                g2.fill(new RoundRectangle2D.Double(pillX, 14, pillW, 20, 10, 10));
                g2.setColor(supColor);
                g2.draw(new RoundRectangle2D.Double(pillX, 14, pillW, 20, 10, 10));
                g2.drawString(pillText, pillX + 7, 28);

                // Title
                g2.setColor(p.textPrimary());
                g2.setFont(new Font(FONT_UI, Font.BOLD, 13));
                String title = ellipsize(item.descriptor().title(), g2.getFontMetrics(), w - 24);
                g2.drawString(title, 12, 58);

                // Summary (2 lines)
                g2.setColor(p.textMuted());
                g2.setFont(new Font(FONT_UI, Font.PLAIN, 11));
                String summary = ellipsize(item.descriptor().shortSummary(), g2.getFontMetrics(), w - 24);
                g2.drawString(summary, 12, 78);

                // Operation ID footer
                g2.setColor(p.accentPrimary());
                g2.setFont(new Font(FONT_MONO, Font.PLAIN, 10));
                g2.drawString(item.descriptor().operationId(), 12, h - 12);

                g2.dispose();
            }
        };
        return card;
    }

    // =========================================================================================
    // Modern Styled In-App Module Manager Modal Table Dialog
    // =========================================================================================
    private static void showModernModuleManagerDialog(JFrame owner, ThemePalette p) {
        ModuleDependencyResolver resolver = new ModuleDependencyResolver();
        OfficialCatalogueSeeder.populateOfficialCatalogue(resolver);

        String[] cols = {"Package ID", "Kind", "Display Name", "Version", "Channel", "Isolation Sandbox", "Profiles"};
        DefaultTableModel model = new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        };
        for (ModuleManifest m : resolver.catalogueById().values()) {
            model.addRow(new Object[]{
                    m.moduleId(),
                    m.kind(),
                    m.displayName(),
                    m.version(),
                    m.channel(),
                    m.executionMode(),
                    m.profiles().isEmpty() ? "[OPT-IN CUSTOMIZED]" : m.profiles().toString()
            });
        }

        JTable table = new JTable(model);
        table.setRowHeight(26);
        table.setFont(new Font(FONT_MONO, Font.PLAIN, 12));
        table.getTableHeader().setFont(new Font(FONT_UI, Font.BOLD, 12));
        table.setBackground(p.bgCard());
        table.setForeground(p.textPrimary());
        table.setGridColor(p.borderSubtle());
        table.setSelectionBackground(p.accentPrimary());
        table.setSelectionForeground(Color.WHITE);

        JDialog dialog = new JDialog(owner, "Convert It In-App Module Manager — 34 Ed25519-Verified Packages (8 Shared Engines + 26 Modules)", true);
        dialog.setSize(new Dimension(1120, 560));
        dialog.setLocationRelativeTo(owner);

        JPanel content = new JPanel(new BorderLayout(10, 10));
        content.setBackground(p.bgPrimary());
        content.setBorder(new EmptyBorder(16, 16, 16, 16));

        JLabel banner = new JLabel("All 24 STABLE Modules (BASIC / PRO / MASTER) + 8 Shared Processing Engines + 2 Opt-In BETA Modules");
        banner.setFont(new Font(FONT_UI, Font.BOLD, 14));
        banner.setForeground(p.textPrimary());
        content.add(banner, BorderLayout.NORTH);
        content.add(new JScrollPane(table), BorderLayout.CENTER);

        dialog.setContentPane(content);
        dialog.setVisible(true);
    }

    // =========================================================================================
    // Built-In Demo Fixture Factory (Creates a real valid file for any selected operation)
    // =========================================================================================
    private static Path createDemoFixtureForOperation(String opId, Path scratchSessionRoot) throws Exception {
        Path demoDir = scratchSessionRoot.resolve("demo-inputs");
        Files.createDirectories(demoDir);

        if (opId.contains("pdf") || opId.contains("ocr")) {
            Path p = demoDir.resolve("demo-document.pdf");
            var pdfEng = new org.convertit.modules.basic.engines.BasicSharedEngines.DefaultPdfDocumentEngine();
            Files.write(p, pdfEng.buildValidPdfFromTextPages(
                    List.of("Convert It v1.0.0 Sample PDF Page 1", "Contains SECRET & CONFIDENTIAL tokens for redaction test."), ""
            ));
            return p;
        }
        if (opId.contains("word") || opId.contains("ebook")) {
            Path p = demoDir.resolve("demo-contract.docx");
            var offEng = new org.convertit.modules.basic.engines.BasicSharedEngines.DefaultOfficeDocumentEngine();
            Files.write(p, offEng.createDocxPackage("Convert It Architecture Brief",
                    List.of("100% Offline Document Processing.", "Zero Persistent Operation History.")));
            return p;
        }
        if (opId.contains("sheet") || opId.contains("tabular")) {
            Path p = demoDir.resolve("demo-dataset.csv");
            Files.writeString(p, "id,module,profile,status\n1,mod.pdf.core,BASIC,VERIFIED\n2,mod.sci.specialist,MASTER,VERIFIED\n",
                    StandardCharsets.UTF_8);
            return p;
        }
        if (opId.contains("archive.extract")) {
            Path p = demoDir.resolve("demo-bundle.zip");
            var arcEng = new org.convertit.modules.basic.engines.BasicSharedEngines.DefaultArchiveExtractionEngine();
            try (var out = Files.newOutputStream(p)) {
                arcEng.createZipArchive(Map.of(
                        "readme.md", "# Extracted from Convert It Demo ZIP\n".getBytes(StandardCharsets.UTF_8),
                        "config.json", "{\"offline\":true}\n".getBytes(StandardCharsets.UTF_8)
                ), out);
            }
            return p;
        }
        if (opId.contains("sqlite")) {
            Path p = demoDir.resolve("demo-database.sqlite");
            java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(4096).order(java.nio.ByteOrder.BIG_ENDIAN);
            b.put(0, "SQLite format 3\0".getBytes(StandardCharsets.US_ASCII));
            b.putShort(16, (short) 4096).putInt(28, 1).putInt(56, 1);
            byte[] ddl = "CREATE TABLE documents (id INTEGER PRIMARY KEY, title TEXT)".getBytes(StandardCharsets.US_ASCII);
            for (int i = 0; i < ddl.length; i++) b.put(120 + i, ddl[i]);
            Files.write(p, b.array());
            return p;
        }
        if (opId.contains("binary.inspect")) {
            Path p = demoDir.resolve("demo-binary.elf");
            byte[] elf = new byte[64];
            elf[0] = 0x7F; elf[1] = 'E'; elf[2] = 'L'; elf[3] = 'F'; elf[4] = 2; elf[5] = 1; elf[18] = 0x3E;
            Files.write(p, elf);
            return p;
        }
        if (opId.contains("dicom")) {
            Path p = demoDir.resolve("demo-patient-scan.dcm");
            Files.writeString(p,
                    "DICM\nPatientName=John_Demo_Patient_991\nPatientID=MRN_554433\nInstitutionName=City_Clinic\nModality=CT\n",
                    StandardCharsets.ISO_8859_1);
            return p;
        }
        if (opId.contains("cad")) {
            Path p = demoDir.resolve("demo-mesh.stl");
            Files.writeString(p,
                    "solid DemoMesh\n  facet normal 0 0 1\n    outer loop\n      vertex 0 0 0\n      vertex 10 0 0\n      vertex 0 10 0\n    endloop\n  endfacet\nendsolid DemoMesh\n",
                    StandardCharsets.UTF_8);
            return p;
        }
        if (opId.contains("gis")) {
            Path p = demoDir.resolve("demo-coords.geojson");
            Files.writeString(p, "{\"type\":\"FeatureCollection\",\"coordinates\":[77.2090, 28.6139]}", StandardCharsets.UTF_8);
            return p;
        }
        if (opId.contains("workflow")) {
            Path p = demoDir.resolve("demo-pipeline.citflow");
            Files.writeString(p,
                    "{\"schemaVersion\": 1, \"workflowId\": \"demo-wf\", \"nodes\": [{\"nodeId\":\"n1\",\"operationId\":\"op.pdf.merge\"}], \"edges\": []}",
                    StandardCharsets.UTF_8);
            return p;
        }
        Path p = demoDir.resolve("demo-sample.txt");
        Files.writeString(p, "Convert It v1.0.0 Offline Sample Payload (%PDF-1.7 embedded marker)", StandardCharsets.UTF_8);
        return p;
    }

    // =========================================================================================
    // UI Painting & Styling Helpers
    // =========================================================================================
    private static final class RoundedCardPanel extends JPanel {
        private final ThemePalette[] paletteRef;
        private final int radius;

        private RoundedCardPanel(ThemePalette[] paletteRef, int radius) {
            this.paletteRef = paletteRef;
            this.radius = radius;
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            enableQualityRendering(g2);
            ThemePalette p = paletteRef[0];
            g2.setColor(p.bgCard());
            g2.fill(new RoundRectangle2D.Double(0, 0, getWidth() - 1, getHeight() - 1, radius, radius));
            g2.setColor(p.borderSubtle());
            g2.draw(new RoundRectangle2D.Double(0, 0, getWidth() - 1, getHeight() - 1, radius, radius));
            g2.dispose();
            super.paintComponent(g);
        }
    }

    private static JButton createModernButton(String text, boolean primaryAccent, ThemePalette[] paletteRef) {
        JButton btn = new JButton(text) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                enableQualityRendering(g2);
                ThemePalette p = paletteRef[0];
                boolean hover = getModel().isRollover() && isEnabled();
                Color fill;
                Color fg;
                if (!isEnabled()) {
                    fill = p.bgSecondary();
                    fg = p.textMuted();
                } else if (primaryAccent) {
                    fill = hover ? p.accentHover() : p.accentPrimary();
                    fg = p.accentPrimary().getRed() > 200 ? Color.BLACK : Color.WHITE;
                } else {
                    fill = hover ? p.bgCardHover() : p.bgCard();
                    fg = p.textPrimary();
                }
                g2.setColor(fill);
                g2.fill(new RoundRectangle2D.Double(0, 0, getWidth() - 1, getHeight() - 1, 10, 10));
                g2.setColor(primaryAccent && isEnabled() ? fill : p.borderSubtle());
                g2.draw(new RoundRectangle2D.Double(0, 0, getWidth() - 1, getHeight() - 1, 10, 10));
                setForeground(fg);
                g2.dispose();
                super.paintComponent(g);
            }
        };
        btn.setUI(new BasicButtonUI());
        btn.setOpaque(false);
        btn.setContentAreaFilled(false);
        btn.setBorderPainted(false);
        btn.setFocusPainted(false);
        btn.setFont(new Font(FONT_UI, Font.BOLD, 12));
        btn.setBorder(new EmptyBorder(8, 14, 8, 14));
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return btn;
    }

    private static void styleModernScrollBar(JScrollPane scrollPane, ThemePalette[] paletteRef) {
        scrollPane.getVerticalScrollBar().setPreferredSize(new Dimension(10, 0));
        scrollPane.getVerticalScrollBar().setUI(new BasicScrollBarUI() {
            @Override
            protected void configureScrollBarColors() {
                this.thumbColor = paletteRef[0].borderSubtle();
                this.trackColor = paletteRef[0].bgPrimary();
            }
            @Override protected JButton createDecreaseButton(int orientation) { return zeroButton(); }
            @Override protected JButton createIncreaseButton(int orientation) { return zeroButton(); }
            private JButton zeroButton() {
                JButton b = new JButton();
                b.setPreferredSize(new Dimension(0, 0));
                return b;
            }
        });
    }

    private static Color colorForCategory(String catId, ThemePalette p) {
        if (catId == null) return p.accentPrimary();
        return switch (catId) {
            case "cat.pdf" -> new Color(0xEF4444);
            case "cat.office" -> new Color(0x3B82F6);
            case "cat.archive" -> new Color(0xF59E0B);
            case "cat.data" -> new Color(0x10B981);
            case "cat.media" -> new Color(0xEC4899);
            case "cat.security" -> new Color(0x8B5CF6);
            case "cat.dev", "cat.database" -> new Color(0x06B6D4);
            case "cat.cad_gis", "cat.scientific" -> new Color(0x14B8A6);
            default -> p.accentPrimary();
        };
    }

    private static String shortBadgeForCategory(String catId) {
        if (catId == null) return "TOOL";
        return switch (catId) {
            case "cat.pdf" -> "PDF";
            case "cat.office" -> "DOC";
            case "cat.archive" -> "ZIP";
            case "cat.data" -> "DATA";
            case "cat.media" -> "AV";
            case "cat.security" -> "SEC";
            case "cat.analysis" -> "DIFF";
            case "cat.automation" -> "DAG";
            case "cat.dev" -> "BIN";
            case "cat.database" -> "SQL";
            case "cat.cad_gis" -> "3D";
            case "cat.scientific" -> "SCI";
            case "cat.recovery" -> "REC";
            default -> "MOD";
        };
    }

    private static String ellipsize(String text, FontMetrics fm, int maxWidth) {
        if (text == null || fm.stringWidth(text) <= maxWidth) return text == null ? "" : text;
        String dots = "...";
        int avail = maxWidth - fm.stringWidth(dots);
        int len = text.length();
        while (len > 0 && fm.stringWidth(text.substring(0, len)) > avail) {
            len--;
        }
        return text.substring(0, Math.max(0, len)) + dots;
    }

    private static Color blend(Color a, Color b, float ratioA) {
        float ratioB = 1.0f - ratioA;
        int r = Math.min(255, Math.round(a.getRed() * ratioA + b.getRed() * ratioB));
        int g = Math.min(255, Math.round(a.getGreen() * ratioA + b.getGreen() * ratioB));
        int bl = Math.min(255, Math.round(a.getBlue() * ratioA + b.getBlue() * ratioB));
        return new Color(r, g, bl);
    }

    private static void enableQualityRendering(Graphics2D g2) {
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
        g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    }
}
