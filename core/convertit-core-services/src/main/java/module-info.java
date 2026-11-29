/**
 * Layer 2 Core Orchestration & Safety/Privacy Substrate module for Convert It ({@code Phase Impl-3}).
 *
 * <p>Provides:
 * <ul>
 *   <li>{@code org.convertit.core.services.storage}: Zero-history configuration, workflow schema validation,
 *       and atomic copy-verify-switch directory relocation ({@code Doc 7}, {@code REQ-PRV-008}, {@code REQ-OPS-002}).</li>
 *   <li>{@code org.convertit.core.services.vfs}: Strictly read-only {@code InputSource}, NTFS user-only ACL
 *       session scratch, crash-recovery orphan sweep, Zip-Slip/bomb-guarded {@code StagingOutputSink}, and
 *       collision-safe output commit ({@code REQ-SAF-001} – {@code REQ-SAF-006}).</li>
 *   <li>{@code org.convertit.core.services.detection}: Deterministic magic-byte file signature detector ({@code FR-COR-05}).</li>
 *   <li>{@code org.convertit.core.services.security}: Job-scoped {@code TransientCredentialService} ({@code REQ-SAF-010}).</li>
 *   <li>{@code org.convertit.core.services.orchestrator}: Virtual-thread {@code JobOrchestratorService} and
 *       {@code AdaptiveResourceGovernor} supporting hybrid 64MB memory-to-disk streaming, pause/resume, and
 *       <= 500ms cancellation ({@code REQ-GUI-005}, {@code REQ-OPS-001}).</li>
 * </ul>
 */
module org.convertit.core.services {
    requires transitive org.convertit.sdk.api;
    requires java.management;

    exports org.convertit.core.services.detection;
    exports org.convertit.core.services.orchestrator;
    exports org.convertit.core.services.security;
    exports org.convertit.core.services.storage;
    exports org.convertit.core.services.vfs;
}
