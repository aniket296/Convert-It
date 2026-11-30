/**
 * Phase Impl-10 Master Release v1.0.0 Verification & Security Hardening module.
 *
 * <p>Executes all 6 CI/CD Release Gates defined in {@code Document 10: Testing, QA and Release Strategy}
 * and {@code Document 12: Implementation Roadmap (Phase Impl-10)}.
 */
module org.convertit.tests.release {
    requires transitive org.convertit.sdk.api;
    requires transitive org.convertit.sdk.test;
    requires transitive org.convertit.core.security;
    requires transitive org.convertit.core.services;
    requires transitive org.convertit.core.worker;
    requires transitive org.convertit.ui.shell;
    requires transitive org.convertit.packaging.resolver;
    requires transitive org.convertit.packaging.installer;
    requires transitive org.convertit.modules.basic;
    requires transitive org.convertit.modules.pro;
    requires transitive org.convertit.modules.master.dev;
    requires transitive org.convertit.modules.master.specialist;

    exports org.convertit.tests.release;
}
