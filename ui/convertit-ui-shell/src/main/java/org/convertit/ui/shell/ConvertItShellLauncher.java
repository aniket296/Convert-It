package org.convertit.ui.shell;

import org.convertit.ui.shell.catalogue.OperationCatalogueService;
import org.convertit.ui.shell.diagnostics.SanitizedDiagnosticsExporter;
import org.convertit.ui.shell.help.ContextualOfflineHelpService;
import org.convertit.ui.shell.theme.ThemeAndAccessibilityManager;
import org.convertit.ui.shell.window.MultiWindowWorkspaceManager;

/**
 * Top-level Application Shell Coordinator assembling the Multi-Window Workspace Manager,
 * Searchable Operation Catalogue, Theme & Accessibility Engine, Contextual Offline Help Drawer,
 * and Sanitized Diagnostics Exporter ({@code Phase Impl-2}).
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
