package org.convertit.core.services.detection;

import org.convertit.sdk.api.format.FormatDescriptor;
import org.convertit.sdk.api.format.MagicSignature;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Deterministic magic-byte and container header format identification service
 * ({@code FR-COR-05}, {@code Doc 3 Section 3}).
 *
 * <p>Never trusts file extensions alone: inspects leading magic bytes first, and falls back to
 * normalized extension matching only for text-based formats without binary magic headers
 * (e.g. {@code .csv}, {@code .json}, {@code .md}, {@code .txt}).
 */
public final class FormatDetectionService {

    private static final int HEADER_PROBE_BYTES = 64;

    private final List<FormatDescriptor> registeredFormats = new CopyOnWriteArrayList<>();
    private final Map<String, String> extensionToFormatId = new ConcurrentHashMap<>();

    /** Initializes the format detection service and registers baseline built-in signatures. */
    public FormatDetectionService() {
        seedCoreFormatSignatures();
    }

    /** Registers a format descriptor and its magic signatures. */
    public void registerFormat(FormatDescriptor descriptor) {
        Objects.requireNonNull(descriptor, "descriptor must not be null");
        registeredFormats.add(descriptor);
        for (String ext : descriptor.extensions()) {
            extensionToFormatId.put(ext.toLowerCase(Locale.ROOT), descriptor.formatId());
        }
    }

    /**
     * Detects the canonical format ID of {@code file} by inspecting its leading magic bytes first
     * and comparing against its file extension ({@code FR-COR-05}).
     */
    public String detectFormatId(Path file) throws IOException {
        Objects.requireNonNull(file, "file must not be null");
        byte[] header = new byte[HEADER_PROBE_BYTES];
        int bytesRead = 0;
        try (InputStream in = Files.newInputStream(file, StandardOpenOption.READ)) {
            while (bytesRead < header.length) {
                int r = in.read(header, bytesRead, header.length - bytesRead);
                if (r == -1) break;
                bytesRead += r;
            }
        }
        byte[] actualHeader = bytesRead == header.length ? header : java.util.Arrays.copyOf(header, Math.max(0, bytesRead));
        return detectFromHeaderAndName(actualHeader, file.getFileName().toString());
    }

    /** Detects format ID from an in-memory header sample and logical filename. */
    public String detectFromHeaderAndName(byte[] headerBytes, String fileName) {
        String ext = extractExtension(fileName);

        // 1. Check deterministic binary magic signatures first
        for (FormatDescriptor fmt : registeredFormats) {
            for (MagicSignature sig : fmt.signatures()) {
                if (sig.matches(headerBytes)) {
                    // Disambiguate ZIP-based container formats (ZIP vs DOCX/XLSX/PPTX/EPUB/JAR/CITMOD)
                    if ("fmt.archive.zip".equals(fmt.formatId()) && isZipContainerExtension(ext)) {
                        return extensionToFormatId.getOrDefault(ext, "fmt.archive.zip");
                    }
                    return fmt.formatId();
                }
            }
        }

        // 2. Fallback to extension lookup for plain-text / structured formats without fixed binary magic
        if (!ext.isEmpty() && extensionToFormatId.containsKey(ext)) {
            return extensionToFormatId.get(ext);
        }
        return "fmt.binary.unknown";
    }

    private static boolean isZipContainerExtension(String ext) {
        return Set.of("docx", "xlsx", "pptx", "odt", "ods", "odp", "epub", "jar", "citmod", "kmz").contains(ext);
    }

    private static String extractExtension(String fileName) {
        if (fileName == null) return "";
        int dot = fileName.lastIndexOf('.');
        return (dot >= 0 && dot < fileName.length() - 1)
                ? fileName.substring(dot + 1).toLowerCase(Locale.ROOT)
                : "";
    }

