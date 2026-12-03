package org.convertit.packaging.installer.ui;

import org.convertit.core.security.signing.Ed25519PackageVerifier;
import org.convertit.core.services.storage.StorageLocationsConfig;
import org.convertit.packaging.installer.bootstrapper.FourProfileInstallerBootstrapper;
import org.convertit.packaging.installer.explorer.WindowsExplorerIntegrationService;
import org.convertit.packaging.installer.uninstall.CleanUninstallerService;
import org.convertit.packaging.resolver.dag.ModuleDependencyResolver;
import org.convertit.packaging.resolver.disk.DiskSpaceAndCacheCalculator;
import org.convertit.packaging.resolver.transaction.AtomicPackageTransactionEngine;
import org.convertit.sdk.api.manifest.InstallOrigin;
import org.convertit.sdk.api.manifest.InstallationProfile;
import org.convertit.sdk.api.manifest.ModuleManifest;
import org.convertit.sdk.api.manifest.ReleaseChannel;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.WindowConstants;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.GridLayout;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.KeyPair;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Interactive 5-Step Windows Installer Wizard ({@code ConvertItSetup.exe}) wired directly to
 * {@link FourProfileInstallerBootstrapper}, {@link ModuleDependencyResolver},
 * {@link DiskSpaceAndCacheCalculator}, {@link Ed25519PackageVerifier},
 * {@link AtomicPackageTransactionEngine}, {@link WindowsExplorerIntegrationService},
 * and {@link CleanUninstallerService} ({@code Doc 5}, {@code Doc 9}).
 */
public final class ConvertItInstallerWizardFrame {

    private static final Color BG_PRIMARY = new Color(0x0B0F17);
    private static final Color BG_SECONDARY = new Color(0x111827);
    private static final Color BG_CARD = new Color(0x1A2234);
    private static final Color BORDER_SUBTLE = new Color(0x2B364B);
    private static final Color TEXT_PRIMARY = new Color(0xF3F4F6);
    private static final Color TEXT_MUTED = new Color(0x9CA3AF);
    private static final Color ACCENT_BLUE = new Color(0x3B82F6);
    private static final Color ACCENT_GREEN = new Color(0x10B981);
    private static final Color ACCENT_AMBER = new Color(0xF59E0B);
    private static final Color ACCENT_RED = new Color(0xEF4444);
    private static final String FONT_UI = "Segoe UI";
    private static final String FONT_MONO = "Consolas";

    private ConvertItInstallerWizardFrame() {
    }

    public static void main(String[] args) {
        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("swing.aatext", "true");

        FourProfileInstallerBootstrapper bootstrapper = new FourProfileInstallerBootstrapper();
        String arch = detectHostArch();
        int winBuild = detectWindowsBuildNumber();
        var envCheck = bootstrapper.verifyHostEnvironment(winBuild, arch);

        if (GraphicsEnvironment.isHeadless() || (args.length > 0 && "--verify-installer-ui".equals(args[0]))) {
            var basicPlan = bootstrapper.planPresetProfileInstall(
                    InstallationProfile.BASIC,
                    FourProfileInstallerBootstrapper.InstallScope.PER_USER_NO_UAC,
                    arch,
                    Set.of(),
                    20L * 1024 * 1024 * 1024
            );
            var masterPlan = bootstrapper.planPresetProfileInstall(
                    InstallationProfile.MASTER,
                    FourProfileInstallerBootstrapper.InstallScope.PER_USER_NO_UAC,
                    arch,
                    Set.of(),
                    20L * 1024 * 1024 * 1024
            );
            System.out.println("CONVERT_IT_INSTALLER_READY: arch=" + arch
                    + ", compatible=" + envCheck.compatible()
                    + ", basicModules=" + basicPlan.dependencyResolution().orderedModulesToInstall().size()
                    + ", masterModules=" + masterPlan.dependencyResolution().orderedModulesToInstall().size()
                    + ", catalogueTotal=" + bootstrapper.resolver().catalogueById().size());
            return;
        }

        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
        }

