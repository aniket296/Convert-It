# Document 4: Core API and Module SDK Specification
**Project:** Convert It — Offline-First Windows Document Toolkit & Universal File Extractor  
**Document Version:** 1.0.0  
**Date:** 2026-11-28  
**Status:** Authoritative API & SDK Contract Specification  
**Related Documents:** [`02-Master-Software-Requirements-Specification.md`](02-Master-Software-Requirements-Specification.md), [`03-Complete-System-Architecture.md`](03-Complete-System-Architecture.md), [`06-Module-Dependency-and-Compatibility-Matrix.md`](06-Module-Dependency-and-Compatibility-Matrix.md)

---

## 1. Purpose, Scope, and Design Rules

### 1.1 Purpose & Scope
This document defines the exact, implementation-ready Java 21 API contracts between the **Convert It Core Host** (`convertit.core`) and all **Installable Modules** (`convertit.mod.*`) and **Shared Processing Engines** (`convertit.engine.*`). It specifies the `.citmod` package format, `module-manifest.json` schema, module lifecycle state machine, operation and format registration SPIs, declarative UI option descriptors, streaming I/O contracts, progress/pause/cancel protocols, error/result hierarchies, shared engine interfaces, and the automated Module Testing Harness.

### 1.2 Contract Design Rules
1. **No Vague Interfaces (Prompt Section 6.4):** All SPI contracts are specified as strongly typed Java 21 interfaces, records, and sealed hierarchies so future coding agents can implement against deterministic signatures without guessing.
2. **UI-Independent Option Descriptors:** Modules never return JavaFX `Node` or `Stage` objects. Instead, modules declare strongly typed `OptionDescriptor<T>` schemas, and the Core UI Shell renders uniform, accessible, theme-aware controls automatically.
3. **Zero Raw `java.io.File` / `Path` Mutations:** Modules receive read-only `InputSource` handles and write exclusively to core-managed `StagingOutputSink` streams.

---

## 2. Module Package Format (`.citmod`) & Manifest Schema

### 2.1 `.citmod` Archive Layout
Every installable module and shared engine is packaged as a deterministic, reproducible ZIP archive with the `.citmod` extension:

```text
mod-pdf-core-1.0.0.citmod (ZIP Archive)
├── META-INF/
│   ├── module-manifest.json       # Canonical UTF-8 JSON manifest
│   ├── contents.sha256            # Per-file SHA-256 manifest of all entries
│   └── module.sig                 # Detached Ed25519 signature over (module-manifest.json + contents.sha256)
├── lib/
│   └── mod-pdf-core-1.0.0.jar     # Compiled Java 21 JPMS module JAR(s)
├── native/                        # Only present if executionMode == ISOLATED_PROCESS and native binaries used
│   ├── win-x64/
│   └── win-arm64/
└── docs/
    └── help-en.md                 # Offline contextual documentation for operations in this module
```

### 2.2 Authoritative `module-manifest.json` Schema (`REQ-MOD-001`)

```json
{
  "$schema": "https://convertit.local/schemas/module-manifest-v1.json",
  "moduleId": "org.convertit.mod.pdf.core",
  "kind": "DOMAIN_MODULE",
  "displayName": "PDF Core Toolkit",
  "description": "Essential offline PDF merge, split, rotate, page extraction, watermark, and compression operations.",
  "version": "1.0.0",
  "channel": "STABLE",
  "license": "Apache-2.0",
  "vendor": "Convert It Official",
  "coreApiVersionRange": "[1.0.0, 2.0.0)",
  "supportedArchitectures": ["win-x64", "win-arm64"],
  "profiles": ["BASIC", "PRO", "MASTER"],
  "executionMode": "IN_PROCESS_JVM",
  "entryPointClass": "org.convertit.mod.pdf.core.PdfCoreModuleProvider",
  "requiredEngines": [
    { "engineId": "org.convertit.engine.pdf", "versionRange": "[1.0.0, 2.0.0)" }
  ],
  "requiredModules": [],
  "optionalModules": [
    { "moduleId": "org.convertit.mod.ocr.tesseract", "versionRange": "[1.0.0, 2.0.0)" }
  ],
  "conflictingModules": [],
  "capabilities": {
    "filesystemReadSource": true,
    "filesystemWriteStaging": true,
    "transientPasswordAccess": true,
    "allowNativeLibraries": false,
    "spawnHelperProcess": false,
    "maxMemoryMb": 512
  },
  "installSizeBytes": 1485200
}
```

