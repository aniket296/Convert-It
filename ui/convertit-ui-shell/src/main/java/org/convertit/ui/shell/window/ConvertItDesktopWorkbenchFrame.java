package org.convertit.ui.shell.window;

import org.convertit.core.services.detection.FormatDetectionService;
import org.convertit.core.services.orchestrator.AdaptiveResourceGovernor;
import org.convertit.core.services.orchestrator.JobOrchestratorService;
import org.convertit.core.services.security.TransientCredentialService;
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
import org.convertit.sdk.api.io.InputSource;
import org.convertit.sdk.api.manifest.InstallationProfile;
import org.convertit.sdk.api.manifest.ModuleManifest;
import org.convertit.sdk.api.manifest.ReleaseChannel;
import org.convertit.sdk.api.operation.OperationHandler;
import org.convertit.sdk.api.options.OptionValues;
import org.convertit.sdk.api.result.OperationResult;
import org.convertit.ui.shell.ConvertItShellLauncher;
import org.convertit.ui.shell.catalogue.CatalogueOperationItem;
import org.convertit.ui.shell.catalogue.ModuleAvailabilityStatus;
import org.convertit.ui.shell.theme.AppTheme;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.GridLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Interactive Desktop GUI Workbench Window for Convert It v1.0.0
 * ({@code REQ-GUI-001} – {@code REQ-GUI-008}).
 *
 * <p>Loads all 26 Official Domain Modules into the searchable Operation Catalogue and provides
 * the interactive 8-Stage Execution Pipeline:
 * {@code 1. Open -> 2. Select Operation -> 3. Select Files -> 4. Configure Options & Transient Password ->
 * 5. Validate -> 6. Process (Staged) -> 7. Preview Output -> 8. Save Output (Collision-Safe)}.
 */
public final class ConvertItDesktopWorkbenchFrame {

    private static final Map<String, OperationHandler> LIVE_HANDLERS_BY_ID = new LinkedHashMap<>();

    private ConvertItDesktopWorkbenchFrame() {
    }

