package org.convertit.sdk.api.io;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.channels.SeekableByteChannel;
import java.util.Map;

/**
 * Handle to a single staged output artifact allocated inside the isolated job staging directory
 * ({@code <scratch_root>\session-<uuid>\jobs\job-<uuid>\staged-output\}).
 *
 * <p>Artifacts written here are previewed in Stage 7 (Read-Only Preview) and atomically committed
 * to the user's destination in Stage 8 (Save Output) with collision protection ({@code REQ-SAF-003}).
 */
public interface StagedArtifact extends AutoCloseable {

    /** Unique artifact ID within the current job. */
    String artifactId();

    /** Canonicalized, traversal-safe relative path inside the job staging output root. */
    String relativeOutputPath();

    /** Declared format ID of this output artifact (e.g. {@code "fmt.pdf"}, {@code "fmt.data.json"}). */
    String formatId();

    /** Opens a buffered output stream writing to the staged artifact with decompression-bomb byte tracking. */
    OutputStream openOutputStream() throws IOException;

    /** Opens a seekable read/write byte channel to the staged artifact inside the staging folder. */
    SeekableByteChannel openSeekableChannel() throws IOException;

    /** Attaches structured metadata used by the Stage 7 Preview Inspector (e.g. page count, row count). */
    void attachPreviewMetadata(Map<String, Object> previewAttributes);

    @Override
    void close() throws IOException;
}
