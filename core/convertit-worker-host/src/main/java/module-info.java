/**
 * Layer 3 Dual-Mode Module Execution Host for Convert It ({@code Phase Impl-4.2 & Impl-4.3}).
 *
 * <p>Implements:
 * <ul>
 *   <li>{@code org.convertit.core.worker.registry}: Lazy module lifecycle state machine
 *       ({@code DISCOVERED -> VERIFIED -> INSTALLED_INACTIVE -> ACTIVATING -> ACTIVE -> DRAINING})
 *       and controlled in-process module activation ({@code REQ-MOD-003}, {@code NFR-PERF-03}).</li>
 *   <li>{@code org.convertit.core.worker.ipc}: Length-prefixed {@code CIT1} binary IPC protocol over
 *       Windows {@code AF_UNIX} domain sockets with 256-bit nonce handshake and 4MB frame cap ({@code UDP-002}, {@code Doc 8 Section 3.3}).</li>
 *   <li>{@code org.convertit.core.worker.sandbox}: Isolated OS worker process supervisor enforcing
 *       Windows Job Object memory/process/kill-on-close limits ({@code REQ-MOD-004}, {@code REQ-PRV-010}).</li>
 * </ul>
 */
module org.convertit.core.worker {
    requires transitive org.convertit.sdk.api;
    requires transitive org.convertit.core.security;
    requires transitive org.convertit.core.services;

    exports org.convertit.core.worker.ipc;
    exports org.convertit.core.worker.registry;
    exports org.convertit.core.worker.sandbox;
}
