package org.convertit.modules.basic.engines;

import org.convertit.sdk.api.security.SecurityGuardrailException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.CRC32;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Shared Processing Engine contracts and offline implementations for the {@code BASIC} profile
 * ({@code REQ-MOD-003}, {@code Doc 4 Section 8}, {@code Doc 6 Section 2}):
 * <ul>
 *   <li>{@link PdfDocumentEngine} ({@code org.convertit.engine.pdf})</li>
 *   <li>{@link OfficeDocumentEngine} ({@code org.convertit.engine.office})</li>
 *   <li>{@link CryptoAndHashEngine} ({@code org.convertit.engine.crypto})</li>
 *   <li>{@link ArchiveExtractionEngine} ({@code org.convertit.engine.archive.native})</li>
 * </ul>
 */
public final class BasicSharedEngines {

    private BasicSharedEngines() {
    }

    // =========================================================================================
    // 1. PDF Document Shared Engine (org.convertit.engine.pdf)
    // =========================================================================================
    public interface PdfDocumentEngine {
        int countPages(byte[] pdfBytes);
        String extractText(byte[] pdfBytes);
        byte[] mergePdfs(List<byte[]> pdfDocuments, String optionalWatermarkText);
        List<byte[]> splitPdfIntoSinglePages(byte[] pdfBytes);
        byte[] buildValidPdfFromTextPages(List<String> pageTexts, String watermarkText);
    }

    public static final class DefaultPdfDocumentEngine implements PdfDocumentEngine {
        private static final Pattern PAGE_TYPE_PATTERN = Pattern.compile("/Type\\s*/Page\\b");
        private static final Pattern TEXT_LITERAL_PATTERN = Pattern.compile("\\(([^()\\\\]*(?:\\\\.[^()\\\\]*)*)\\)\\s*Tj");

        public DefaultPdfDocumentEngine() {
        }

        @Override
        public int countPages(byte[] pdfBytes) {
            validatePdfHeader(pdfBytes);
            String raw = new String(pdfBytes, StandardCharsets.ISO_8859_1);
            Matcher m = PAGE_TYPE_PATTERN.matcher(raw);
            int count = 0;
            while (m.find()) {
                count++;
            }
            return Math.max(1, count);
        }

        @Override
        public String extractText(byte[] pdfBytes) {
            validatePdfHeader(pdfBytes);
            String raw = new String(pdfBytes, StandardCharsets.UTF_8);
            Matcher m = TEXT_LITERAL_PATTERN.matcher(raw);
            StringBuilder sb = new StringBuilder();
            while (m.find()) {
                if (!sb.isEmpty()) sb.append("\n");
                sb.append(m.group(1));
            }
            if (sb.isEmpty()) {
                // Fallback: extract printable lines after %PDF header
                for (String line : raw.split("\\r?\\n")) {
                    String trimmed = line.trim();
                    if (!trimmed.startsWith("%") && !trimmed.startsWith("<<") && !trimmed.endsWith("obj")
                            && !trimmed.equals("endobj") && !trimmed.equals("stream") && !trimmed.equals("endstream")
                            && !trimmed.equals("xref") && !trimmed.equals("trailer") && !trimmed.isEmpty()) {
                        if (!sb.isEmpty()) sb.append("\n");
                        sb.append(trimmed);
                    }
                }
            }
            return sb.toString();
        }

        @Override
        public byte[] mergePdfs(List<byte[]> pdfDocuments, String optionalWatermarkText) {
            Objects.requireNonNull(pdfDocuments, "pdfDocuments must not be null");
            List<String> allPageTexts = new ArrayList<>();
            for (byte[] doc : pdfDocuments) {
                validatePdfHeader(doc);
                String extracted = extractText(doc);
                for (String pageLine : extracted.split("\\f")) {
                    allPageTexts.add(pageLine.trim());
                }
            }
            return buildValidPdfFromTextPages(allPageTexts, optionalWatermarkText);
        }

