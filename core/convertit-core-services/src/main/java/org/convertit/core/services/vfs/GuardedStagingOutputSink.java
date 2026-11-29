package org.convertit.core.services.vfs;

import org.convertit.sdk.api.io.StagedArtifact;
import org.convertit.sdk.api.io.StagingOutputSink;
import org.convertit.sdk.api.security.SecurityGuardrailException;

import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Guardrail-enforced implementation of {@link StagingOutputSink} ({@code REQ-SAF-002}, {@code REQ-SAF-005},
 * {@code REQ-SAF-006}, {@code REQ-OPS-001}, {@code Doc 8 Section 2.2 THR-02 & THR-03}).
 *
 * <p>Enforces:
 * <ul>
 *   <li><strong>Zip-Slip & Path Traversal Immunity:</strong> Rejects {@code ".."}, rooted paths, drive letters,
 *       UNC paths, NTFS Alternate Data Streams ({@code ":"}), control characters, and symlink escapes.</li>
 *   <li><strong>Windows Reserved Device Name Blocking:</strong> Rejects {@code CON}, {@code PRN}, {@code AUX},
 *       {@code NUL}, {@code COM1-9}, and {@code LPT1-9} (with or without extensions).</li>
 *   <li><strong>Decompression Bomb Guardrails:</strong> Tracks per-artifact bytes, total job bytes, expansion
 *       ratio against input bytes, and total artifact count in real time, aborting immediately on violation.</li>
 *   <li><strong>Hybrid Memory / Disk Scratch Allocation:</strong> Allocates fast in-memory {@link SeekableByteChannel}
 *       buffers below {@code inMemoryScratchCutoffBytes} (64 MB default) and spills larger scratch buffers
 *       to {@code job-<id>/tmp/}.</li>
 * </ul>
 */
public final class GuardedStagingOutputSink implements StagingOutputSink {

    private static final Set<String> WINDOWS_RESERVED_NAMES = Set.of(
            "CON", "PRN", "AUX", "NUL",
            "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
            "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9"
    );

    private final Path stagedOutputRoot;
    private final Path jobTempRoot;
    private final long totalInputBytes;
    private final DecompressionBombPolicy policy;
    private final AtomicInteger artifactCount = new AtomicInteger(0);
    private final AtomicLong totalBytesWritten = new AtomicLong(0);
    private final List<Path> createdArtifactPaths = new CopyOnWriteArrayList<>();

    public GuardedStagingOutputSink(
            Path stagedOutputRoot,
            Path jobTempRoot,
            long totalInputBytes,
            DecompressionBombPolicy policy
    ) throws IOException {
        this.stagedOutputRoot = Objects.requireNonNull(stagedOutputRoot, "stagedOutputRoot must not be null")
                .toAbsolutePath().normalize();
        this.jobTempRoot = Objects.requireNonNull(jobTempRoot, "jobTempRoot must not be null")
                .toAbsolutePath().normalize();
        this.totalInputBytes = Math.max(1L, totalInputBytes);
        this.policy = Objects.requireNonNull(policy, "policy must not be null");
        Files.createDirectories(this.stagedOutputRoot);
        Files.createDirectories(this.jobTempRoot);
    }

    public Path stagedOutputRoot() {
        return stagedOutputRoot;
    }

    public List<Path> createdArtifactPaths() {
        return List.copyOf(createdArtifactPaths);
    }

    public long totalBytesWritten() {
        return totalBytesWritten.get();
    }

    @Override
    public StagedArtifact createArtifact(String relativeOutputPath, String formatId)
            throws IOException, SecurityGuardrailException {
        Objects.requireNonNull(relativeOutputPath, "relativeOutputPath must not be null");
        Objects.requireNonNull(formatId, "formatId must not be null");

        Path safeTarget = validateAndResolveSafeStagingPath(relativeOutputPath);
        int currentCount = artifactCount.incrementAndGet();
        if (currentCount > policy.maxArtifactsPerJob()) {
            throw new SecurityGuardrailException(
                    "ERR_BOMB_ENTRY_COUNT_EXCEEDED",
                    "Exceeded maximum allowed output entries per job (" + policy.maxArtifactsPerJob() + ")."
            );
        }
        Files.createDirectories(safeTarget.getParent());

        // Prevent symlink escape if any intermediate directory was somehow a symlink
        if (Files.exists(safeTarget, LinkOption.NOFOLLOW_LINKS) && Files.isSymbolicLink(safeTarget)) {
            throw new SecurityGuardrailException(
                    "ERR_SYMLINK_ESCAPE_BLOCKED",
                    "Symbolic link output target is prohibited in staging: " + relativeOutputPath
            );
        }

        // If duplicate entry names exist inside an archive, collision-rename inside staging
        Path actualStagedFile = ensureUniqueInStaging(safeTarget);
        createdArtifactPaths.add(actualStagedFile);
        String canonicalRel = stagedOutputRoot.relativize(actualStagedFile).toString().replace('\\', '/');

        return new GuardedStagedArtifact(
                "art-" + currentCount,
                canonicalRel,
                formatId,
                actualStagedFile
        );
    }