### 2.3 Deterministic Manifest Validation Rules
Before any class or binary from a `.citmod` archive is touched, `ManifestValidator` enforces:
1. `moduleId` matches `^org\.convertit\.(mod|engine)\.[a-z0-9]+(\.[a-z0-9]+)*$` and is permanently immutable across versions.
2. `coreApiVersionRange` is satisfied by the running Core SDK version using strict SemVer 2.0 range evaluation.
3. If `capabilities.allowNativeLibraries == true` or `capabilities.spawnHelperProcess == true`, then `executionMode` **MUST** be `"ISOLATED_PROCESS"`. Any manifest requesting native execution with `"IN_PROCESS_JVM"` is rejected immediately (`ERR_MANIFEST_SECURITY_VIOLATION`).
4. Every entry in the `.citmod` archive must match its exact SHA-256 digest in `META-INF/contents.sha256`, and `META-INF/module.sig` must verify under the pinned Ed25519 release public key.

---

## 3. Module Lifecycle State Machine

```mermaid
stateDiagram-v2
    [*] --> DISCOVERED: Found in Package Cache / Catalogue
    DISCOVERED --> VERIFIED: Ed25519 Sig + SHA-256 + Manifest Schema Valid
    DISCOVERED --> REJECTED: Signature / Checksum / Schema Failure
    VERIFIED --> INSTALLED_INACTIVE: Unpacked to Module Store & Dependency DAG Validated
    INSTALLED_INACTIVE --> ACTIVATING: User Selects Operation (Lazy Activation)
    ACTIVATING --> ACTIVE: ModuleProvider.onActivate(ModuleContext) Succeeds
    ACTIVATING --> FAULTED: Activation Exception / Missing Engine
    ACTIVE --> DRAINING: User Requests Disable / Update / Uninstall
    DRAINING --> INSTALLED_INACTIVE: Active Jobs Complete & ModuleLayer / Worker Closed
    INSTALLED_INACTIVE --> UNINSTALLED: Removed via Module Manager (Zero Active Dependents)
```

### 3.1 Core SPI Entry Point (`ConvertItModuleProvider`)
Every module JAR registers an implementation of `ConvertItModuleProvider` via `module-info.java` (`provides org.convertit.sdk.api.ConvertItModuleProvider with ...`):

```java
package org.convertit.sdk.api;

import java.util.List;

/**
 * Primary entry point implemented by every installable Convert It module.
 * Implementations must be stateless at construction time.
 */
public interface ConvertItModuleProvider {

    /** Returns the permanent unique module ID matching module-manifest.json. */
    String moduleId();

    /**
     * Invoked lazily by the Core Host when the module is activated.
     * Modules acquire references to declared SharedEngines via context.
     */
    void onActivate(ModuleContext context) throws ModuleInitializationException;

    /** Returns all file formats recognized or enriched by this module. */
    List<FormatDescriptor> registerFormats();

    /** Returns all executable operations provided by this module. */
    List<OperationHandler> registerOperations();

    /**
     * Invoked when the module is being disabled, updated, or during app shutdown.
     * Must release all module-scoped caches within 2,000 ms.
     */
    void onDeactivate();
}
```

---

## 4. Format Registration & Support Level Contracts

Every file format and operation pair is governed by the 6-tier `SupportLevel` enumeration (`REQ-OPS-004`, Design Rule 7.A):

```java
package org.convertit.sdk.api.format;

import java.util.List;
import java.util.Set;

public enum SupportLevel {
    FULL,               // Complete read/write/transform support for standard files
    LIMITED,            // Core content processed; specific proprietary features flattened/omitted with warning
    READ_ONLY,          // Structure/metadata/preview/export only; native write unsupported
    PARTIAL_RECOVERY,   // Best-effort carving/repair from damaged containers with integrity report
    EXPERIMENTAL,       // Beta / Dev-Preview only; never installed by default in Basic/Pro/Master
    UNSUPPORTED         // Recognized to display an honest explanatory message rather than failing blindly
}

public record MagicSignature(
    int byteOffset,
    byte[] magicBytes,
    byte[] mask          // Optional bitmask (null for exact byte match)
) {}

public record FormatDescriptor(
    String formatId,                     // e.g., "fmt.pdf", "fmt.archive.7z", "fmt.cad.dxf"
    String displayName,                  // e.g., "Portable Document Format (PDF)"
    String category,                     // e.g., "DOCUMENTS", "ARCHIVES", "MEDIA", "BINARY", "DATABASE", "CAD_GIS"
    Set<String> extensions,              // Lowercase without dot: Set.of("pdf")
    Set<String> mimeTypes,               // Set.of("application/pdf")
    List<MagicSignature> signatures,     // Deterministic header signatures
    boolean isContainerFormat            // True if format wraps sub-entries (ZIP, DOCX, PDF, SQLite)
) {}
```

