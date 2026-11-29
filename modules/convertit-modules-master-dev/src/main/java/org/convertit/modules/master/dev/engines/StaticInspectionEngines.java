package org.convertit.modules.master.dev.engines;

import org.convertit.sdk.api.io.InputSource;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Offline, strictly static inspection engines for Phase Impl-8 ({@code REQ-DOM-006}, {@code REQ-DOM-007},
 * {@code REQ-SAF-007}). Nothing here executes, loads, or mutates an inspected file: all access goes through
 * read-only {@link SeekableByteChannel}s with bounded reads.
 */
public final class StaticInspectionEngines {

    private static final int MAX_SCAN_BYTES = 4 * 1024 * 1024;

    private StaticInspectionEngines() {
    }

    // ---------------------------------------------------------------------------------------
    // Shared helpers
    // ---------------------------------------------------------------------------------------
    public static byte[] readAt(SeekableByteChannel ch, long position, int length) throws IOException {
        if (position < 0 || length < 0) {
            throw new IllegalArgumentException("negative position/length");
        }
        ch.position(position);
        ByteBuffer buf = ByteBuffer.allocate(length);
        while (buf.hasRemaining()) {
            if (ch.read(buf) < 0) {
                break;
            }
        }
        buf.flip();
        byte[] out = new byte[buf.remaining()];
        buf.get(out);
        return out;
    }

    public static double shannonEntropy(byte[] data) {
        if (data.length == 0) {
            return 0.0;
        }
        long[] counts = new long[256];
        for (byte b : data) {
            counts[b & 0xFF]++;
        }
        double h = 0.0;
        for (long c : counts) {
            if (c > 0) {
                double p = (double) c / data.length;
                h -= p * (Math.log(p) / Math.log(2));
            }
        }
        return h;
    }

    // ---------------------------------------------------------------------------------------
    // Static binary inspector (PE / ELF / Java class)
    // ---------------------------------------------------------------------------------------
    /** Static header inspector for PE, ELF, and Java class files; never executes the target. */
    public static final class BinaryInspector {
        private static final Pattern ASCII_RUN = Pattern.compile("[\\x20-\\x7E]{6,}");

        public BinaryInspector() {
        }

        public String inspect(InputSource input) throws IOException {
            try (SeekableByteChannel ch = input.openSeekableChannel()) {
                long size = ch.size();
                byte[] head = readAt(ch, 0, (int) Math.min(size, MAX_SCAN_BYTES));
                StringBuilder md = new StringBuilder("# Static Binary Inspection: ").append(input.logicalFileName()).append("\n\n");
                md.append("> Static byte analysis only. This file was **never executed** or loaded (REQ-SAF-007). ")
                        .append("This is not an antivirus scan (REQ-SAF-008).\n\n");
                md.append("- Size: ").append(size).append(" bytes\n");
                md.append(String.format(Locale.ROOT, "- Shannon entropy (first %d bytes): %.3f bits/byte%n",
                        head.length, shannonEntropy(head)));

                if (head.length >= 2 && head[0] == 'M' && head[1] == 'Z') {
                    describePe(head, md);
                } else if (head.length >= 4 && head[0] == 0x7F && head[1] == 'E' && head[2] == 'L' && head[3] == 'F') {
                    describeElf(head, md);
                } else if (head.length >= 8 && (head[0] & 0xFF) == 0xCA && (head[1] & 0xFF) == 0xFE
                        && (head[2] & 0xFF) == 0xBA && (head[3] & 0xFF) == 0xBE) {
                    int major = ((head[6] & 0xFF) << 8) | (head[7] & 0xFF);
                    md.append("- Format: Java class file (major version ").append(major)
                            .append(", Java ").append(major - 44).append(")\n");
                } else {
                    throw new IOException("ERR_UNRECOGNIZED_BINARY: no PE/ELF/Java class signature found.");
                }

                md.append("\n## Printable strings (first 25)\n");
                Matcher m = ASCII_RUN.matcher(new String(head, StandardCharsets.ISO_8859_1));
                int n = 0;
                while (m.find() && n < 25) {
                    md.append("- `").append(m.group().replace("`", "'")).append("`\n");
                    n++;
                }
                return md.toString();
            }
        }

