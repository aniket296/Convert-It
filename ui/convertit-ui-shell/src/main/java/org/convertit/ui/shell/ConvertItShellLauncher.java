package org.convertit.ui.shell;

import org.convertit.core.services.storage.StorageLocationsConfig;
import org.convertit.core.services.storage.ZeroHistoryConfigurationService;
import org.convertit.ui.shell.bridge.HeadlessJsonBridge;
import org.convertit.ui.shell.catalogue.OperationCatalogueService;
import org.convertit.ui.shell.diagnostics.SanitizedDiagnosticsExporter;
import org.convertit.ui.shell.help.ContextualOfflineHelpService;
import org.convertit.ui.shell.theme.ThemeAndAccessibilityManager;
import org.convertit.ui.shell.window.MultiWindowWorkspaceManager;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Top-level Application Shell Coordinator assembling the Multi-Window Workspace Manager,
 * Searchable Operation Catalogue, Theme & Accessibility Engine, Contextual Offline Help Drawer,
 * Sanitized Diagnostics Exporter, and the Headless NDJSON Bridge for the PySide6 frontend.
 */
public final class ConvertItShellLauncher implements AutoCloseable {

    private final ThemeAndAccessibilityManager themeManager;
    private final OperationCatalogueService catalogueService;
    private final MultiWindowWorkspaceManager windowManager;
    private final ContextualOfflineHelpService helpService;
    private final SanitizedDiagnosticsExporter diagnosticsExporter;

    public ConvertItShellLauncher() {
        this.themeManager = new ThemeAndAccessibilityManager();
        this.catalogueService = new OperationCatalogueService();
        this.catalogueService.seedDefaultCatalogueMetadata();
        this.windowManager = new MultiWindowWorkspaceManager(this.catalogueService);
        this.helpService = new ContextualOfflineHelpService();
        this.diagnosticsExporter = new SanitizedDiagnosticsExporter();
    }

    /**
     * Entry point for the headless Java 21 backend.
     *
     * <ul>
     *   <li>{@code --verify-launch}: Runs a fast headless smoke check verifying all 26 modules & 30 live operations load cleanly.</li>
     *   <li>{@code --headless-bridge} (or default): Starts the NDJSON stdin/stdout RPC bridge for the PySide6 desktop frontend.</li>
     * </ul>
     */
    public static void main(String[] args) throws Exception {
        for (String arg : args) {
            if ("--verify-launch".equals(arg)) {
                Path verifyTmp = Files.createTempDirectory("convertit-verify-launch-");
                try {
                    StorageLocationsConfig verifyLoc = new StorageLocationsConfig(
                            1,
                            verifyTmp.resolve("config"),
                            verifyTmp.resolve("data"),
                            verifyTmp.resolve("scratch")
                    );
                    try (HeadlessJsonBridge bridge = new HeadlessJsonBridge(verifyLoc)) {
                        int totalOps = bridge.verifyLoadedOperationsParity();
                        System.out.println("CONVERT_IT_HEADLESS_BACKEND_READY: Loaded " + totalOps
                                + " live operations across all 26 modules (100% offline, zero history, zero Swing).");
                    }
                } finally {
                    ZeroHistoryConfigurationService.deleteRecursively(verifyTmp);
                }
                return;
            }
        }
        try (HeadlessJsonBridge bridge = new HeadlessJsonBridge()) {
            bridge.runStdioLoop();
        }
    }

    public ThemeAndAccessibilityManager themeManager() {
        return themeManager;
    }

    public OperationCatalogueService catalogueService() {
        return catalogueService;
    }

    public MultiWindowWorkspaceManager windowManager() {
        return windowManager;
    }

    public ContextualOfflineHelpService helpService() {
        return helpService;
    }

    public SanitizedDiagnosticsExporter diagnosticsExporter() {
        return diagnosticsExporter;
    }

    @Override
    public void close() {
        windowManager.close();
        diagnosticsExporter.clearBuffer();
    }
}