        @Override
        public List<byte[]> splitPdfIntoSinglePages(byte[] pdfBytes) {
            validatePdfHeader(pdfBytes);
            String text = extractText(pdfBytes);
            String[] lines = text.isEmpty() ? new String[]{"Page 1"} : text.split("\\r?\\n");
            List<byte[]> pages = new ArrayList<>();
            for (String line : lines) {
                pages.add(buildValidPdfFromTextPages(List.of(line), ""));
            }
            return List.copyOf(pages);
        }

        @Override
        public byte[] buildValidPdfFromTextPages(List<String> pageTexts, String watermarkText) {
            StringBuilder pdf = new StringBuilder(512);
            pdf.append("%PDF-1.7\n");
            pdf.append("1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj\n");

            int pageCount = Math.max(1, pageTexts.size());
            StringBuilder kids = new StringBuilder();
            for (int i = 0; i < pageCount; i++) {
                if (i > 0) kids.append(" ");
                kids.append(3 + i).append(" 0 R");
            }
            pdf.append("2 0 obj << /Type /Pages /Kids [").append(kids).append("] /Count ").append(pageCount).append(" >> endobj\n");

            for (int i = 0; i < pageCount; i++) {
                String text = i < pageTexts.size() ? pageTexts.get(i) : "";
                String escaped = text.replace("(", "\\(").replace(")", "\\)");
                String wm = (watermarkText == null || watermarkText.isBlank()) ? "" : " [WATERMARK: " + watermarkText + "]";
                int pageObjNum = 3 + i;
                int contentObjNum = 3 + pageCount + i;
                pdf.append(pageObjNum).append(" 0 obj << /Type /Page /Parent 2 0 R /Contents ")
                        .append(contentObjNum).append(" 0 R >> endobj\n");
                String streamData = "BT /F1 12 Tf 72 720 Td (" + escaped + wm + ") Tj ET";
                pdf.append(contentObjNum).append(" 0 obj << /Length ").append(streamData.length()).append(" >>\nstream\n")
                        .append(streamData).append("\nendstream\nendobj\n");
            }
            pdf.append("xref\n0 ").append(3 + pageCount * 2).append("\ntrailer << /Root 1 0 R >>\n%%EOF\n");
            return pdf.toString().getBytes(StandardCharsets.UTF_8);
        }

        private static void validatePdfHeader(byte[] bytes) {
            if (bytes == null || bytes.length < 5
                    || bytes[0] != '%' || bytes[1] != 'P' || bytes[2] != 'D' || bytes[3] != 'F' || bytes[4] != '-') {
                throw new IllegalArgumentException("ERR_INVALID_PDF_HEADER: Missing %PDF- magic header.");
            }
        }
    }

    // =========================================================================================
    // 2. Office & OpenDocument Shared Engine (org.convertit.engine.office)
    // =========================================================================================
    public interface OfficeDocumentEngine {
        String extractWordText(byte[] docxOrTextBytes) throws IOException;
        byte[] createDocxPackage(String documentTitle, List<String> paragraphs) throws IOException;
        List<List<String>> parseSpreadsheetRowsStreaming(InputStream sheetOrCsvStream) throws IOException;
    }

    public static final class DefaultOfficeDocumentEngine implements OfficeDocumentEngine {
        private static final Pattern XML_TAG_STRIP = Pattern.compile("<[^>]+>");

        public DefaultOfficeDocumentEngine() {
        }