        private static void describePe(byte[] h, StringBuilder md) throws IOException {
            ByteBuffer b = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN);
            if (h.length < 0x40) {
                throw new IOException("ERR_TRUNCATED_PE: DOS header incomplete.");
            }
            int peOff = b.getInt(0x3C);
            if (peOff < 0 || peOff + 24 > h.length || h[peOff] != 'P' || h[peOff + 1] != 'E') {
                throw new IOException("ERR_INVALID_PE: missing PE signature.");
            }
            int machine = b.getShort(peOff + 4) & 0xFFFF;
            int sections = b.getShort(peOff + 6) & 0xFFFF;
            int optSize = b.getShort(peOff + 20) & 0xFFFF;
            String arch = switch (machine) {
                case 0x014C -> "x86 (i386)";
                case 0x8664 -> "x64 (AMD64)";
                case 0xAA64 -> "ARM64";
                default -> String.format(Locale.ROOT, "unknown (0x%04X)", machine);
            };
            md.append("- Format: Windows Portable Executable\n- Architecture: ").append(arch).append("\n");
            if (peOff + 26 <= h.length) {
                int magic = b.getShort(peOff + 24) & 0xFFFF;
                md.append("- Optional header: ").append(magic == 0x20B ? "PE32+" : magic == 0x10B ? "PE32" : "unknown").append("\n");
            }
            md.append("- Section count: ").append(sections).append("\n\n## Sections\n");
            int tableStart = peOff + 24 + optSize;
            for (int i = 0; i < Math.min(sections, 96); i++) {
                int off = tableStart + i * 40;
                if (off + 40 > h.length) {
                    md.append("- (section table truncated)\n");
                    break;
                }
                String name = new String(h, off, 8, StandardCharsets.ISO_8859_1).replace("\0", "").trim();
                md.append("- `").append(name).append("` virtualSize=").append(b.getInt(off + 8))
                        .append(" rawSize=").append(b.getInt(off + 16)).append("\n");
            }
        }

        private static void describeElf(byte[] h, StringBuilder md) throws IOException {
            if (h.length < 20) {
                throw new IOException("ERR_TRUNCATED_ELF: header incomplete.");
            }
            boolean le = h[5] == 1;
            ByteBuffer b = ByteBuffer.wrap(h).order(le ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
            int machine = b.getShort(18) & 0xFFFF;
            String arch = switch (machine) {
                case 0x3E -> "x86-64";
                case 0xB7 -> "AArch64";
                case 0x03 -> "x86";
                default -> String.format(Locale.ROOT, "unknown (0x%04X)", machine);
            };
            md.append("- Format: ELF (").append(h[4] == 2 ? "64-bit" : "32-bit").append(", ")
                    .append(le ? "little" : "big").append("-endian)\n- Architecture: ").append(arch).append("\n");
        }
    }

    // ---------------------------------------------------------------------------------------
    // Streaming hex viewer (seekable; never loads the whole file)
    // ---------------------------------------------------------------------------------------
    /** Seekable hex viewer: reads only the requested window, so it scales to very large files. */
    public static final class HexViewer {
        public HexViewer() {
        }

        public String dump(InputSource input, long offset, int length) throws IOException {
            int len = Math.max(16, Math.min(length, 64 * 1024));
            try (SeekableByteChannel ch = input.openSeekableChannel()) {
                if (offset >= ch.size()) {
                    throw new IOException("ERR_OFFSET_BEYOND_EOF: offset " + offset + " >= size " + ch.size());
                }
                byte[] data = readAt(ch, offset, len);
                StringBuilder sb = new StringBuilder("# Hex View: ").append(input.logicalFileName()).append("\n\n```\n");
                for (int i = 0; i < data.length; i += 16) {
                    sb.append(String.format(Locale.ROOT, "%010X  ", offset + i));
                    StringBuilder ascii = new StringBuilder();
                    for (int j = 0; j < 16; j++) {
                        if (i + j < data.length) {
                            int v = data[i + j] & 0xFF;
                            sb.append(String.format(Locale.ROOT, "%02X ", v));
                            ascii.append(v >= 0x20 && v < 0x7F ? (char) v : '.');
                        } else {
                            sb.append("   ");
                        }
                    }
                    sb.append(" ").append(ascii).append("\n");
                }
                return sb.append("```\n").toString();
            }
        }
    }

    // ---------------------------------------------------------------------------------------
    // Read-only SQLite inspector (header + schema text scan; no SQL executed, no extensions)
    // ---------------------------------------------------------------------------------------
    /** Read-only SQLite inspector: parses the file header and scans stored schema text. */
    public static final class SqliteInspector {
        private static final Pattern SCHEMA = Pattern.compile(
                "CREATE\\s+(TABLE|VIEW|INDEX|TRIGGER)\\s+[^\\x00\\r\\n]{1,200}", Pattern.CASE_INSENSITIVE);