---

## 5. Operation Registration & Declarative UI Option Schema

To maintain a uniform, accessible UI without allowing modules to couple to JavaFX (`Design Rule 7.B & 7.G`), modules describe their configurable options using the sealed `OptionDescriptor<T>` hierarchy:

```java
package org.convertit.sdk.api.options;

import java.util.List;
import java.util.Optional;

public enum OptionVisibility {
    ESSENTIAL,  // Shown by default in Stage 4 (Configure Options)
    ADVANCED    // Placed inside the collapsible "Advanced Settings" accordion (REQ-GUI-006)
}

public sealed interface OptionDescriptor<T>
    permits BooleanOption, IntRangeOption, DoubleRangeOption,
            EnumChoiceOption, StringPatternOption, TransientPasswordOption {

    String key();
    String label();
    String helpText();
    T defaultValue();
    OptionVisibility visibility();
    Optional<String> enabledWhenExpression(); // e.g., "compressionMode == 'CUSTOM'"
}

public record BooleanOption(
    String key, String label, String helpText,
    Boolean defaultValue, OptionVisibility visibility, Optional<String> enabledWhenExpression
) implements OptionDescriptor<Boolean> {}

public record IntRangeOption(
    String key, String label, String helpText,
    Integer defaultValue, int min, int max, int step, String unitSuffix,
    OptionVisibility visibility, Optional<String> enabledWhenExpression
) implements OptionDescriptor<Integer> {}

public record EnumChoiceOption(
    String key, String label, String helpText,
    String defaultValue, List<ChoiceItem> choices,
    OptionVisibility visibility, Optional<String> enabledWhenExpression
) implements OptionDescriptor<String> {
    public record ChoiceItem(String value, String displayLabel, String description) {}
}

/**
 * Special option descriptor that instructs the Core UI to render a masked password input
 * backed directly by TransientCredentialService (REQ-SAF-010).
 * The module receives a TransientSecret handle, NEVER a java.lang.String.
 */
public record TransientPasswordOption(
    String key, String label, String helpText,
    boolean confirmRetypeRequired,
    OptionVisibility visibility, Optional<String> enabledWhenExpression
) implements OptionDescriptor<String> {} // Resolved via ExecutionContext.consumeSecret(key)
```

### 5.1 `OperationDescriptor` & `OperationHandler` Contract

```java
package org.convertit.sdk.api.operation;

import org.convertit.sdk.api.format.SupportLevel;
import org.convertit.sdk.api.options.OptionDescriptor;
import java.util.List;
import java.util.Map;

public enum InputMultiplicity {
    SINGLE_FILE,            // Exactly 1 input file per job (or 1 per batch item)
    MULTI_FILE_BATCH,       // N independent files processed in parallel/sequence (e.g., Convert DOCX -> PDF)
    MULTI_FILE_AGGREGATE,   // N files combined into 1 output (e.g., Merge PDFs, Create Archive, Diff 2 Files)
    DIRECTORY_TREE          // Operates over an entire selected folder structure
}

public record FormatSupportEntry(
    String inputFormatId,
    String outputFormatId,          // Same as inputFormatId for inspection/verification ops
    SupportLevel supportLevel,
    String limitationDisclosure     // Mandatory non-empty explanation when supportLevel != FULL
) {}

public record OperationDescriptor(
    String operationId,             // Permanent ID, e.g., "op.pdf.merge", "op.archive.extract"
    String moduleId,
    String title,                   // e.g., "Merge PDF Files"
    String shortSummary,
    String categoryId,              // e.g., "cat.pdf"
    String subcategoryId,           // e.g., "subcat.pdf.organize"
    List<String> searchKeywords,    // e.g., List.of("combine", "join", "concatenate", "binder", "pdf")
    InputMultiplicity multiplicity,
    boolean supportsStreaming,
    boolean supportsPauseResume,
    boolean requiresConfirmation,   // True for any potentially destructive/redaction action (REQ-SAF-004)
    List<FormatSupportEntry> supportedFormats,
    List<OptionDescriptor<?>> options
) {}

public interface OperationHandler {

    OperationDescriptor descriptor();

    /**
     * Stage 5: Pre-Flight Validation (FR-COR-05).
     * Executed before job processing begins to verify option consistency, headers, and encryption status.
     */
    ValidationReport validate(ValidationContext context);

    /**
     * Stage 6: Core Execution into Managed Staging (FR-COR-06).
     * Must periodically call context.progress().checkCancelledAndPausePoint() and never write outside context.outputSink().
     */
    OperationResult execute(ExecutionContext context) throws OperationExecutionException;
}
```

