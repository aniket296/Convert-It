package org.convertit.core.services.vfs;

import org.convertit.sdk.api.io.InputSource;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Objects;

/**
 * Strictly read-only {@link InputSource} backed by an existing file on disk ({@code REQ-SAF-001}).
 *
 * <p>Opens every stream and {@link SeekableByteChannel} exclusively with {@link StandardOpenOption#READ},
 * guaranteeing that modules cannot mutate or truncate the user's original source file.
 */
public final class ReadOnlyFileInputSource implements InputSource {

    private final String itemId;
    private final Path sourceFile;
    private final String logicalFileName;
    private final long sizeBytes;
    private final String detectedFormatId;

    public ReadOnlyFileInputSource(String itemId, Path sourceFile, String detectedFormatId) throws IOException {
        this.itemId = Objects.requireNonNull(itemId, "itemId must not be null");
        Objects.requireNonNull(sourceFile, "sourceFile must not be null");
        if (!Files.isRegularFile(sourceFile)) {
            throw new IOException("Input source is not a readable regular file: " + sourceFile.getFileName());
        }
        this.sourceFile = sourceFile.toAbsolutePath().normalize();
        this.logicalFileName = this.sourceFile.getFileName().toString();
        this.sizeBytes = Files.size(this.sourceFile);
        this.detectedFormatId = Objects.requireNonNull(detectedFormatId, "detectedFormatId must not be null");
    }

    @Override
    public String itemId() {
        return itemId;
    }

    @Override
    public String logicalFileName() {
        return logicalFileName;
    }

    @Override
    public long sizeBytes() {
        return sizeBytes;
    }

    @Override
    public String detectedFormatId() {
        return detectedFormatId;
    }

    @Override
    public InputStream openReadStream() throws IOException {
        return new BufferedInputStream(Files.newInputStream(sourceFile, StandardOpenOption.READ));
    }

    @Override
    public SeekableByteChannel openSeekableChannel() throws IOException {
        return Files.newByteChannel(sourceFile, StandardOpenOption.READ);
    }
}