        public SqliteInspector() {
        }

        public String inspect(InputSource input) throws IOException {
            try (SeekableByteChannel ch = input.openSeekableChannel()) {
                byte[] head = readAt(ch, 0, (int) Math.min(ch.size(), MAX_SCAN_BYTES));
                byte[] magic = "SQLite format 3\0".getBytes(StandardCharsets.US_ASCII);
                if (head.length < 100) {
                    throw new IOException("ERR_TRUNCATED_SQLITE: header shorter than 100 bytes.");
                }
                for (int i = 0; i < magic.length; i++) {
                    if (head[i] != magic[i]) {
                        throw new IOException("ERR_NOT_SQLITE: missing 'SQLite format 3' header.");
                    }
                }
                ByteBuffer b = ByteBuffer.wrap(head).order(ByteOrder.BIG_ENDIAN);
                int pageSize = b.getShort(16) & 0xFFFF;
                if (pageSize == 1) {
                    pageSize = 65536;
                }
                if (pageSize < 512 || Integer.bitCount(pageSize) != 1) {
                    throw new IOException("ERR_INVALID_SQLITE_PAGE_SIZE: " + pageSize);
                }
                int encoding = b.getInt(56);
                String enc = switch (encoding) {
                    case 1 -> "UTF-8";
                    case 2 -> "UTF-16le";
                    case 3 -> "UTF-16be";
                    default -> "unknown (" + encoding + ")";
                };
                StringBuilder md = new StringBuilder("# SQLite Database Inspection: ").append(input.logicalFileName()).append("\n\n");
                md.append("> Opened strictly read-only. No SQL, trigger, or extension was executed and the source file was not modified (REQ-SAF-001).\n\n");
                md.append("- Page size: ").append(pageSize).append("\n- Page count (header): ").append(b.getInt(28))
                        .append("\n- Text encoding: ").append(enc).append("\n\n## Schema objects (text scan)\n");
                Set<String> seen = new LinkedHashSet<>();
                int triggers = 0;
                Matcher m = SCHEMA.matcher(new String(head, StandardCharsets.ISO_8859_1));
                while (m.find() && seen.size() < 200) {
                    if ("TRIGGER".equalsIgnoreCase(m.group(1))) {
                        triggers++;
                    }
                    seen.add(m.group().trim());
                }
                for (String s : seen) {
                    md.append("- `").append(s.replace("`", "'")).append("`\n");
                }
                if (triggers > 0) {
                    md.append("\n**Warning:** ").append(triggers).append(" trigger definition(s) present; never executed by Convert It.\n");
                }
                return md.toString();
            }
        }
    }

    // ---------------------------------------------------------------------------------------
    // Developer utilities (JWT structure decode, Base64, hex)
    // ---------------------------------------------------------------------------------------
    /** Offline developer utilities. JWT signatures are decoded but never verified without a supplied key. */
    public static final class DevUtilities {
        public DevUtilities() {
        }

        public String jwtReport(String token) {
            String[] parts = token.trim().split("\\.");
            if (parts.length != 3) {
                throw new IllegalArgumentException("ERR_INVALID_JWT: expected 3 dot-separated segments.");
            }
            String header = new String(Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.UTF_8);
            String payload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
            StringBuilder md = new StringBuilder("# JWT Structure (offline decode)\n\n");
            md.append("**Header:** `").append(header).append("`\n\n**Payload:** `").append(payload).append("`\n\n");
            md.append("Signature segment length: ").append(parts[2].length()).append(" chars. **Signature NOT verified** (no key supplied).\n");
            if (header.replace(" ", "").toLowerCase(Locale.ROOT).contains("\"alg\":\"none\"")) {
                md.append("\n**Warning:** `alg: none` tokens are unsigned and must not be trusted.\n");
            }
            return md.toString();
        }

        public String base64Decode(String text) {
            return new String(Base64.getMimeDecoder().decode(text.trim()), StandardCharsets.UTF_8);
        }