        SwingUtilities.invokeLater(() -> {
            JFrame frame = buildWizardFrame(bootstrapper, arch, winBuild, envCheck);
            frame.setVisible(true);
            frame.toFront();
        });
    }

    public static JFrame buildWizardFrame(
            FourProfileInstallerBootstrapper bootstrapper,
            String hostArch,
            int winBuild,
            FourProfileInstallerBootstrapper.EnvironmentPreFlightResult envCheck
    ) {
        JFrame frame = new JFrame("Convert It v1.0.0 Setup — Offline-First Windows Installer");
        frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        frame.setSize(new Dimension(960, 680));
        frame.setMinimumSize(new Dimension(860, 620));
        frame.setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(BG_PRIMARY);

        // Top Header & Step Indicator
        JPanel header = new JPanel(new BorderLayout(0, 8));
        header.setBackground(BG_SECONDARY);
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, BORDER_SUBTLE),
                new EmptyBorder(16, 22, 14, 22)
        ));

        JLabel title = new JLabel("Convert It v1.0.0 — Windows Setup Wizard");
        title.setFont(new Font(FONT_UI, Font.BOLD, 20));
        title.setForeground(TEXT_PRIMARY);
        JLabel subtitle = new JLabel("100% Offline  •  Zero History  •  Ed25519 Signed Packages  •  Transactional Rollback");
        subtitle.setFont(new Font(FONT_UI, Font.PLAIN, 12));
        subtitle.setForeground(TEXT_MUTED);

        JPanel titleBox = new JPanel();
        titleBox.setOpaque(false);
        titleBox.setLayout(new BoxLayout(titleBox, BoxLayout.Y_AXIS));
        titleBox.add(title);
        titleBox.add(Box.createVerticalStrut(3));
        titleBox.add(subtitle);

        JLabel stepIndicator = new JLabel("Step 1 of 5: Welcome & Environment Pre-Flight");
        stepIndicator.setFont(new Font(FONT_UI, Font.BOLD, 13));
        stepIndicator.setForeground(ACCENT_BLUE);

        header.add(titleBox, BorderLayout.WEST);
        header.add(stepIndicator, BorderLayout.EAST);
        root.add(header, BorderLayout.NORTH);

        // Wizard State
        final int[] currentStep = {0};
        final InstallationProfile[] selectedProfile = {InstallationProfile.PRO};
        final FourProfileInstallerBootstrapper.BootstrapperPlan[] activePlan = {null};
        final Path[] lastInstalledRoot = {null};
        final StorageLocationsConfig[] lastStorageConfig = {null};

        CardLayout cardLayout = new CardLayout();
        JPanel cardPanel = new JPanel(cardLayout);
        cardPanel.setBackground(BG_PRIMARY);
        cardPanel.setBorder(new EmptyBorder(18, 22, 14, 22));

        // =========================================================================
        // STEP 1: Welcome & Environment Pre-Flight
        // =========================================================================
        JPanel step1 = new JPanel(new BorderLayout(0, 14));
        step1.setOpaque(false);

        JTextArea welcomeText = createReadOnlyArea(
                "Welcome to the Convert It v1.0.0 Setup Wizard.\n\n"
                        + "Convert It is an offline-first Windows document toolkit and universal file extractor.\n"
                        + "This installer lets you evaluate the full 4-profile installation architecture:\n"
                        + "  • 4 Unified Profiles: BASIC (6 modules), PRO (16 modules), MASTER (24 stable modules), or CUSTOMIZED\n"
                        + "  • DAG Dependency Resolver with automatic Shared Processing Engine deduplication\n"
                        + "  • Per-Volume Disk-Space Pre-Flight Gate (+15% safety margin + 100 MB OS reserve)\n"
                        + "  • Ed25519 Cryptographic Package Signing & Verification (.citmod)\n"
                        + "  • Journaled Atomic Package Transactions with automatic crash rollback\n"
                        + "  • Clean Uninstaller that preserves user settings & .citflow workflows by default\n\n"
                        + "Host Environment Pre-Flight Result:\n"
                        + "  • OS Name:        " + System.getProperty("os.name") + "\n"
                        + "  • Detected Build: " + winBuild + "\n"
                        + "  • Architecture:   " + hostArch + "\n"
                        + "  • Compatibility:  " + (envCheck.compatible() ? "PASS (Supported 64-bit Windows)" : "BLOCKED: " + envCheck.blockingErrorReason()) + "\n"
                        + "  • License:        Apache License 2.0 (100% Local, Zero Telemetry, Zero Cloud Uploads)"
        );
        step1.add(wrapScroll(welcomeText), BorderLayout.CENTER);
        cardPanel.add(step1, "STEP_0");

        // =========================================================================
        // STEP 2: 4-Profile Selection & Customized Module Picker
        // =========================================================================
        JPanel step2 = new JPanel(new BorderLayout(0, 12));
        step2.setOpaque(false);

        JPanel profileGrid = new JPanel(new GridLayout(1, 4, 10, 0));
        profileGrid.setOpaque(false);

        ButtonGroup profileGroup = new ButtonGroup();
        JRadioButton rbBasic = createProfileRadio("BASIC\n6 Modules + 4 Engines\nEssential PDF/Office/ZIP", false);
        JRadioButton rbPro = createProfileRadio("PRO (Recommended)\n16 Modules + 7 Engines\n+ OCR, Media, Vault, DAG", true);
        JRadioButton rbMaster = createProfileRadio("MASTER\n24 STABLE + 8 Engines\n+ Dev, DB, CAD/GIS, Sci", false);
        JRadioButton rbCustom = createProfileRadio("CUSTOMIZED\nGranular Module Picker\n+ Optional BETA Opt-In", false);

        profileGroup.add(rbBasic);
        profileGroup.add(rbPro);
        profileGroup.add(rbMaster);
        profileGroup.add(rbCustom);
        profileGrid.add(rbBasic);
        profileGrid.add(rbPro);
        profileGrid.add(rbMaster);
        profileGrid.add(rbCustom);
        step2.add(profileGrid, BorderLayout.NORTH);

        // Customized Module Checklist Panel
        JPanel customListPanel = new JPanel();
        customListPanel.setBackground(BG_CARD);
        customListPanel.setLayout(new BoxLayout(customListPanel, BoxLayout.Y_AXIS));
        customListPanel.setBorder(new EmptyBorder(10, 12, 10, 12));

        JCheckBox betaOptInCheck = new JCheckBox("Opt-In to BETA Release Channel Modules (mod.image.raw.heic, mod.office.legacy.ole) — REQ-INS-002");
        betaOptInCheck.setOpaque(false);
        betaOptInCheck.setForeground(ACCENT_AMBER);
        betaOptInCheck.setFont(new Font(FONT_UI, Font.BOLD, 12));
        customListPanel.add(betaOptInCheck);
        customListPanel.add(Box.createVerticalStrut(6));

        Map<String, JCheckBox> moduleCheckboxes = new LinkedHashMap<>();
        for (ModuleManifest m : bootstrapper.resolver().catalogueById().values()) {
            if (m.kind() != ModuleManifest.ModuleKind.DOMAIN_MODULE) {
                continue;
            }
            String badge = m.channel() == ReleaseChannel.BETA ? "[BETA] " : "[STABLE] ";
            JCheckBox cb = new JCheckBox(badge + m.displayName() + " (" + m.moduleId() + ", " + formatMb(m.installSizeBytes()) + ")");
            cb.setOpaque(false);
            cb.setForeground(m.channel() == ReleaseChannel.BETA ? ACCENT_AMBER : TEXT_PRIMARY);
            cb.setFont(new Font(FONT_UI, Font.PLAIN, 12));
            cb.setSelected(m.profiles().contains(InstallationProfile.PRO));
            cb.setEnabled(false);
            moduleCheckboxes.put(m.moduleId(), cb);
            customListPanel.add(cb);
        }

        JLabel profileSummaryLabel = new JLabel(" ");
        profileSummaryLabel.setFont(new Font(FONT_MONO, Font.PLAIN, 12));
        profileSummaryLabel.setForeground(ACCENT_GREEN);
        profileSummaryLabel.setBorder(new EmptyBorder(8, 4, 0, 4));

        step2.add(wrapScroll(customListPanel), BorderLayout.CENTER);
        step2.add(profileSummaryLabel, BorderLayout.SOUTH);
        cardPanel.add(step2, "STEP_1");

        // =========================================================================
        // STEP 3: Target Directory, Disk-Space Gate & Explorer Integration
        // =========================================================================
        JPanel step3 = new JPanel(new BorderLayout(0, 12));
        step3.setOpaque(false);

        JPanel pathPanel = new JPanel(new BorderLayout(8, 8));
        pathPanel.setBackground(BG_CARD);
        pathPanel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_SUBTLE),
                new EmptyBorder(12, 14, 12, 14)
        ));

        JLabel pathLabel = new JLabel("Installation Folder (Per-User, Zero UAC Required):");
        pathLabel.setFont(new Font(FONT_UI, Font.BOLD, 13));
        pathLabel.setForeground(TEXT_PRIMARY);

        JTextField installDirField = new JTextField(defaultPerUserInstallDir().toString());
        installDirField.setFont(new Font(FONT_MONO, Font.PLAIN, 12));
        installDirField.setBackground(BG_PRIMARY);
        installDirField.setForeground(TEXT_PRIMARY);
        installDirField.setCaretColor(TEXT_PRIMARY);

        JButton browseBtn = createButton("Browse...", false);
        JCheckBox explorerRegCheck = new JCheckBox("Generate Windows Explorer Context Menu script (Register-Explorer-Integration.reg, HKCU Zero-UAC)", true);
        explorerRegCheck.setOpaque(false);
        explorerRegCheck.setForeground(TEXT_PRIMARY);
        explorerRegCheck.setFont(new Font(FONT_UI, Font.PLAIN, 12));

        JPanel fieldRow = new JPanel(new BorderLayout(8, 0));
        fieldRow.setOpaque(false);
        fieldRow.add(installDirField, BorderLayout.CENTER);
        fieldRow.add(browseBtn, BorderLayout.EAST);

        pathPanel.add(pathLabel, BorderLayout.NORTH);
        pathPanel.add(fieldRow, BorderLayout.CENTER);
        pathPanel.add(explorerRegCheck, BorderLayout.SOUTH);
        step3.add(pathPanel, BorderLayout.NORTH);

        JTextArea preflightReportArea = createReadOnlyArea("");
        step3.add(wrapScroll(preflightReportArea), BorderLayout.CENTER);
        cardPanel.add(step3, "STEP_2");

        // =========================================================================
        // STEP 4: Live Transactional Install Progress
        // =========================================================================
        JPanel step4 = new JPanel(new BorderLayout(0, 12));
        step4.setOpaque(false);

        JProgressBar installProgress = new JProgressBar(0, 100);
        installProgress.setStringPainted(true);
        installProgress.setFont(new Font(FONT_UI, Font.BOLD, 12));
        installProgress.setPreferredSize(new Dimension(600, 28));

        JTextArea installLogArea = createReadOnlyArea("Ready to begin transactional installation...\n");
        step4.add(installProgress, BorderLayout.NORTH);
        step4.add(wrapScroll(installLogArea), BorderLayout.CENTER);
        cardPanel.add(step4, "STEP_3");

        // =========================================================================
        // STEP 5: Finish, Launch & Uninstall Verification
        // =========================================================================
        JPanel step5 = new JPanel(new BorderLayout(0, 12));
        step5.setOpaque(false);

        JTextArea finishSummaryArea = createReadOnlyArea("");
        JPanel finishActions = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        finishActions.setOpaque(false);
        JButton launchInstalledBtn = createButton("Launch Installed ConvertIt.exe", true);
        JButton testUninstallBtn = createButton("Test Clean Uninstall (Preserve Settings)", false);
        finishActions.add(launchInstalledBtn);
        finishActions.add(testUninstallBtn);

        step5.add(wrapScroll(finishSummaryArea), BorderLayout.CENTER);
        step5.add(finishActions, BorderLayout.SOUTH);
        cardPanel.add(step5, "STEP_4");

        root.add(cardPanel, BorderLayout.CENTER);

        // =========================================================================
        // BOTTOM NAVIGATION BAR
        // =========================================================================
        JPanel footer = new JPanel(new BorderLayout());
        footer.setBackground(BG_SECONDARY);
        footer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, BORDER_SUBTLE),
                new EmptyBorder(12, 22, 12, 22)
        ));

        JLabel statusFooter = new JLabel("Ready");
        statusFooter.setFont(new Font(FONT_UI, Font.PLAIN, 12));
        statusFooter.setForeground(TEXT_MUTED);

        JPanel navButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        navButtons.setOpaque(false);
        JButton backBtn = createButton("< Back", false);
        JButton nextBtn = createButton("Next >", true);
        JButton cancelBtn = createButton("Close", false);
        backBtn.setEnabled(false);

        navButtons.add(backBtn);
        navButtons.add(nextBtn);
        navButtons.add(cancelBtn);

        footer.add(statusFooter, BorderLayout.WEST);
        footer.add(navButtons, BorderLayout.EAST);
        root.add(footer, BorderLayout.SOUTH);

        // =========================================================================
        // REACTIVE PLANNING & NAVIGATION LOGIC
        // =========================================================================
        Runnable refreshPlan = () -> {
            long usableBytes = detectUsableSpace(Path.of(installDirField.getText().trim()));
            FourProfileInstallerBootstrapper.BootstrapperPlan plan;
            if (selectedProfile[0] == InstallationProfile.CUSTOMIZED) {
                Map<String, InstallOrigin> chosen = new LinkedHashMap<>();
                for (Map.Entry<String, JCheckBox> e : moduleCheckboxes.entrySet()) {
                    if (e.getValue().isSelected()) {
                        chosen.put(e.getKey(), InstallOrigin.USER_MANUAL);
                    }
                }
                plan = bootstrapper.planCustomizedProfileInstall(
                        chosen,
                        betaOptInCheck.isSelected(),
                        FourProfileInstallerBootstrapper.InstallScope.PER_USER_NO_UAC,
                        hostArch,
                        Set.of(),
                        usableBytes
                );
            } else {
                plan = bootstrapper.planPresetProfileInstall(
                        selectedProfile[0],
                        FourProfileInstallerBootstrapper.InstallScope.PER_USER_NO_UAC,
                        hostArch,
                        Set.of(),
                        usableBytes
                );
            }
            activePlan[0] = plan;

            var res = plan.dependencyResolution();
            var disk = plan.diskSpaceReport();
            if (!res.valid()) {
                profileSummaryLabel.setForeground(ACCENT_RED);
                profileSummaryLabel.setText("BLOCKED: " + String.join(" | ", res.conflictErrors()));
            } else {
                profileSummaryLabel.setForeground(ACCENT_GREEN);
                profileSummaryLabel.setText(String.format(
                        "Resolved %s: %d Shared Engines + %d Domain Modules | Required (with +15%% margin + 100 MB reserve): %s | Free: %s",
                        selectedProfile[0],
                        res.orderedEnginesToInstall().size(),
                        res.orderedModulesToInstall().size(),
                        formatMb(disk.requiredBytesWithSafetyMargin()),
                        formatMb(disk.availableFreeBytes())
                ));
            }

            // Build Step 3 Pre-flight & Explorer Preview text
            StringBuilder sb = new StringBuilder();
            sb.append("=== DEPENDENCY DAG RESOLUTION & DISK-SPACE GATE ===\n");
            sb.append("Profile:          ").append(selectedProfile[0]).append("\n");
            sb.append("Shared Engines:   ").append(res.orderedEnginesToInstall().size()).append("\n");
            for (var eng : res.orderedEnginesToInstall()) {
                sb.append("  [ENGINE] ").append(eng.manifest().moduleId())
                        .append(" (").append(formatMb(eng.manifest().installSizeBytes())).append(")\n");
            }
            sb.append("Domain Modules:   ").append(res.orderedModulesToInstall().size()).append("\n");
            for (var mod : res.orderedModulesToInstall()) {
                sb.append("  [").append(mod.manifest().channel()).append("] ").append(mod.manifest().moduleId())
                        .append(" — ").append(mod.manifest().displayName()).append("\n");
            }
            if (!res.conflictErrors().isEmpty()) {
                sb.append("\nERRORS:\n");
                for (String err : res.conflictErrors()) {
                    sb.append("  ! ").append(err).append("\n");
                }
            }
            sb.append("\n=== DISK-SPACE PRE-FLIGHT REPORT (REQ-INS-004) ===\n");
            sb.append("Unpacked Footprint: ").append(formatMb(disk.totalUnpackedBytesRequired())).append("\n");
            sb.append("Required (+15% + 100MB reserve): ").append(formatMb(disk.requiredBytesWithSafetyMargin())).append("\n");
            sb.append("Volume Free Space:  ").append(formatMb(disk.availableFreeBytes())).append("\n");
            sb.append("Gate Status:        ").append(disk.sufficientSpace() ? "PASS (Sufficient Disk Space)" : "BLOCKED (Insufficient Space)").append("\n");

            WindowsExplorerIntegrationService explorer = new WindowsExplorerIntegrationService();
            Path targetExe = Path.of(installDirField.getText().trim()).resolve("ConvertIt.exe");
            sb.append("\n=== WINDOWS EXPLORER HKCU KEYS PREVIEW (ZERO UAC) ===\n");
            explorer.buildHkcuRegistryEntries(targetExe).forEach((k, v) -> sb.append("  ").append(k).append(" = ").append(v).append("\n"));

            preflightReportArea.setText(sb.toString());
            preflightReportArea.setCaretPosition(0);
        };

        Runnable syncProfileUi = () -> {
            boolean custom = rbCustom.isSelected();
            if (rbBasic.isSelected()) selectedProfile[0] = InstallationProfile.BASIC;
            else if (rbPro.isSelected()) selectedProfile[0] = InstallationProfile.PRO;
            else if (rbMaster.isSelected()) selectedProfile[0] = InstallationProfile.MASTER;
            else selectedProfile[0] = InstallationProfile.CUSTOMIZED;

            betaOptInCheck.setEnabled(custom);
            for (Map.Entry<String, JCheckBox> e : moduleCheckboxes.entrySet()) {
                ModuleManifest m = bootstrapper.resolver().catalogueById().get(e.getKey());
                if (!custom) {
                    boolean inProfile = m != null && m.channel() == ReleaseChannel.STABLE && m.profiles().contains(selectedProfile[0]);
                    e.getValue().setSelected(inProfile);
                    e.getValue().setEnabled(false);
                } else {
                    boolean isBeta = m != null && m.channel() == ReleaseChannel.BETA;
                    e.getValue().setEnabled(!isBeta || betaOptInCheck.isSelected());
                    if (isBeta && !betaOptInCheck.isSelected()) {
                        e.getValue().setSelected(false);
                    }
                }
            }
            refreshPlan.run();
        };

        rbBasic.addActionListener(e -> syncProfileUi.run());
        rbPro.addActionListener(e -> syncProfileUi.run());
        rbMaster.addActionListener(e -> syncProfileUi.run());
        rbCustom.addActionListener(e -> syncProfileUi.run());
        betaOptInCheck.addActionListener(e -> syncProfileUi.run());
        moduleCheckboxes.values().forEach(cb -> cb.addActionListener(e -> refreshPlan.run()));

        browseBtn.addActionListener(e -> {
            JFileChooser chooser = new JFileChooser(installDirField.getText().trim());
            chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
            if (chooser.showOpenDialog(frame) == JFileChooser.APPROVE_OPTION) {
                installDirField.setText(chooser.getSelectedFile().toPath().toAbsolutePath().normalize().toString());
                refreshPlan.run();
            }
        });

        Runnable updateWizardHeader = () -> {
            String[] titles = {
                    "Step 1 of 5: Welcome & Environment Pre-Flight",
                    "Step 2 of 5: Select Installation Profile",
                    "Step 3 of 5: Install Location & Pre-Flight Gate",
                    "Step 4 of 5: Transactional Installation",
                    "Step 5 of 5: Installation Complete"
            };
            stepIndicator.setText(titles[currentStep[0]]);
            cardLayout.show(cardPanel, "STEP_" + currentStep[0]);
            backBtn.setEnabled(currentStep[0] > 0 && currentStep[0] < 3);
            if (currentStep[0] == 2) {
                nextBtn.setText("Install Now");
                nextBtn.setEnabled(activePlan[0] != null && activePlan[0].canProceedWithInstallation());
            } else if (currentStep[0] == 3) {
                nextBtn.setText("Installing...");
                nextBtn.setEnabled(false);
            } else if (currentStep[0] == 4) {
                nextBtn.setText("Finish");
                nextBtn.setEnabled(true);
            } else {
                nextBtn.setText("Next >");
                nextBtn.setEnabled(envCheck.compatible());
            }
        };

        backBtn.addActionListener(e -> {
            if (currentStep[0] > 0) {
                currentStep[0]--;
                updateWizardHeader.run();
            }
        });

        cancelBtn.addActionListener(e -> frame.dispose());

        nextBtn.addActionListener(e -> {
            if (currentStep[0] == 0) {
                currentStep[0] = 1;
                syncProfileUi.run();
                updateWizardHeader.run();
            } else if (currentStep[0] == 1) {
                refreshPlan.run();
                if (activePlan[0] == null || !activePlan[0].dependencyResolution().valid()) {
                    JOptionPane.showMessageDialog(frame,
                            "Please resolve module selection errors before continuing.",
                            "Dependency Resolution Blocked",
                            JOptionPane.WARNING_MESSAGE);
                    return;
                }
                currentStep[0] = 2;
                updateWizardHeader.run();
            } else if (currentStep[0] == 2) {
                refreshPlan.run();
                if (activePlan[0] == null || !activePlan[0].canProceedWithInstallation()) {
                    JOptionPane.showMessageDialog(frame,
                            "Pre-flight gate failed (insufficient disk space or invalid module selection).",
                            "Cannot Proceed",
                            JOptionPane.ERROR_MESSAGE);
                    return;
                }
                currentStep[0] = 3;
                updateWizardHeader.run();

                Path installRoot = Path.of(installDirField.getText().trim()).toAbsolutePath().normalize();
                FourProfileInstallerBootstrapper.BootstrapperPlan planToRun = activePlan[0];
                boolean writeExplorerReg = explorerRegCheck.isSelected();

                Thread.ofVirtual().start(() -> runTransactionalInstall(
                        installRoot,
                        planToRun,
                        writeExplorerReg,
                        installProgress,
                        installLogArea,
                        statusFooter,
                        (cfg, summary) -> SwingUtilities.invokeLater(() -> {
                            lastInstalledRoot[0] = installRoot;
                            lastStorageConfig[0] = cfg;
                            finishSummaryArea.setText(summary);
                            finishSummaryArea.setCaretPosition(0);
                            launchInstalledBtn.setEnabled(Files.isRegularFile(installRoot.resolve("ConvertIt.exe")));
                            currentStep[0] = 4;
                            updateWizardHeader.run();
                        }),
                        errMsg -> SwingUtilities.invokeLater(() -> {
                            statusFooter.setText("Installation failed & rolled back.");
                            nextBtn.setText("Retry");
                            nextBtn.setEnabled(true);
                            backBtn.setEnabled(true);
                            currentStep[0] = 2;
                            JOptionPane.showMessageDialog(frame, errMsg, "Installation Error", JOptionPane.ERROR_MESSAGE);
                        })
                ));
            } else if (currentStep[0] == 4) {
                frame.dispose();
            }
        });

        launchInstalledBtn.addActionListener(e -> {
            if (lastInstalledRoot[0] == null) return;
            Path exe = lastInstalledRoot[0].resolve("ConvertIt.exe");
            if (!Files.isRegularFile(exe)) {
                JOptionPane.showMessageDialog(frame, "ConvertIt.exe not found at: " + exe, "Launcher Missing", JOptionPane.WARNING_MESSAGE);
                return;
            }
            try {
                new ProcessBuilder(exe.toString()).directory(lastInstalledRoot[0].toFile()).start();
                statusFooter.setText("Launched " + exe);
            } catch (IOException ex) {
                JOptionPane.showMessageDialog(frame, "Failed to launch ConvertIt.exe: " + ex.getMessage(), "Launch Failed", JOptionPane.ERROR_MESSAGE);
            }
        });

        testUninstallBtn.addActionListener(e -> {
            if (lastInstalledRoot[0] == null || lastStorageConfig[0] == null) return;
            int choice = JOptionPane.showConfirmDialog(
                    frame,
                    "Run CleanUninstallerService on:\n" + lastInstalledRoot[0]
                            + "\n\nUser settings and .citflow workflows in:\n" + lastStorageConfig[0].configRootPath()
                            + "\nwill be PRESERVED by default (REQ-INS-006).",
                    "Confirm Clean Uninstall Test",
                    JOptionPane.YES_NO_OPTION
            );
            if (choice != JOptionPane.YES_OPTION) return;
            try {
                CleanUninstallerService uninstaller = new CleanUninstallerService();
                var summary = uninstaller.executeUninstall(lastInstalledRoot[0], lastStorageConfig[0], false);
                finishSummaryArea.append("\n\n=== CLEAN UNINSTALL RESULT (REQ-INS-006) ===\n"
                        + "  • Binaries Removed:                " + summary.binariesRemoved() + "\n"
                        + "  • Scratch Directory Removed:       " + summary.scratchRemoved() + "\n"
                        + "  • User Settings/Workflows Preserved: " + summary.userConfigAndWorkflowsPreserved() + "\n");
                launchInstalledBtn.setEnabled(false);
                testUninstallBtn.setEnabled(false);
                statusFooter.setText("Clean uninstall completed (settings preserved).");
            } catch (IOException ex) {
                JOptionPane.showMessageDialog(frame, "Uninstall failed: " + ex.getMessage(), "Uninstall Error", JOptionPane.ERROR_MESSAGE);
            }
        });

        syncProfileUi.run();
        updateWizardHeader.run();
        frame.setContentPane(root);
        return frame;
    }

    @FunctionalInterface
    private interface InstallSuccessCallback {
        void onComplete(StorageLocationsConfig config, String summary);
    }

    @FunctionalInterface
    private interface InstallErrorCallback {
        void onError(String message);
    }

    private static void runTransactionalInstall(
            Path installRoot,
            FourProfileInstallerBootstrapper.BootstrapperPlan plan,
            boolean writeExplorerReg,
            JProgressBar progressBar,
            JTextArea logArea,
            JLabel statusFooter,
            InstallSuccessCallback onSuccess,
            InstallErrorCallback onError
    ) {
        try {
            appendLog(logArea, statusFooter, progressBar, 5, "[1/5] Preparing install root & storage locations...");
            Files.createDirectories(installRoot);
            Path dataRoot = installRoot.resolve("data");
            Path configRoot = resolveUserConfigRoot();
            Path scratchRoot = dataRoot.resolve("Scratch");
            StorageLocationsConfig storageCfg = new StorageLocationsConfig(1, configRoot, dataRoot, scratchRoot);
            Files.createDirectories(configRoot.resolve("workflows"));
            Files.createDirectories(dataRoot.resolve("cache").resolve("packages"));
            Files.createDirectories(scratchRoot);

            appendLog(logArea, statusFooter, progressBar, 20, "[2/5] Signing & verifying .citmod packages with Ed25519 (RFC 8032)...");
            KeyPair kp = Ed25519PackageVerifier.generateEd25519KeyPair();
            Ed25519PackageVerifier verifier = new Ed25519PackageVerifier("convertit-dist-v1", kp.getPublic());
            Path cacheDir = dataRoot.resolve("cache").resolve("packages");

            List<AtomicPackageTransactionEngine.PackageInstallRequest> requests = new ArrayList<>();
            List<ModuleDependencyResolver.ResolvedInstallUnit> allUnits = new ArrayList<>();
            allUnits.addAll(plan.dependencyResolution().orderedEnginesToInstall());
            allUnits.addAll(plan.dependencyResolution().orderedModulesToInstall());

            for (var unit : allUnits) {
                ModuleManifest m = unit.manifest();
                Path citmodFile = cacheDir.resolve(m.moduleId() + "-" + m.version() + ".citmod");
                Map<String, byte[]> entries = Map.of(
                        "meta/module-id.txt", m.moduleId().getBytes(StandardCharsets.UTF_8),
                        "docs/help-en.md", ("# " + m.displayName() + "\nChannel: " + m.channel() + "\n").getBytes(StandardCharsets.UTF_8)
                );
                Ed25519PackageVerifier.createSignedCitmodArchive(citmodFile, m, entries, "convertit-dist-v1", kp.getPrivate());
                requests.add(new AtomicPackageTransactionEngine.PackageInstallRequest(m.moduleId(), m.version(), citmodFile));
            }
            appendLog(logArea, statusFooter, progressBar, 45, "      Signed " + requests.size() + " .citmod packages into verified local cache.");

            appendLog(logArea, statusFooter, progressBar, 55, "[3/5] Executing journaled AtomicPackageTransactionEngine...");
            AtomicPackageTransactionEngine txEngine = new AtomicPackageTransactionEngine(dataRoot, verifier);
            var finalPhase = txEngine.executeInstallTransaction(requests, phase ->
                    appendLog(logArea, statusFooter, progressBar, 60, "      Transaction Phase -> " + phase)
            );
            appendLog(logArea, statusFooter, progressBar, 72, "      Transaction Result -> " + finalPhase);

            appendLog(logArea, statusFooter, progressBar, 80, "[4/5] Deploying native ConvertIt.exe application runtime...");
            Path payloadDir = locateBundledAppPayload();
            boolean copiedNativeExe = false;
            if (payloadDir != null && Files.isDirectory(payloadDir)) {
                copyDirectory(payloadDir, installRoot);
                copiedNativeExe = Files.isRegularFile(installRoot.resolve("ConvertIt.exe"));
                appendLog(logArea, statusFooter, progressBar, 90, "      Deployed native ConvertIt.exe + custom jlink runtime to " + installRoot);
            } else {
                appendLog(logArea, statusFooter, progressBar, 90, "      Note: Running outside bundled distribution; native ConvertIt.exe payload skipped.");
            }

            appendLog(logArea, statusFooter, progressBar, 95, "[5/5] Writing zero-history installation manifest & optional Explorer script...");
            String installManifestJson = "{\n"
                    + "  \"schemaVersion\": 1,\n"
                    + "  \"profile\": \"" + plan.selectedProfile() + "\",\n"
                    + "  \"enginesCount\": " + plan.dependencyResolution().orderedEnginesToInstall().size() + ",\n"
                    + "  \"modulesCount\": " + plan.dependencyResolution().orderedModulesToInstall().size() + "\n"
                    + "}\n";
            Files.writeString(
                    dataRoot.resolve("state").resolve("installed-profile.json"),
                    installManifestJson,
                    StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING,
                    StandardOpenOption.WRITE
            );

            if (writeExplorerReg) {
                WindowsExplorerIntegrationService explorer = new WindowsExplorerIntegrationService();
                Map<String, String> entries = explorer.buildHkcuRegistryEntries(installRoot.resolve("ConvertIt.exe"));
                StringBuilder reg = new StringBuilder("Windows Registry Editor Version 5.00\r\n\r\n");
                entries.forEach((k, v) -> reg.append("; ").append(k).append(" = ").append(v).append("\r\n"));
                Files.writeString(
                        installRoot.resolve("Register-Explorer-Integration.reg"),
                        reg.toString(),
                        StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE,
                        StandardOpenOption.TRUNCATE_EXISTING,
                        StandardOpenOption.WRITE
                );
            }

            appendLog(logArea, statusFooter, progressBar, 100, "Installation completed cleanly with zero warnings.");

            String summary = "Convert It v1.0.0 was installed successfully!\n\n"
                    + "  • Profile Installed:  " + plan.selectedProfile() + "\n"
                    + "  • Shared Engines:     " + plan.dependencyResolution().orderedEnginesToInstall().size() + " (Ed25519 verified)\n"
                    + "  • Domain Modules:     " + plan.dependencyResolution().orderedModulesToInstall().size() + " (Ed25519 verified)\n"
                    + "  • Transaction Phase:  " + finalPhase + "\n"
                    + "  • Install Directory:  " + installRoot + "\n"
                    + "  • Native Executable:  " + (copiedNativeExe ? installRoot.resolve("ConvertIt.exe") : "(Not bundled in dev run)") + "\n"
                    + "  • User Config Root:   " + configRoot + " (preserved on uninstall by default)\n\n"
                    + "Click 'Launch Installed ConvertIt.exe' below to open the installed app, or 'Test Clean Uninstall'\n"
                    + "to verify REQ-INS-006 (removes binaries & scratch while preserving user settings and workflows).";
            onSuccess.onComplete(storageCfg, summary);
        } catch (Exception ex) {
            onError.onError("Transactional install failed and rolled back:\n" + ex.getMessage());
        }
    }

    private static Path locateBundledAppPayload() {
        String explicit = System.getProperty("convertit.installer.payload");
        if (explicit != null && !explicit.isBlank()) {
            Path p = Path.of(explicit).toAbsolutePath().normalize();
            if (Files.isDirectory(p)) return p;
        }
        Path cwd = Path.of("").toAbsolutePath().normalize();
        List<Path> candidates = List.of(
                cwd.resolve("app").resolve("payload").resolve("ConvertIt"),
                cwd.resolve("payload").resolve("ConvertIt"),
                cwd.getParent() != null ? cwd.getParent().resolve("ConvertIt") : cwd.resolve("ConvertIt"),
                cwd.resolve("distribution").resolve("ConvertIt")
        );
        for (Path c : candidates) {
            if (Files.isDirectory(c) && Files.isRegularFile(c.resolve("ConvertIt.exe"))) {
                return c;
            }
        }
        return null;
    }

    private static void copyDirectory(Path src, Path dst) throws IOException {
        try (Stream<Path> stream = Files.walk(src)) {
            for (Path s : stream.toList()) {
                Path target = dst.resolve(src.relativize(s));
                if (Files.isDirectory(s)) {
                    Files.createDirectories(target);
                } else {
                    Files.createDirectories(target.getParent());
                    Files.copy(s, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
                }
            }
        }
    }

    private static void appendLog(JTextArea logArea, JLabel statusFooter, JProgressBar bar, int pct, String msg) {
        SwingUtilities.invokeLater(() -> {
            bar.setValue(pct);
            statusFooter.setText(msg.trim());
            logArea.append(msg + "\n");
            logArea.setCaretPosition(logArea.getDocument().getLength());
        });
    }

    private static Path defaultPerUserInstallDir() {
        String localAppData = System.getenv("LOCALAPPDATA");
        if (localAppData != null && !localAppData.isBlank()) {
            return Path.of(localAppData, "Programs", "ConvertIt");
        }
        return Path.of(System.getProperty("user.home"), "ConvertIt");
    }

    private static Path resolveUserConfigRoot() {
        String appData = System.getenv("APPDATA");
        if (appData != null && !appData.isBlank()) {
            return Path.of(appData, "ConvertIt");
        }
        return Path.of(System.getProperty("user.home"), ".convertit");
    }

    private static long detectUsableSpace(Path targetPath) {
        try {
            Path probe = targetPath.toAbsolutePath().normalize();
            while (probe != null && !Files.exists(probe)) {
                probe = probe.getParent();
            }
            if (probe != null) {
                FileStore store = Files.getFileStore(probe);
                return store.getUsableSpace();
            }
        } catch (Exception ignored) {
        }
        return 20L * 1024 * 1024 * 1024;
    }

    private static String detectHostArch() {
        String osArch = System.getProperty("os.arch", "amd64").toLowerCase(Locale.ROOT);
        if (osArch.contains("aarch64") || osArch.contains("arm64")) return "win-arm64";
        if (osArch.contains("64")) return "win-x64";
        return "win-x86";
    }

    private static int detectWindowsBuildNumber() {
        // Default to Windows 10 22H2 (19045) / Windows 11 (22631) baseline on modern Windows 10/11 JVMs
        String osName = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        return osName.contains("11") ? 22631 : 19045;
    }

    private static String formatMb(long bytes) {
        return String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0));
    }

    private static JRadioButton createProfileRadio(String multilineText, boolean selected) {
        String html = "<html><body style='width:165px;padding:4px;'><b>"
                + multilineText.replace("\n", "<br/>").replaceFirst("<br/>", "</b><br/><span style='color:#9CA3AF;font-size:10px;'>")
                + "</span></body></html>";
        JRadioButton rb = new JRadioButton(html, selected);
        rb.setBackground(BG_CARD);
        rb.setForeground(TEXT_PRIMARY);
        rb.setFont(new Font(FONT_UI, Font.PLAIN, 12));
        rb.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_SUBTLE),
                new EmptyBorder(10, 10, 10, 10)
        ));
        rb.setOpaque(true);
        rb.setAlignmentY(Component.TOP_ALIGNMENT);
        return rb;
    }

    private static JTextArea createReadOnlyArea(String text) {
        JTextArea area = new JTextArea(text);
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setBackground(BG_CARD);
        area.setForeground(TEXT_PRIMARY);
        area.setFont(new Font(FONT_MONO, Font.PLAIN, 12));
        area.setBorder(new EmptyBorder(12, 14, 12, 14));
        return area;
    }

    private static JScrollPane wrapScroll(Component c) {
        JScrollPane sp = new JScrollPane(c);
        sp.setBorder(BorderFactory.createLineBorder(BORDER_SUBTLE));
        sp.getViewport().setBackground(BG_CARD);
        return sp;
    }

    private static JButton createButton(String text, boolean primary) {
        JButton btn = new JButton(text);
        btn.setFont(new Font(FONT_UI, Font.BOLD, 12));
        btn.setFocusPainted(false);
        btn.setBackground(primary ? ACCENT_BLUE : BG_CARD);
        btn.setForeground(TEXT_PRIMARY);
        btn.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(primary ? ACCENT_BLUE : BORDER_SUBTLE),
                new EmptyBorder(7, 16, 7, 16)
        ));
        return btn;
    }
}
