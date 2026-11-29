package org.convertit.core.services.vfs;

/**
 * Configurable safety ceilings enforced by {@link GuardedStagingOutputSink} against decompression
 * bombs, runaway stream extraction, and disk exhaustion ({@code REQ-SAF-006}, {@code NFR-SEC-02}).
 *
 * @param maxExpansionRatio       maximum allowed ratio of output bytes to input bytes (default {@code 100:1})
 * @param maxSingleArtifactBytes  maximum bytes allowed for a single staged artifact (default {@code 10 GB})
 * @param maxTotalJobBytes        maximum cumulative bytes produced across all artifacts in one job (default {@code 50 GB})
 * @param maxArtifactsPerJob      maximum number of output files/entries created in one job (default {@code 100,000})
 * @param inMemoryScratchCutoffBytes threshold below which scratch buffers stay in RAM (default {@code 64 MB}, {@code UDP-004})
 */
public record DecompressionBombPolicy(
        int maxExpansionRatio,
        long maxSingleArtifactBytes,
        long maxTotalJobBytes,
        int maxArtifactsPerJob,
        long inMemoryScratchCutoffBytes
) {
    public DecompressionBombPolicy {
        if (maxExpansionRatio <= 0) throw new IllegalArgumentException("maxExpansionRatio must be > 0");
        if (maxSingleArtifactBytes <= 0) throw new IllegalArgumentException("maxSingleArtifactBytes must be > 0");
        if (maxTotalJobBytes < maxSingleArtifactBytes) {
            throw new IllegalArgumentException("maxTotalJobBytes must be >= maxSingleArtifactBytes");
        }
        if (maxArtifactsPerJob <= 0) throw new IllegalArgumentException("maxArtifactsPerJob must be > 0");
        if (inMemoryScratchCutoffBytes <= 0) {
            throw new IllegalArgumentException("inMemoryScratchCutoffBytes must be > 0");
        }
    }

    /** Returns the default production safety policy ({@code NFR-SEC-02}, {@code UDP-004}). */
    public static DecompressionBombPolicy defaults() {
        return new DecompressionBombPolicy(
                100,
                10L * 1024 * 1024 * 1024, // 10 GB
                50L * 1024 * 1024 * 1024, // 50 GB
                100_000,
                64L * 1024 * 1024         // 64 MB in-memory scratch threshold
        );
    }
}