        public String base64Encode(String text) {
            return Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8));
        }

        public String hexEncode(String text) {
            return HexFormat.of().formatHex(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    // ---------------------------------------------------------------------------------------
    // Disk image inspector (ISO 9660 listing; CAB/WIM/VHD identification)
    // ---------------------------------------------------------------------------------------
    /** Read-only disk image inspector: lists ISO 9660 root entries and identifies CAB/WIM/VHD containers. */
    public static final class DiskImageInspector {
        private static final int SECTOR = 2048;
        private static final int MAX_ENTRIES = 10_000;

        public DiskImageInspector() {
        }

        public String inspect(InputSource input) throws IOException {
            try (SeekableByteChannel ch = input.openSeekableChannel()) {
                long size = ch.size();
                byte[] start = readAt(ch, 0, 16);
                StringBuilder md = new StringBuilder("# Disk Image Inspection: ").append(input.logicalFileName()).append("\n\n");
                md.append("> Read-only listing; image contents are never mounted or executed.\n\n");

                if (start.length >= 4 && start[0] == 'M' && start[1] == 'S' && start[2] == 'C' && start[3] == 'F') {
                    return md.append("- Format: Microsoft Cabinet (CAB) — identified; entry listing unsupported (READ_ONLY identification).\n").toString();
                }
                if (start.length >= 5 && start[0] == 'M' && start[1] == 'S' && start[2] == 'W' && start[3] == 'I' && start[4] == 'M') {
                    return md.append("- Format: Windows Imaging Format (WIM) — identified; entry listing unsupported (READ_ONLY identification).\n").toString();
                }
                if (size >= 512) {
                    byte[] footer = readAt(ch, size - 512, 8);
                    if ("conectix".equals(new String(footer, StandardCharsets.US_ASCII))) {
                        return md.append("- Format: VHD virtual disk — identified; BitLocker/dynamic volumes are unsupported.\n").toString();
                    }
                }

                byte[] pvd = readAt(ch, 16L * SECTOR, SECTOR);
                if (pvd.length < SECTOR || pvd[0] != 1 || !"CD001".equals(new String(pvd, 1, 5, StandardCharsets.US_ASCII))) {
                    throw new IOException("ERR_UNRECOGNIZED_DISK_IMAGE: no ISO 9660 primary volume descriptor, CAB, WIM, or VHD signature.");
                }
                String volume = new String(pvd, 40, 32, StandardCharsets.US_ASCII).trim();
                ByteBuffer b = ByteBuffer.wrap(pvd).order(ByteOrder.LITTLE_ENDIAN);
                long rootLba = b.getInt(156 + 2) & 0xFFFFFFFFL;
                long rootLen = b.getInt(156 + 10) & 0xFFFFFFFFL;
                if (rootLen > 1024 * 1024 || rootLen == 0) {
                    throw new IOException("ERR_INVALID_ISO_ROOT_DIRECTORY: length " + rootLen);
                }
                md.append("- Format: ISO 9660\n- Volume ID: `").append(volume).append("`\n\n## Root directory\n");
                byte[] dir = readAt(ch, rootLba * SECTOR, (int) rootLen);
                int off = 0;
                int count = 0;
                while (off < dir.length && count < MAX_ENTRIES) {
                    int recLen = dir[off] & 0xFF;
                    if (recLen == 0) {
                        off = ((off / SECTOR) + 1) * SECTOR;
                        continue;
                    }
                    if (off + 33 > dir.length || off + recLen > dir.length) {
                        break;
                    }
                    int nameLen = dir[off + 32] & 0xFF;
                    if (off + 33 + nameLen > dir.length) {
                        break;
                    }
                    ByteBuffer rec = ByteBuffer.wrap(dir, off, recLen).order(ByteOrder.LITTLE_ENDIAN);
                    long fileLen = rec.getInt(off + 10) & 0xFFFFFFFFL;
                    boolean isDir = (dir[off + 25] & 0x02) != 0;
                    if (!(nameLen == 1 && (dir[off + 33] == 0 || dir[off + 33] == 1))) {
                        String name = new String(dir, off + 33, nameLen, StandardCharsets.US_ASCII);
                        int semi = name.indexOf(';');
                        if (semi >= 0) {
                            name = name.substring(0, semi);
                        }
                        md.append("- ").append(isDir ? "[DIR] " : "").append("`").append(name).append("` ")
                                .append(fileLen).append(" bytes\n");
                        count++;
                    }
                    off += recLen;
                }
                return md.toString();
            }
        }
    }

    /** Convenience: names of format IDs recognised by this engine set (for registries and tests). */
    public static List<String> supportedFormatIds() {
        return new ArrayList<>(List.of("fmt.binary.pe", "fmt.binary.elf", "fmt.binary.javaclass",
                "fmt.db.sqlite", "fmt.diskimage.iso", "fmt.diskimage.cab", "fmt.diskimage.wim", "fmt.diskimage.vhd"));
    }
}
