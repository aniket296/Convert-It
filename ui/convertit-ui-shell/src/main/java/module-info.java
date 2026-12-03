/**
 * Layer 1 Presentation & UI Shell module for Convert It ({@code Phase Impl-2}).
 *
 * <p>Implements the Multi-Window Workspace Manager, Searchable Operation Catalogue,
 * 8-Stage Operation Pipeline Controller, Declarative Option Form Model, Read-Only
 * Staging Preview Model, Offline Contextual Help Drawer, Sanitized Diagnostic Exporter,
 * and Theme/Accessibility Engine with zero printing dependencies ({@code REQ-GUI-010})
 * and zero persistent operation history ({@code REQ-PRV-008}).
 */
module org.convertit.ui.shell {
    requires transitive org.convertit.sdk.api;
    requires transitive org.convertit.core.services;
    requires org.convertit.packaging.resolver;
    requires org.convertit.packaging.installer;
    requires org.convertit.modules.basic;
    requires org.convertit.modules.pro;
    requires org.convertit.modules.master.dev;
    requires org.convertit.modules.master.specialist;

    exports org.convertit.ui.shell;
    exports org.convertit.ui.shell.bridge;
    exports org.convertit.ui.shell.catalogue;
    exports org.convertit.ui.shell.diagnostics;
    exports org.convertit.ui.shell.help;
    exports org.convertit.ui.shell.options;
    exports org.convertit.ui.shell.pipeline;
    exports org.convertit.ui.shell.theme;
    exports org.convertit.ui.shell.window;
}
