package org.convertit.sdk.api.manifest;

/**
 * Dual-mode module isolation execution policy ({@code REQ-MOD-004}, {@code Doc 3 Section 4.2}).
 */
public enum ExecutionMode {
    /**
     * Loaded into an isolated child JPMS {@link ModuleLayer} inside the main JVM.
     * Permitted ONLY for verified 100% pure-Java modules with {@code allowNativeLibraries == false}
     * and {@code spawnHelperProcess == false}.
     */
    IN_PROCESS_JVM,

    /**
     * Executed in an isolated OS child worker process governed by a Windows Win32 Job Object
     * with hard memory ceilings, UI handle limits, {@code JOB_OBJECT_LIMIT_KILL_ON_JOB_CLOSE},
     * and length-prefixed {@code AF_UNIX} IPC. Mandatory for any module or engine using native
     * libraries, helper binaries, or high-risk binary/recovery parsers.
     */
    ISOLATED_PROCESS
}
