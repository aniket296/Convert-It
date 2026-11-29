package org.convertit.sdk.api.manifest;

/**
 * Declarative capability policy block inside {@code module-manifest.json} ({@code Doc 4 Section 2.2}).
 *
 * <p>Note: Per {@code Doc 8 Section 3.1}, capability declarations are policy inputs translated by the
 * Core Host into actual JPMS visibility rules and Windows Win32 Job Object kernel limits.
 */
public record ModuleCapabilities(
        boolean filesystemReadSource,
        boolean filesystemWriteStaging,
        boolean transientPasswordAccess,
        boolean allowNativeLibraries,
        boolean spawnHelperProcess,
        int maxMemoryMb
) {
    public ModuleCapabilities {
        if (maxMemoryMb < 32 || maxMemoryMb > 16384) {
            throw new IllegalArgumentException("maxMemoryMb must be between 32 and 16384 MB, got: " + maxMemoryMb);
        }
    }

    /** Returns {@code true} if this capability set mandates {@link ExecutionMode#ISOLATED_PROCESS}. */
    public boolean requiresIsolatedProcess() {
        return allowNativeLibraries || spawnHelperProcess;
    }
}