---

## 6. Safe File I/O, Streaming, Staging & Transient Secrets Contracts

### 6.1 Read-Only Input & Hybrid Streaming (`REQ-SAF-001`, `REQ-OPS-001`)
Modules cannot instantiate `FileInputStream` or `Files.newOutputStream` on raw user paths. All input access is mediated by `InputSource`:

```java
package org.convertit.sdk.api.io;

import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.SeekableByteChannel;
import java.util.Map;

public interface InputSource {
    /** Opaque logical item ID within the current job (no raw OS user directory paths exposed unless required). */
    String itemId();

    /** Sanitized base filename with extension (e.g., "report.pdf") for output naming calculation. */
    String logicalFileName();

    /** Exact size in bytes. */
    long sizeBytes();

    /** Detected canonical format ID from FormatDetectionService (magic-byte verified). */
    String detectedFormatId();

    /** Opens a read-only buffered stream. Enforces decompression/read byte ceilings automatically. */
    InputStream openReadStream() throws IOException;

    /** Opens a strictly READ-ONLY SeekableByteChannel for random-access formats (PDF, ZIP, SQLite, PE). */
    SeekableByteChannel openSeekableChannel() throws IOException;
}
```

### 6.2 Safe Output Staging & Guardrail-Enforced Sinks (`REQ-SAF-002`, `REQ-SAF-006`)
When an operation extracts or produces output items (whether 1 merged PDF or 50,000 files extracted from a `.7z` archive), it writes through `StagingOutputSink`:

```java
package org.convertit.sdk.api.io;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.channels.SeekableByteChannel;

public interface StagingOutputSink {

    /**
     * Allocates a new output artifact inside the isolated job staging directory.
     *
     * SECURITY ENFORCEMENT:
     * 1. Rejects any relativePath containing "..", drive letters, leading slashes, or Windows reserved names (CON, NUL, AUX).
     * 2. Tracks cumulative bytes written and entry count against DecompressionBombPolicy ceilings.
     * 3. Automatically applies collision-safe naming if duplicate entry names exist inside a malformed archive.
     */
    StagedArtifact createArtifact(String relativeOutputPath, String formatId) throws IOException, SecurityGuardrailException;

    /**
     * Allocates an ephemeral scratch buffer (in-memory below threshold, disk-backed above threshold)
     * that is automatically wiped as soon as close() is called or the job finishes.
     */
    SeekableByteChannel allocateScratchBuffer(long estimatedBytes) throws IOException;
}

public interface StagedArtifact extends AutoCloseable {
    String artifactId();
    String relativeOutputPath();
    OutputStream openOutputStream() throws IOException;
    SeekableByteChannel openSeekableChannel() throws IOException;
    void attachPreviewMetadata(Map<String, Object> previewAttributes);
}
```

### 6.3 Transient Password Contract (`REQ-SAF-010`)

```java
package org.convertit.sdk.api.security;

import java.util.Arrays;

/**
 * Zeroizable wrapper for transient user passwords.
 * Never converted to java.lang.String, never logged, and automatically zeroed by Core in finally{}.
 */
public final class TransientSecret implements AutoCloseable {
    private final char[] secretChars;
    private volatile boolean destroyed = false;

    public TransientSecret(char[] source) {
        this.secretChars = Arrays.copyOf(source, source.length);
        Arrays.fill(source, '\0');
    }

    /** Borrows the char array for immediate cryptographic/decryption use. Caller must not retain reference. */
    public char[] borrowChars() {
        if (destroyed) throw new IllegalStateException("TransientSecret has already been zeroized.");
        return secretChars;
    }

    @Override
    public void close() {
        Arrays.fill(secretChars, '\0');
        destroyed = true;
    }
}
```