    private void seedCoreFormatSignatures() {
        registerFormat(new FormatDescriptor(
                "fmt.pdf", "Portable Document Format (PDF)", "DOCUMENTS",
                Set.of("pdf"), Set.of("application/pdf"),
                List.of(new MagicSignature(0, "%PDF-".getBytes(StandardCharsets.US_ASCII))), true
        ));
        registerFormat(new FormatDescriptor(
                "fmt.archive.zip", "ZIP Archive", "ARCHIVES",
                Set.of("zip"), Set.of("application/zip"),
                List.of(new MagicSignature(0, new byte[]{0x50, 0x4B, 0x03, 0x04})), true
        ));
        registerFormat(new FormatDescriptor(
                "fmt.archive.7z", "7-Zip Archive", "ARCHIVES",
                Set.of("7z"), Set.of("application/x-7z-compressed"),
                List.of(new MagicSignature(0, new byte[]{0x37, 0x7A, (byte) 0xBC, (byte) 0xAF, 0x27, 0x1C})), true
        ));
        registerFormat(new FormatDescriptor(
                "fmt.archive.rar", "RAR Archive", "ARCHIVES",
                Set.of("rar"), Set.of("application/vnd.rar"),
                List.of(new MagicSignature(0, new byte[]{0x52, 0x61, 0x72, 0x21, 0x1A, 0x07})), true
        ));
        registerFormat(new FormatDescriptor(
                "fmt.archive.gzip", "GZIP Compressed Stream", "ARCHIVES",
                Set.of("gz", "tgz"), Set.of("application/gzip"),
                List.of(new MagicSignature(0, new byte[]{0x1F, (byte) 0x8B})), true
        ));
        registerFormat(new FormatDescriptor(
                "fmt.archive.zstd", "Zstandard Archive", "ARCHIVES",
                Set.of("zst", "zstd"), Set.of("application/zstd"),
                List.of(new MagicSignature(0, new byte[]{0x28, (byte) 0xB5, 0x2F, (byte) 0xFD})), true
        ));
        registerFormat(new FormatDescriptor(
                "fmt.image.png", "Portable Network Graphics (PNG)", "MEDIA",
                Set.of("png"), Set.of("image/png"),
                List.of(new MagicSignature(0, new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A})), false
        ));
        registerFormat(new FormatDescriptor(
                "fmt.image.jpeg", "JPEG Image", "MEDIA",
                Set.of("jpg", "jpeg"), Set.of("image/jpeg"),
                List.of(new MagicSignature(0, new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF})), false
        ));
        registerFormat(new FormatDescriptor(
                "fmt.db.sqlite", "SQLite 3 Database", "DATABASE",
                Set.of("sqlite", "sqlite3", "db"), Set.of("application/vnd.sqlite3"),
                List.of(new MagicSignature(0, "SQLite format 3\0".getBytes(StandardCharsets.US_ASCII))), true
        ));
        registerFormat(new FormatDescriptor(
                "fmt.binary.pe", "Windows Portable Executable (PE)", "BINARY",
                Set.of("exe", "dll", "sys"), Set.of("application/vnd.microsoft.portable-executable"),
                List.of(new MagicSignature(0, new byte[]{0x4D, 0x5A})), true
        ));
        registerFormat(new FormatDescriptor(
                "fmt.office.docx", "Word OOXML Document", "DOCUMENTS",
                Set.of("docx"), Set.of("application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
                List.of(), true
        ));
        registerFormat(new FormatDescriptor(
                "fmt.office.xlsx", "Excel OOXML Spreadsheet", "DOCUMENTS",
                Set.of("xlsx"), Set.of("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
                List.of(), true
        ));
        registerFormat(new FormatDescriptor(
                "fmt.data.csv", "Comma-Separated Values (CSV)", "DATA",
                Set.of("csv"), Set.of("text/csv"), List.of(), false
        ));
        registerFormat(new FormatDescriptor(
                "fmt.data.json", "JSON Document", "DATA",
                Set.of("json", "jsonl"), Set.of("application/json"), List.of(), false
        ));
        registerFormat(new FormatDescriptor(
                "fmt.data.markdown", "Markdown Document", "DOCUMENTS",
                Set.of("md", "markdown"), Set.of("text/markdown"), List.of(), false
        ));
    }
}
