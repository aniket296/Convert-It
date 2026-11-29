package org.convertit.ui.shell.diagnostics;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * In-memory ring-buffer diagnostic service with automatic file-path redaction and 100% user-initiated
 * manual preview & export ({@code REQ-PRV-003}, {@code REQ-PRV-007}, {@code REQ-PRV-008}).
 *
 * <p>Guarantees:
 * <ul>
 *   <li>Never transmits diagnostics over the network.</li>
 *   <li>Never writes log files automatically to disk during normal execution.</li>
 *   <li>Automatically scrubs any Windows drive path ({@code C:\...}), UNC path ({@code \\server\...}),
 *       or {@code file:///...} URI from diagnostic messages before storing them in the ring buffer.</li>
 *   <li>Allows the user to inspect the complete diagnostic text in a UI preview pane before explicitly
 *       saving it via a manual Save File dialog.</li>
 * </ul>
 */
public final class SanitizedDiagnosticsExporter {

    private static final int DEFAULT_MAX_EVENTS = 256;

    // Matches Windows drive paths (e.g. C:\Users\Alice\secret.pdf or D:/docs/file.docx), UNC paths, and file:// URIs
    private static final Pattern WINDOWS_DRIVE_PATH_PATTERN =
            Pattern.compile("(?i)\\b[a-z]:[\\\\/][^\\s\"'<>|]+");
    private static final Pattern UNC_PATH_PATTERN =
            Pattern.compile("\\\\\\\\[^\\s\\\\\"'<>|]+[\\\\/][^\\s\"'<>|]+");
    private static final Pattern FILE_URI_PATTERN =
            Pattern.compile("(?i)file:///[^\\s\"'<>|]+");

    private final int maxEvents;
    private final Deque<String> eventRingBuffer = new ArrayDeque<>();

    public SanitizedDiagnosticsExporter() {
        this(DEFAULT_MAX_EVENTS);
    }

    public SanitizedDiagnosticsExporter(int maxEvents) {
        if (maxEvents <= 0) {
            throw new IllegalArgumentException("maxEvents must be > 0");
        }
        this.maxEvents = maxEvents;
    }

    /**
     * Records a sanitized operational health event into the bounded in-memory ring buffer.
     * Any accidental filesystem path in {@code detailMessage} is scrubbed to {@code "[REDACTED_PATH]"}.
     */
    public synchronized void recordEvent(String subsystemCode, String errorCode, String detailMessage) {
        Objects.requireNonNull(subsystemCode, "subsystemCode must not be null");
        Objects.requireNonNull(errorCode, "errorCode must not be null");
        String sanitizedDetail = redactFilesystemPaths(detailMessage == null ? "" : detailMessage);
        String entry = String.format("[%s] code=%s detail=%s", subsystemCode, errorCode, sanitizedDetail);

        if (eventRingBuffer.size() >= maxEvents) {
            eventRingBuffer.removeFirst();
        }
        eventRingBuffer.addLast(entry);
    }

    /** Scrubs Windows drive paths, UNC paths, and file:// URIs from diagnostic strings ({@code REQ-PRV-008}). */
    public static String redactFilesystemPaths(String rawText) {
        if (rawText == null || rawText.isEmpty()) {
            return "";
        }
        String step1 = FILE_URI_PATTERN.matcher(rawText).replaceAll("[REDACTED_PATH]");
        String step2 = WINDOWS_DRIVE_PATH_PATTERN.matcher(step1).replaceAll("[REDACTED_PATH]");
        return UNC_PATH_PATTERN.matcher(step2).replaceAll("[REDACTED_PATH]");
    }

    /**
     * Generates the previewable diagnostic report text shown in the UI before the user decides
     * whether to save it ({@code REQ-PRV-007}).
     */
    public synchronized String buildPreviewableReport(List<String> installedModuleIds) {
        Runtime rt = Runtime.getRuntime();
        long usedHeapMb = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024);
        long maxHeapMb = rt.maxMemory() / (1024 * 1024);

        StringBuilder sb = new StringBuilder(1024);
        sb.append("=== CONVERT IT SANITIZED DIAGNOSTIC REPORT (MANUAL USER EXPORT) ===\n");
        sb.append("javaVersion=").append(System.getProperty("java.version")).append("\n");
        sb.append("osName=").append(System.getProperty("os.name")).append("\n");
        sb.append("osArch=").append(System.getProperty("os.arch")).append("\n");
        sb.append("jvmHeapUsedMb=").append(usedHeapMb).append(" / ").append(maxHeapMb).append("\n");
        sb.append("installedModulesCount=").append(installedModuleIds == null ? 0 : installedModuleIds.size()).append("\n");
        if (installedModuleIds != null && !installedModuleIds.isEmpty()) {
            sb.append("installedModules=").append(String.join(", ", installedModuleIds)).append("\n");
        }
        sb.append("--- SANITIZED EVENT RING BUFFER (").append(eventRingBuffer.size()).append(" events) ---\n");
        for (String event : eventRingBuffer) {
            sb.append(event).append("\n");
        }
        return sb.toString();
    }

    /**
     * Manually exports the diagnostic report to a user-selected file path using atomic {@code CREATE_NEW}
     * so existing files are never silently overwritten ({@code REQ-PRV-007}, {@code REQ-SAF-003}).
     */
    public Path exportToUserSelectedFile(Path targetFile, List<String> installedModuleIds) throws IOException {
        Objects.requireNonNull(targetFile, "targetFile must not be null");
        String reportContent = buildPreviewableReport(installedModuleIds);
        Files.writeString(
                targetFile,
                reportContent,
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE_NEW,
                StandardOpenOption.WRITE
        );
        return targetFile;
    }

    public synchronized void clearBuffer() {
        eventRingBuffer.clear();
    }
}