---

## 7. Job Control, Progress, Pause/Resume & Result Models

### 7.1 Cooperative Cancellation & Pause Checkpoint Contract (`REQ-GUI-005`)

```java
package org.convertit.sdk.api.execution;

import org.convertit.sdk.api.io.InputSource;
import org.convertit.sdk.api.io.StagingOutputSink;
import org.convertit.sdk.api.security.TransientSecret;
import java.util.List;
import java.util.Optional;

public interface ProgressTracker {

    /** Updates progress metrics (throttled by Core to 30 Hz max for JavaFX UI updates). */
    void reportProgress(long completedUnits, long totalUnits, String currentItemLabel);

    /**
     * Mandatory checkpoint called inside every page/entry/chunk loop.
     * - If the user clicked Pause, this method parks the Virtual Thread cleanly until Resume or Cancel.
     * - If the user clicked Cancel, this method immediately throws OperationCancelledException.
     */
    void checkCancelledAndPausePoint() throws OperationCancelledException;

    boolean isCancelRequested();
}

public interface ExecutionContext {
    String jobId();
    List<InputSource> inputs();
    OptionValues options();
    StagingOutputSink outputSink();
    ProgressTracker progress();
    Optional<TransientSecret> consumeSecret(String optionKey);
    <E> E acquireSharedEngine(Class<E> engineContractClass);
}
```

### 7.2 Sealed Result & Honest Error Model (`REQ-SAF-009`)
Operations return an explicit `OperationResult` rather than ambiguous booleans:

```java
package org.convertit.sdk.api.result;

import java.time.Duration;
import java.util.List;
import java.util.Map;

public enum ErrorCategory {
    INVALID_INPUT_FORMAT,       // Magic bytes do not match or malformed header
    PASSWORD_REQUIRED_OR_WRONG, // Encrypted container/PDF needs valid password
    CORRUPTED_STRUCTURE,        // Damaged stream/XRef/CRC mismatch
    UNSUPPORTED_FEATURE,        // Hits a documented SupportLevel.LIMITED / UNSUPPORTED boundary
    SECURITY_GUARDRAIL_TRIPPED, // Zip Slip, decompression bomb, XXE, or size ceiling exceeded
    RESOURCE_LIMIT_EXCEEDED,    // Scratch disk full or worker memory limit reached
    WORKER_PROCESS_FAULT,       // Isolated helper process crashed or timed out
    USER_CANCELLED              // Clean cancellation requested by user
}

public record ItemDiagnostic(
    String itemIdentifier,      // e.g., entry path inside archive or page number
    ErrorCategory category,
    String errorCode,           // Deterministic code, e.g., "ERR_ARC_CRC_MISMATCH"
    String userMessage,         // Clear explanation shown in UI
    String remediationHint      // Actionable guidance for user
) {}

public sealed interface OperationResult
    permits OperationResult.Success,
            OperationResult.PartialSuccess,
            OperationResult.Failure {

    record Success(
        int processedItemCount,
        long totalBytesProduced,
        Duration elapsed,
        Map<String, String> summaryMetrics
    ) implements OperationResult {}

    /**
     * Returned when partial extraction/recovery or batch processing succeeds on a subset of items
     * while encountering corrupted or unsupported items (REQ-SAF-009).
     */
    record PartialSuccess(
        int succeededItemCount,
        int failedOrSkippedItemCount,
        long totalBytesProduced,
        Duration elapsed,
        List<ItemDiagnostic> itemDiagnostics,
        Map<String, String> summaryMetrics
    ) implements OperationResult {}

    record Failure(
        ErrorCategory primaryCategory,
        String errorCode,
        String userMessage,
        String remediationHint,
        List<ItemDiagnostic> details
    ) implements OperationResult {}
}
```

---

## 8. Shared Processing Engine Contracts (`REQ-MOD-003`)