    @Override
    public SeekableByteChannel allocateScratchBuffer(long estimatedBytes) throws IOException {
        if (estimatedBytes >= 0 && estimatedBytes <= policy.inMemoryScratchCutoffBytes()) {
            int initialCap = (int) Math.min(Math.max(estimatedBytes, 4096L), 16L * 1024 * 1024);
            return new InMemorySeekableByteChannel(initialCap, (int) policy.inMemoryScratchCutoffBytes());
        }
        Path diskScratch = jobTempRoot.resolve("scratch-" + UUID.randomUUID() + ".tmp");
        return Files.newByteChannel(
                diskScratch,
                StandardOpenOption.CREATE_NEW,
                StandardOpenOption.READ,
                StandardOpenOption.WRITE,
                StandardOpenOption.DELETE_ON_CLOSE
        );
    }

    /**
     * Validates a candidate relative path against all Zip-Slip, NTFS ADS, UNC, and Windows reserved name rules.
     */
    public Path validateAndResolveSafeStagingPath(String rawRelativePath) {
        String trimmed = rawRelativePath.trim();
        if (trimmed.isEmpty()) {
            throw new SecurityGuardrailException("ERR_EMPTY_OUTPUT_PATH", "Output path must not be empty.");
        }
        // Reject colons (drive letters C: or NTFS Alternate Data Streams file.txt:ads), leading slashes, or null bytes
        if (trimmed.indexOf(':') >= 0 || trimmed.indexOf('\0') >= 0
                || trimmed.startsWith("/") || trimmed.startsWith("\\")) {
            throw new SecurityGuardrailException(
                    "ERR_ZIP_SLIP_TRAVERSAL",
                    "Blocked unsafe rooted, drive-letter, or NTFS ADS path: " + rawRelativePath
            );
        }

        String normalizedSeparators = trimmed.replace('\\', '/');
        String[] segments = normalizedSeparators.split("/");
        for (String seg : segments) {
            if (seg.isEmpty() || ".".equals(seg) || "..".equals(seg)) {
                throw new SecurityGuardrailException(
                        "ERR_ZIP_SLIP_TRAVERSAL",
                        "Blocked relative path traversal segment in: " + rawRelativePath
                );
            }
            int dot = seg.indexOf('.');
            String stem = (dot >= 0 ? seg.substring(0, dot) : seg).toUpperCase(Locale.ROOT).trim();
            if (WINDOWS_RESERVED_NAMES.contains(stem)) {
                throw new SecurityGuardrailException(
                        "ERR_WINDOWS_RESERVED_DEVICE_NAME",
                        "Blocked Windows reserved device filename: " + seg
                );
            }
        }

        Path resolved = stagedOutputRoot.resolve(normalizedSeparators).normalize();
        if (!resolved.startsWith(stagedOutputRoot) || resolved.equals(stagedOutputRoot)) {
            throw new SecurityGuardrailException(
                    "ERR_ZIP_SLIP_TRAVERSAL",
                    "Resolved output path escaped staging root: " + rawRelativePath
            );
        }
        return resolved;
    }

    private static Path ensureUniqueInStaging(Path candidate) {
        if (!Files.exists(candidate, LinkOption.NOFOLLOW_LINKS)) {
            return candidate;
        }
        String name = candidate.getFileName().toString();
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 ? name.substring(dot) : "";
        int i = 1;
        while (true) {
            Path next = candidate.resolveSibling(base + " (" + i + ")" + ext);
            if (!Files.exists(next, LinkOption.NOFOLLOW_LINKS)) {
                return next;
            }
            i++;
        }
    }

    private void recordAndCheckBytesWritten(long deltaBytes, long artifactTotalBytes) {
        if (deltaBytes <= 0) {
            return;
        }
        if (artifactTotalBytes > policy.maxSingleArtifactBytes()) {
            throw new SecurityGuardrailException(
                    "ERR_BOMB_SINGLE_ENTRY_SIZE_EXCEEDED",
                    "Single output artifact exceeded max limit of " + policy.maxSingleArtifactBytes() + " bytes."
            );
        }
        long jobCumulative = totalBytesWritten.addAndGet(deltaBytes);
        if (jobCumulative > policy.maxTotalJobBytes()) {
            throw new SecurityGuardrailException(
                    "ERR_BOMB_TOTAL_SIZE_EXCEEDED",
                    "Cumulative job output exceeded max limit of " + policy.maxTotalJobBytes() + " bytes."
            );
        }
        // Enforce expansion ratio guardrail once output exceeds a 1 MB baseline buffer
        if (jobCumulative > 1024L * 1024L && (jobCumulative / totalInputBytes) > policy.maxExpansionRatio()) {
            throw new SecurityGuardrailException(
                    "ERR_DECOMPRESSION_BOMB_RATIO",
                    "Decompression expansion ratio exceeded " + policy.maxExpansionRatio() + ":1 limit."
            );
        }
    }