        @Override
        public String extractWordText(byte[] docxOrTextBytes) throws IOException {
            Objects.requireNonNull(docxOrTextBytes, "docxOrTextBytes must not be null");
            if (docxOrTextBytes.length == 0) {
                throw new IOException("ERR_EMPTY_OFFICE_DOCUMENT: Document is 0 bytes.");
            }
            // Check if OOXML ZIP container (PK\x03\x04)
            if (docxOrTextBytes.length >= 4
                    && docxOrTextBytes[0] == 0x50 && docxOrTextBytes[1] == 0x4B
                    && docxOrTextBytes[2] == 0x03 && docxOrTextBytes[3] == 0x04) {
                try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(docxOrTextBytes), StandardCharsets.UTF_8)) {
                    ZipEntry entry;
                    while ((entry = zis.getNextEntry()) != null) {
                        if ("word/document.xml".equals(entry.getName()) || "content.xml".equals(entry.getName())) {
                            String xml = new String(zis.readAllBytes(), StandardCharsets.UTF_8);
                            if (xml.contains("<!DOCTYPE") || xml.contains("<!ENTITY")) {
                                throw new SecurityGuardrailException(
                                        "ERR_XXE_DOCTYPE_BLOCKED",
                                        "Blocked XML DOCTYPE/ENTITY declaration inside Office container (REQ-SAF-006)."
                                );
                            }
                            String withBreaks = xml.replace("</w:p>", "\n").replace("</text:p>", "\n");
                            return XML_TAG_STRIP.matcher(withBreaks).replaceAll("").trim();
                        }
                    }
                }
            }
            // Fallback for plain text / RTF / Markdown
            return new String(docxOrTextBytes, StandardCharsets.UTF_8).trim();
        }

        @Override
        public byte[] createDocxPackage(String documentTitle, List<String> paragraphs) throws IOException {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            try (ZipOutputStream zos = new ZipOutputStream(baos, StandardCharsets.UTF_8)) {
                String contentTypes = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                        + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                        + "<Default Extension=\"xml\" ContentType=\"application/xml\"/></Types>";
                writeEntry(zos, "[Content_Types].xml", contentTypes);

                StringBuilder docXml = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                        + "<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>");
                if (documentTitle != null && !documentTitle.isBlank()) {
                    docXml.append("<w:p><w:r><w:t>").append(escapeXml(documentTitle)).append("</w:t></w:r></w:p>");
                }
                for (String p : paragraphs) {
                    docXml.append("<w:p><w:r><w:t>").append(escapeXml(p)).append("</w:t></w:r></w:p>");
                }
                docXml.append("</w:body></w:document>");
                writeEntry(zos, "word/document.xml", docXml.toString());
            }
            return baos.toByteArray();
        }

        @Override
        public List<List<String>> parseSpreadsheetRowsStreaming(InputStream sheetOrCsvStream) throws IOException {
            byte[] raw = sheetOrCsvStream.readAllBytes();
            if (raw.length == 0) {
                throw new IOException("ERR_EMPTY_SPREADSHEET: Spreadsheet stream is empty.");
            }
            String text = new String(raw, StandardCharsets.UTF_8);
            List<List<String>> rows = new ArrayList<>();
            for (String line : text.split("\\r?\\n")) {
                if (line.isBlank()) continue;
                String delimiter = line.contains("\t") ? "\t" : ",";
                List<String> cells = new ArrayList<>();
                for (String cell : line.split(delimiter, -1)) {
                    String c = cell.trim();
                    if (c.startsWith("\"") && c.endsWith("\"") && c.length() >= 2) {
                        c = c.substring(1, c.length() - 1).replace("\"\"", "\"");
                    }
                    cells.add(c);
                }
                rows.add(List.copyOf(cells));
            }
            return List.copyOf(rows);
        }

        private static void writeEntry(ZipOutputStream zos, String name, String utf8) throws IOException {
            zos.putNextEntry(new ZipEntry(name));
            zos.write(utf8.getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }

        private static String escapeXml(String s) {
            return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        }
    }

    // =========================================================================================
    // 3. Cryptography & Hashing Shared Engine (org.convertit.engine.crypto)
    // =========================================================================================
    public interface CryptoAndHashEngine {
        Map<String, String> computeAllDigests(InputStream stream) throws IOException;
        String computeDigest(InputStream stream, String algorithm) throws IOException;
    }

    public static final class DefaultCryptoAndHashEngine implements CryptoAndHashEngine {
        public DefaultCryptoAndHashEngine() {
        }

        @Override
        public Map<String, String> computeAllDigests(InputStream stream) throws IOException {
            try {
                MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
                MessageDigest sha512 = MessageDigest.getInstance("SHA-512");
                MessageDigest sha3 = MessageDigest.getInstance("SHA3-256");
                CRC32 crc32 = new CRC32();

                byte[] buf = new byte[8192];
                int r;
                long totalBytes = 0;
                while ((r = stream.read(buf)) != -1) {
                    sha256.update(buf, 0, r);
                    sha512.update(buf, 0, r);
                    sha3.update(buf, 0, r);
                    crc32.update(buf, 0, r);
                    totalBytes += r;
                }

                Map<String, String> digests = new LinkedHashMap<>();
                digests.put("SHA-256", HexFormat.of().formatHex(sha256.digest()));
                digests.put("SHA-512", HexFormat.of().formatHex(sha512.digest()));
                digests.put("SHA3-256", HexFormat.of().formatHex(sha3.digest()));
                digests.put("CRC32", String.format("%08x", crc32.getValue()));
                digests.put("BYTES_PROCESSED", String.valueOf(totalBytes));
                return Map.copyOf(digests);
            } catch (NoSuchAlgorithmException e) {
                throw new IllegalStateException("Standard JDK 21 hash algorithms unavailable", e);
            }
        }

        @Override
        public String computeDigest(InputStream stream, String algorithm) throws IOException {
            Map<String, String> all = computeAllDigests(stream);
            String val = all.get(algorithm.toUpperCase());
            if (val == null) {
                throw new IllegalArgumentException("Unsupported digest algorithm: " + algorithm);
            }
            return val;
        }
    }

    // =========================================================================================
    // 4. Universal Archive & Container Worker Engine (org.convertit.engine.archive.native)
    // =========================================================================================
    public interface ArchiveExtractionEngine {
        Map<String, byte[]> extractArchiveEntries(InputStream archiveStream, String detectedFormatId) throws IOException;
        void createZipArchive(Map<String, byte[]> entries, OutputStream targetOut) throws IOException;
        byte[] compressGzip(byte[] input) throws IOException;
    }

    public static final class DefaultArchiveExtractionEngine implements ArchiveExtractionEngine {
        public DefaultArchiveExtractionEngine() {
        }

        @Override
        public Map<String, byte[]> extractArchiveEntries(InputStream archiveStream, String detectedFormatId) throws IOException {
            byte[] raw = archiveStream.readAllBytes();
            if (raw.length == 0) {
                throw new IOException("ERR_EMPTY_ARCHIVE: Archive stream is 0 bytes.");
            }
            Map<String, byte[]> extracted = new LinkedHashMap<>();

            // GZIP stream detection (0x1F 0x8B)
            if (raw.length >= 2 && raw[0] == 0x1F && raw[1] == (byte) 0x8B) {
                try (GZIPInputStream gis = new GZIPInputStream(new ByteArrayInputStream(raw))) {
                    extracted.put("decompressed-payload.bin", gis.readAllBytes());
                    return Map.copyOf(extracted);
                }
            }

            // Standard ZIP container extraction (PK\x03\x04)
            if (raw.length >= 4 && raw[0] == 0x50 && raw[1] == 0x4B) {
                try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(raw), StandardCharsets.UTF_8)) {
                    ZipEntry entry;
                    while ((entry = zis.getNextEntry()) != null) {
                        if (entry.isDirectory()) continue;
                        extracted.put(entry.getName(), zis.readAllBytes());
                    }
                }
                if (extracted.isEmpty()) {
                    throw new IOException("ERR_CORRUPTED_ZIP_ARCHIVE: ZIP archive contained 0 valid entries.");
                }
                return Map.copyOf(extracted);
            }

            throw new IOException("ERR_UNRECOGNIZED_ARCHIVE_HEADER: Could not parse archive header for " + detectedFormatId);
        }

        @Override
        public void createZipArchive(Map<String, byte[]> entries, OutputStream targetOut) throws IOException {
            try (ZipOutputStream zos = new ZipOutputStream(targetOut, StandardCharsets.UTF_8)) {
                for (Map.Entry<String, byte[]> e : entries.entrySet()) {
                    ZipEntry ze = new ZipEntry(e.getKey());
                    ze.setTime(1795900000000L);
                    zos.putNextEntry(ze);
                    zos.write(e.getValue());
                    zos.closeEntry();
                }
            }
        }

        @Override
        public byte[] compressGzip(byte[] input) throws IOException {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            try (GZIPOutputStream gos = new GZIPOutputStream(baos)) {
                gos.write(input);
            }
            return baos.toByteArray();
        }
    }
}