Shared engines expose versioned Java service interfaces so multiple domain modules can share heavy parsing infrastructure without duplicating dependencies:

| Engine ID | Primary Interface (`org.convertit.sdk.engines.*`) | Underlying Technology | Isolation Mode |
| :--- | :--- | :--- | :--- |
| **`org.convertit.engine.pdf`** | `PdfDocumentEngine` (Open read-only document via `SeekableByteChannel`, iterate pages, render raster via DPI, manipulate COS streams, strip XMP/JS, redact glyph boxes, write PDF/A). | Apache PDFBox 3.0.x + FontBox + TwelveMonkeys ImageIO | `IN_PROCESS_JVM` (Shared JPMS Layer) |
| **`org.convertit.engine.office`** | `OfficeDocumentEngine` (Streaming OPC/OOXML package reader, SAX-based `XLSX` row streamer, `DOCX`/`PPTX`/`ODF` DOM & text/media extractor, OLE2 safe inspector). | Apache POI 5.3.x + Apache Commons Compress | `IN_PROCESS_JVM` (Shared JPMS Layer) |
| **`org.convertit.engine.crypto`** | `CryptoAndHashEngine` (Streaming multi-hash compute `SHA-256`/`BLAKE3`/`SHA3`, `Argon2id` KDF, `AES-256-GCM` & `ChaCha20-Poly1305` AEAD stream ciphers, Ed25519/X.509 verifier). | JDK 21 Crypto + BouncyCastle (FIPS-grade primitives) | `IN_PROCESS_JVM` (Shared JPMS Layer) |
| **`org.convertit.engine.sqlite`** | `RelationalDatabaseEngine` (Open immutable/read-only JDBC/native handle to SQLite, DuckDB, DBF, Access MDB/ACCDB; stream table cursors to tabular sinks). | SQLite-JDBC (Read-Only URI mode) + Jackcess + DuckDB | `IN_PROCESS_JVM` / `ISOLATED_PROCESS` |
| **`org.convertit.engine.archive.native`** | `ArchiveExtractionEngine` (List container tree, test integrity, stream extract selected entries with bomb/path-traversal filters, create 7z/ZIP/TAR/ZSTD). | 7-Zip / LibArchive Isolated Worker Binary + Commons Compress | `ISOLATED_PROCESS` (Windows Job Object) |
| **`org.convertit.engine.media.native`** | `MediaTranscodeEngine` (Probe container streams/codecs via ffprobe JSON, remux, extract audio/subtitles/frames, transcode with live progress parsing). | FFmpeg / FFprobe Isolated Worker Binary | `ISOLATED_PROCESS` (Windows Job Object) |
| **`org.convertit.engine.image`** | `ImageProcessingEngine` (Streaming raster decode/encode, ICC color management, EXIF/IPTC/XMP metadata read/strip, SVG rasterizer). | TwelveMonkeys ImageIO + Apache Batik + Metadata-Extractor | `IN_PROCESS_JVM` (with `ISOLATED_PROCESS` for native HEIC/RAW/ImageMagick helpers) |
| **`org.convertit.engine.ocr.native`** | `ClassicalOcrEngine` (Page layout segmentation, deterministic Tesseract OCR recognition to hOCR/ALTO/PDF text layer/Markdown). | Tesseract 5 Isolated Worker Binary (100% offline traineddata) | `ISOLATED_PROCESS` (Windows Job Object) |

---

## 9. Isolated Worker IPC Protocol Specification (`REQ-MOD-004`)

When `executionMode == "ISOLATED_PROCESS"`, the Core Host (`IsolatedWorkerSupervisor`) communicates with the sandboxed worker process over a local Windows `AF_UNIX` domain socket (`java.net.UnixDomainSocketAddress`) bound inside the user-ACL-protected session scratch folder (`<scratch_root>\session-<uuid>\ipc\worker-<id>.sock`):

