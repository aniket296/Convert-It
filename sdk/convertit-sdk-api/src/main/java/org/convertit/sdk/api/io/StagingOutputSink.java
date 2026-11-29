package org.convertit.sdk.api.io;

import org.convertit.sdk.api.security.SecurityGuardrailException;

import java.io.IOException;
import java.nio.channels.SeekableByteChannel;

/**
 * Guardrail-enforced output and scratch allocation sink provided by the Core Host ({@code Doc 4 Section 6.2}).
 */
public interface StagingOutputSink {

    /**
     * Allocates a new output artifact inside the job's isolated staging directory.
     *
     * <p><strong>Mandatory Security Guardrails ({@code REQ-SAF-006}):</strong>
     * <ul>
     *   <li>Rejects any {@code relativeOutputPath} containing {@code ".."}, drive letters, UNC roots,
     *       NTFS Alternate Data Streams ({@code ":"}), or Windows reserved device names
     *       ({@code CON}, {@code PRN}, {@code AUX}, {@code NUL}, {@code COM1-9}, {@code LPT1-9}).</li>
     *   <li>Enforces cumulative entry count and total unpacked byte ceilings against decompression bombs.</li>
     * </ul>
     *
     * @param relativeOutputPath desired relative path inside the staging root
     * @param formatId           canonical format ID of the produced artifact
     * @return a writable {@link StagedArtifact} handle
     * @throws SecurityGuardrailException if any path-traversal or decompression-bomb guardrail is tripped
     * @throws IOException                if staging allocation fails
     */
    StagedArtifact createArtifact(String relativeOutputPath, String formatId)
            throws IOException, SecurityGuardrailException;

    /**
     * Allocates an ephemeral scratch buffer (in-memory below the {@code AdaptiveResourceGovernor}
     * threshold, disk-backed inside {@code job-<uuid>/tmp/} above the threshold) that is wiped
     * automatically as soon as the job finishes or is cancelled ({@code REQ-SAF-005}, {@code REQ-OPS-001}).
     */
    SeekableByteChannel allocateScratchBuffer(long estimatedBytes) throws IOException;
}
