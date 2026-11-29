package org.convertit.sdk.api.io;

import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.SeekableByteChannel;

/**
 * Strictly read-only handle to a user-selected input file ({@code REQ-SAF-001}).
 *
 * <p>Modules never receive raw mutable {@code java.io.File} or writable {@code Path} references
 * to user source files. All channels opened through {@code InputSource} enforce
 * {@code StandardOpenOption.READ}.
 */
public interface InputSource {

    /** Opaque logical item identifier within the current job. */
    String itemId();

    /** Sanitized base filename with extension (e.g. {@code "quarterly-report.pdf"}). */
    String logicalFileName();

    /** Exact size of the input source in bytes. */
    long sizeBytes();

    /** Canonical format ID verified by {@code FormatDetectionService} magic-byte inspection. */
    String detectedFormatId();

    /** Opens a buffered read-only {@link InputStream} positioned at byte 0. */
    InputStream openReadStream() throws IOException;

    /**
     * Opens a strictly read-only {@link SeekableByteChannel} for random-access container parsing
     * (PDF XRef tables, ZIP central directories, SQLite B-trees, PE headers, 50GB+ Hex inspection).
     */
    SeekableByteChannel openSeekableChannel() throws IOException;
}