1. **Frame Wire Format:** `[4-byte Magic 0x43495431 ("CIT1")][1-byte FrameType][4-byte PayloadLength (Big-Endian, max 4 MB)][Payload Bytes (CBOR/JSON)]`.
2. **Frame Types:**
   - `0x01 INIT_HANDSHAKE`: Core sends one-time capability token, job staging path, and memory/ratio limits.
   - `0x02 EXECUTE_JOB`: Core sends operation ID, read-only input descriptors, and option key-values.
   - `0x03 PROGRESS_EVENT`: Worker streams progress updates (`completedUnits`, `totalUnits`, `itemLabel`) to Core.
   - `0x04 PAUSE_SIGNAL` / `0x05 RESUME_SIGNAL`: Core commands worker to suspend/resume processing loop.
   - `0x06 CANCEL_SIGNAL`: Core commands immediate abort (if worker does not acknowledge within 300 ms, Core terminates the Windows Job Object handle directly).
   - `0x07HEARTBEAT_PING` / `0x08 HEARTBEAT_PONG`: Exchanged every 1,000 ms; 3 missed heartbeats trigger automatic worker termination and `WORKER_PROCESS_FAULT`.
   - `0x09 JOB_RESULT`: Worker sends structured `OperationResult` summary upon completion.

---

## 10. Module SDK, Sample Module Structure & Automated Test Harness (`REQ-MOD-005`)

### 10.1 Standard Module Subproject Layout
```text
modules/mod-pdf-core/
├── build.gradle.kts                     # Uses id("org.convertit.sdk.module-packaging") plugin
├── module-manifest.json                 # Validated at compile time by Gradle plugin
├── src/
│   ├── main/
│   │   ├── java/
│   │   │   ├── module-info.java
│   │   │   └── org/convertit/mod/pdf/core/
│   │   │       ├── PdfCoreModuleProvider.java
│   │   │       ├── MergePdfOperation.java
│   │   │       └── SplitPdfOperation.java
│   │   └── resources/docs/help-en.md
│   └── test/
│       └── java/org/convertit/mod/pdf/core/
│           └── PdfCoreContractTest.java # Extends ModuleContractTestHarness
```

### 10.2 Developer Testing Framework (`ModuleContractTestHarness`)
The Module SDK (`convertit-module-sdk-test`) provides an abstract JUnit 5 test suite `ModuleContractTestHarness` that every module **MUST** extend before it can pass CI or be published to the official catalogue. The harness automatically runs 7 mandatory invariant checks against every registered `OperationHandler`:

1. **`verifyManifestAndDescriptorConsistency()`**: Asserts `module-manifest.json` schema compliance, SemVer validity, and non-empty limitation disclosures on all non-`FULL` `FormatSupportEntry` items.
2. **`verifySourceFileImmutability()`**: Runs the operation on sample fixtures and asserts the SHA-256 hash and last-modified timestamp of all input files remain 100% unchanged (`REQ-SAF-001`).
3. **`verifyCooperativeCancellationLatency()`**: Triggers cancellation mid-stream and asserts the operation halts within $\le 500\text{ ms}$ (`NFR-PERF-04`).
4. **`verifyZeroHistoryAndZeroTempLeak()`**: Inspects the filesystem and JVM system properties after execution to assert zero files were written outside `StagingOutputSink` and zero filenames were logged (`REQ-PRV-008`, `REQ-SAF-005`).
5. **`verifyTransientSecretZeroization()`**: Passes a `TransientSecret` and asserts the underlying `char[]` is completely zeroed (`\0`) upon return (`REQ-SAF-010`).
6. **`verifyCorruptedInputResilience()`**: Feeds truncated, zero-byte, and fuzzed header inputs to verify the operation returns a clean `OperationResult.Failure` or `PartialSuccess` without throwing uncaught runtime exceptions.
7. **`verifyZeroNetworkActivity()`**: Installs a socket-blocking test interceptor and asserts zero network connections are attempted during operation execution (`REQ-PRV-001`, `REQ-PRV-002`).

---

## 11. Core API & SDK Acceptance Criteria
- [x] Defines exact Java 21 package, record, enum, and interface contracts (`ConvertItModuleProvider`, `FormatDescriptor`, `SupportLevel`, `OptionDescriptor`, `OperationHandler`, `InputSource`, `StagingOutputSink`, `TransientSecret`, `OperationResult`).
- [x] Specifies the `.citmod` archive structure and `module-manifest.json` schema with cryptographic verification rules.
- [x] Enforces UI decoupling through declarative `OptionDescriptor` records (`ESSENTIAL` vs. `ADVANCED`).
- [x] Specifies the binary IPC protocol and heartbeat/cancellation enforcement for isolated helper processes.
- [x] Defines the 7-point `ModuleContractTestHarness` required for all official modules.