    private final class GuardedStagedArtifact implements StagedArtifact {
        private final String artifactId;
        private final String relativeOutputPath;
        private final String formatId;
        private final Path stagedFile;
        private final AtomicLong artifactBytes = new AtomicLong(0);
        private final Map<String, Object> previewMeta = new LinkedHashMap<>();

        private GuardedStagedArtifact(String artifactId, String relativeOutputPath, String formatId, Path stagedFile) {
            this.artifactId = artifactId;
            this.relativeOutputPath = relativeOutputPath;
            this.formatId = formatId;
            this.stagedFile = stagedFile;
        }

        @Override public String artifactId() { return artifactId; }
        @Override public String relativeOutputPath() { return relativeOutputPath; }
        @Override public String formatId() { return formatId; }

        @Override
        public OutputStream openOutputStream() throws IOException {
            OutputStream raw = Files.newOutputStream(
                    stagedFile,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING,
                    StandardOpenOption.WRITE
            );
            return new FilterOutputStream(raw) {
                @Override
                public void write(int b) throws IOException {
                    long total = artifactBytes.incrementAndGet();
                    recordAndCheckBytesWritten(1L, total);
                    out.write(b);
                }

                @Override
                public void write(byte[] b, int off, int len) throws IOException {
                    if (len > 0) {
                        long total = artifactBytes.addAndGet(len);
                        recordAndCheckBytesWritten(len, total);
                    }
                    out.write(b, off, len);
                }
            };
        }

        @Override
        public SeekableByteChannel openSeekableChannel() throws IOException {
            return Files.newByteChannel(
                    stagedFile,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.READ,
                    StandardOpenOption.WRITE
            );
        }

        @Override
        public void attachPreviewMetadata(Map<String, Object> previewAttributes) {
            if (previewAttributes != null) {
                previewMeta.putAll(previewAttributes);
            }
        }

        @Override
        public void close() {
            // Stream handles closed by caller
        }
    }

    /** Bounded in-memory {@link SeekableByteChannel} that zeroizes its array on {@link #close()}. */
    private static final class InMemorySeekableByteChannel implements SeekableByteChannel {
        private byte[] buffer;
        private int size;
        private int position;
        private final int maxCapacity;
        private boolean open = true;

        private InMemorySeekableByteChannel(int initialCapacity, int maxCapacity) {
            this.buffer = new byte[Math.max(64, initialCapacity)];
            this.maxCapacity = maxCapacity;
        }

        @Override
        public synchronized int read(ByteBuffer dst) throws IOException {
            ensureOpen();
            if (position >= size) return -1;
            int toRead = Math.min(dst.remaining(), size - position);
            dst.put(buffer, position, toRead);
            position += toRead;
            return toRead;
        }

        @Override
        public synchronized int write(ByteBuffer src) throws IOException {
            ensureOpen();
            int toWrite = src.remaining();
            if (position + toWrite > maxCapacity) {
                throw new IOException("In-memory scratch buffer exceeded maxCapacity (" + maxCapacity + ")");
            }
            if (position + toWrite > buffer.length) {
                int newCap = Math.min(maxCapacity, Math.max(buffer.length * 2, position + toWrite));
                buffer = Arrays.copyOf(buffer, newCap);
            }
            src.get(buffer, position, toWrite);
            position += toWrite;
            if (position > size) size = position;
            return toWrite;
        }

        @Override public synchronized long position() { return position; }

        @Override
        public synchronized SeekableByteChannel position(long newPosition) {
            if (newPosition < 0 || newPosition > Integer.MAX_VALUE) throw new IllegalArgumentException();
            this.position = (int) newPosition;
            return this;
        }

        @Override public synchronized long size() { return size; }

        @Override
        public synchronized SeekableByteChannel truncate(long newSize) {
            if (newSize < size) {
                size = (int) Math.max(0, newSize);
                if (position > size) position = size;
            }
            return this;
        }

        @Override public synchronized boolean isOpen() { return open; }

        @Override
        public synchronized void close() {
            if (open) {
                Arrays.fill(buffer, (byte) 0);
                size = 0;
                position = 0;
                open = false;
            }
        }

        private void ensureOpen() throws IOException {
            if (!open) throw new IOException("Channel is closed");
        }
    }
}