    public static void main(String[] args) throws Exception {
        ConvertItShellLauncher shell = new ConvertItShellLauncher();
        registerAll26ModulesIntoCatalogue(shell);

        if (GraphicsEnvironment.isHeadless() || (args.length > 0 && "--verify-launch".equals(args[0]))) {
            try (shell) {
                int count = shell.catalogueService().listAll().size();
                System.out.println("CONVERT_IT_DESKTOP_WORKBENCH_READY: Loaded " + count
                        + " live operations across all 26 modules (100% offline, zero history).");
            }
            return;
        }

        Path scratchRoot = Path.of(System.getProperty("java.io.tmpdir"), "ConvertItScratch");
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
        frame.setSize(new Dimension(1260, 780));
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

        final List<Path> selectedInputFiles = new ArrayList<>();
        final List<Path> latestStagedArtifacts = new ArrayList<>();
        final JobOrchestratorService.CompletedJobSession[] activeStagedSession = {null};

        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        // Top Bar: Search, Installed-Only Filter, Theme Switcher, Module Manager, New Window & Sanitized Diagnostics
        JPanel topBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        JTextField searchField = new JTextField(22);
        JCheckBox installedOnlyCheck = new JCheckBox("Show Installed Only", false);
        JComboBox<AppTheme> themeBox = new JComboBox<>(AppTheme.values());
        JButton modMgrBtn = new JButton("Module Manager (26 Modules)");
        JButton newWinBtn = new JButton("New Workspace Window");
        JButton diagBtn = new JButton("Sanitized Diagnostics");

        topBar.add(new JLabel("Search Catalogue:"));
        topBar.add(searchField);
        topBar.add(installedOnlyCheck);
        topBar.add(new JLabel("Theme:"));
        topBar.add(themeBox);
        topBar.add(modMgrBtn);
        topBar.add(newWinBtn);
        topBar.add(diagBtn);
        root.add(topBar, BorderLayout.NORTH);

        // Left: Searchable Operation Catalogue List
        DefaultListModel<CatalogueOperationItem> listModel = new DefaultListModel<>();
        JList<CatalogueOperationItem> opList = new JList<>(listModel);
        opList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        opList.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        opList.setCellRenderer((list, item, index, isSelected, cellHasFocus) -> {
            String text = String.format(
                    "[%s | %s] %s (%s)",
                    item.minimumProfile().name(),
                    item.primarySupportLevel().name(),
                    item.descriptor().title(),
                    item.descriptor().operationId()
            );
            JLabel lbl = new JLabel(text);
            lbl.setOpaque(true);
            lbl.setFont(list.getFont());
            lbl.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
            if (isSelected) {
                lbl.setBackground(new Color(47, 129, 247));
                lbl.setForeground(Color.WHITE);
            } else {
                lbl.setBackground(list.getBackground());
                lbl.setForeground(list.getForeground());
            }
            return lbl;
        });

        // Right: Tabbed Workspace (Tab 1: 8-Stage Execution Workbench, Tab 2: Offline Help & Support Matrix)
        JTabbedPane rightTabs = new JTabbedPane();

        // --- Tab 1: Interactive 8-Stage Execution Workbench ---
        JPanel workbenchPanel = new JPanel(new BorderLayout(8, 8));
        workbenchPanel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JPanel controlsGrid = new JPanel(new GridLayout(3, 1, 6, 6));

        // Row 1: Stage 3 Input File Selection
        JPanel inputRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        JButton addFilesBtn = new JButton("Stage 3: Select Input File(s)...");
        JButton clearFilesBtn = new JButton("Clear Inputs");
        JLabel filesSelectedLabel = new JLabel("0 files selected (Read-Only Source Mode)");
        inputRow.add(addFilesBtn);
        inputRow.add(clearFilesBtn);
        inputRow.add(filesSelectedLabel);

        // Row 2: Stage 4 Options & Transient Password
        JPanel optionRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        JTextField optionKeyField = new JTextField("", 12);
        JTextField optionValField = new JTextField("", 14);
        JPasswordField transientPasswordField = new JPasswordField(12);
        optionRow.add(new JLabel("Stage 4 Option Key:"));
        optionRow.add(optionKeyField);
        optionRow.add(new JLabel("Value:"));
        optionRow.add(optionValField);
        optionRow.add(new JLabel("Transient Password (Zeroized):"));
        optionRow.add(transientPasswordField);

        // Row 3: Stage 5-8 Execute, Preview & Save Output
        JPanel actionRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        JButton runStagedBtn = new JButton("Stage 5 & 6: Validate & Process to Staging");
        JButton saveOutputBtn = new JButton("Stage 8: Save Staged Output (Collision-Safe)...");
        saveOutputBtn.setEnabled(false);
        JLabel stageStatusLabel = new JLabel("Status: Stage 1 (Ready at Operation Catalogue)");
        actionRow.add(runStagedBtn);
        actionRow.add(saveOutputBtn);
        actionRow.add(stageStatusLabel);

        controlsGrid.add(inputRow);
        controlsGrid.add(optionRow);
        controlsGrid.add(actionRow);
        workbenchPanel.add(controlsGrid, BorderLayout.NORTH);

        JTextArea previewArea = new JTextArea();
        previewArea.setEditable(false);
        previewArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        previewArea.setLineWrap(true);
        previewArea.setWrapStyleWord(true);
        previewArea.setText("Stage 7 Read-Only Staging Preview & Diagnostics Pane\n"
                + "----------------------------------------------------\n"
                + "1. Select any operation from the left catalogue (28 operations across 26 modules).\n"
                + "2. Click 'Stage 3: Select Input File(s)...' to add one or more files (opened strictly READ-ONLY).\n"
                + "3. Click 'Stage 5 & 6: Validate & Process to Staging' to execute offline into isolated scratch staging.\n"
                + "4. Preview the staged output here before clicking 'Stage 8: Save Staged Output'.\n");
        workbenchPanel.add(new JScrollPane(previewArea), BorderLayout.CENTER);

        // --- Tab 2: Contextual Offline Help & Support Level Matrix ---
        JTextArea helpArea = new JTextArea();
        helpArea.setEditable(false);
        helpArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        helpArea.setLineWrap(true);
        helpArea.setWrapStyleWord(true);

        rightTabs.addTab("8-Stage Operation Pipeline & Staging Preview", workbenchPanel);
        rightTabs.addTab("Offline Help & Format Support Matrix", new JScrollPane(helpArea));

        // Wire Event Handlers
        Runnable refreshCatalogue = () -> {
            List<CatalogueOperationItem> matches = shell.catalogueService().search(
                    searchField.getText(), null, null, installedOnlyCheck.isSelected()
            );
            listModel.clear();
            for (CatalogueOperationItem item : matches) {
                listModel.addElement(item);
            }
            if (!matches.isEmpty()) {
                opList.setSelectedIndex(0);
                helpArea.setText(shell.helpService().renderOperationHelpMarkdown(matches.get(0)));
            } else {
                helpArea.setText("No matching operations found.");
            }
        };

        opList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                CatalogueOperationItem sel = opList.getSelectedValue();
                if (sel != null) {
                    helpArea.setText(shell.helpService().renderOperationHelpMarkdown(sel));
                    stageStatusLabel.setText("Status: Stage 2 Selected '" + sel.descriptor().title() + "'");
                    if (!sel.descriptor().options().isEmpty()) {
                        var firstOpt = sel.descriptor().options().get(0);
                        optionKeyField.setText(firstOpt.key());
                        optionValField.setText(String.valueOf(firstOpt.defaultValue()));
                    } else {
                        optionKeyField.setText("");
                        optionValField.setText("");
                    }
                }
            }
        });

        addFilesBtn.addActionListener(e -> {
            JFileChooser chooser = new JFileChooser();
            chooser.setMultiSelectionEnabled(true);
            chooser.setDialogTitle("Select Input File(s) — Opened Strictly Read-Only (REQ-SAF-001)");
            if (chooser.showOpenDialog(frame) == JFileChooser.APPROVE_OPTION) {
                for (File f : chooser.getSelectedFiles()) {
                    selectedInputFiles.add(f.toPath());
                }
                filesSelectedLabel.setText(selectedInputFiles.size() + " file(s) selected [READ-ONLY]");
                stageStatusLabel.setText("Status: Stage 3 (" + selectedInputFiles.size() + " input file(s) ready)");
            }
        });

        clearFilesBtn.addActionListener(e -> {
            selectedInputFiles.clear();
            filesSelectedLabel.setText("0 files selected (Read-Only Source Mode)");
            stageStatusLabel.setText("Status: Stage 2 (Inputs cleared)");
        });

        runStagedBtn.addActionListener(e -> {
            CatalogueOperationItem sel = opList.getSelectedValue();
            if (sel == null) {
                JOptionPane.showMessageDialog(frame, "Please select an operation from the left catalogue first.");
                return;
            }
            if (selectedInputFiles.isEmpty()) {
                JOptionPane.showMessageDialog(frame, "Please select at least one input file in Stage 3.");
                return;
            }
            OperationHandler handler = LIVE_HANDLERS_BY_ID.get(sel.descriptor().operationId());
            if (handler == null) {
                JOptionPane.showMessageDialog(frame, "Operation handler not bound: " + sel.descriptor().operationId());
                return;
            }

            if (sel.descriptor().requiresConfirmation()) {
                int ans = JOptionPane.showConfirmDialog(
                        frame,
                        "Operation '" + sel.descriptor().title() + "' performs irreversible content redaction/modification.\n"
                                + "Original input files remain read-only; output is staged. Proceed?",
                        "Confirm Irreversible Action (REQ-SAF-004)",
                        JOptionPane.YES_NO_OPTION
                );
                if (ans != JOptionPane.YES_OPTION) return;
            }

            try {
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

                // Extract transient password char[] and immediately wipe the UI password field (REQ-SAF-010)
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
                previewText.append("=== STAGE 7: STAGED EXECUTION RESULT & PREVIEW ===\n");
                previewText.append("Operation:  ").append(sel.descriptor().title()).append(" (").append(sel.descriptor().operationId()).append(")\n");
                previewText.append("Job State:  ").append(completed.finalState()).append("\n");
                previewText.append("Result:     ").append(completed.result()).append("\n");
                previewText.append("Transient Passwords Zeroized: true (REQ-SAF-010)\n");
                previewText.append("Staged Artifacts Count: ").append(latestStagedArtifacts.size()).append("\n\n");

                if (!latestStagedArtifacts.isEmpty()) {
                    Path firstArtifact = latestStagedArtifacts.get(0);
                    previewText.append("--- Preview of Staged Artifact: ").append(firstArtifact.getFileName()).append(" ---\n");
                    byte[] sampleBytes = Files.readAllBytes(firstArtifact);
                    String snippet = new String(sampleBytes, 0, Math.min(sampleBytes.length, 4096), StandardCharsets.UTF_8);
                    previewText.append(snippet).append("\n");
                    saveOutputBtn.setEnabled(true);
                    stageStatusLabel.setText("Status: Stage 7 (Previewing Staged Output — Ready to Save)");
                } else {
                    saveOutputBtn.setEnabled(false);
                    stageStatusLabel.setText("Status: Stage 6 Completed with Failure/No Artifacts");
                }
                previewArea.setText(previewText.toString());
                previewArea.setCaretPosition(0);
            } catch (Exception ex) {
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
                    stageStatusLabel.setText("Status: Stage 8 Committed to " + committed.getFileName());
                    JOptionPane.showMessageDialog(frame,
                            "Successfully saved output (collision-safe) to:\n" + committed.toAbsolutePath(),
                            "Stage 8: Output Saved", JOptionPane.INFORMATION_MESSAGE);
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(frame, "Failed to save output: " + ex.getMessage(),
                            "Save Error", JOptionPane.ERROR_MESSAGE);
                }
            }
        });

        modMgrBtn.addActionListener(e -> {
            ModuleDependencyResolver resolver = new ModuleDependencyResolver();
            OfficialCatalogueSeeder.populateOfficialCatalogue(resolver);
            StringBuilder sb = new StringBuilder("=== CONVERT IT IN-APP MODULE MANAGER (34 Official Packages) ===\n\n");
            for (ModuleManifest m : resolver.catalogueById().values()) {
                sb.append(String.format("%-38s | %-13s | %-6s | %-16s | Profiles: %s%n",
                        m.moduleId(), m.kind(), m.channel(), m.executionMode(), m.profiles()));
            }
            JTextArea area = new JTextArea(sb.toString(), 24, 95);
            area.setEditable(false);
            area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
            JOptionPane.showMessageDialog(frame, new JScrollPane(area),
                    "In-App Module Manager — 8 Shared Engines & 26 Domain Modules", JOptionPane.INFORMATION_MESSAGE);
        });

        searchField.addActionListener(e -> refreshCatalogue.run());
        installedOnlyCheck.addActionListener(e -> refreshCatalogue.run());
        themeBox.addActionListener(e -> {
            AppTheme selected = (AppTheme) themeBox.getSelectedItem();
            if (selected != null) {
                shell.themeManager().setActiveTheme(selected);
                Color bg = Color.decode(selected.backgroundHex());
                Color fg = Color.decode(selected.foregroundHex());
                opList.setBackground(bg);
                opList.setForeground(fg);
                previewArea.setBackground(bg);
                previewArea.setForeground(fg);
                helpArea.setBackground(bg);
                helpArea.setForeground(fg);
            }
        });
        newWinBtn.addActionListener(e ->
                buildMainWindow(shell, scratchService, orchestrator, formatDetector, false).setVisible(true));
        diagBtn.addActionListener(e -> {
            String report = shell.diagnosticsExporter().buildPreviewableReport(
                    List.copyOf(LIVE_HANDLERS_BY_ID.keySet())
            );
            JOptionPane.showMessageDialog(frame, new JScrollPane(new JTextArea(report, 18, 70)),
                    "Sanitized Diagnostic Report Preview (REQ-PRV-007 — Paths Automatically Redacted)",
                    JOptionPane.INFORMATION_MESSAGE);
        });

        JSplitPane splitPane = new JSplitPane(
                JSplitPane.HORIZONTAL_SPLIT,
                new JScrollPane(opList),
                rightTabs
        );
        splitPane.setDividerLocation(460);
        root.add(splitPane, BorderLayout.CENTER);

        JLabel footer = new JLabel(
                "8-Stage Workflow: 1. Open -> 2. Select Operation -> 3. Select Files [READ-ONLY] -> 4. Configure -> 5. Validate -> 6. Process (Staged) -> 7. Preview -> 8. Save Output (100% Offline | Zero Operation History)"
        );
        root.add(footer, BorderLayout.SOUTH);

        refreshCatalogue.run();
        themeBox.setSelectedItem(AppTheme.DARK_PRIMER);
        frame.setContentPane(root);
        return frame;
    }
}
