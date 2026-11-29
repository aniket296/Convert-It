# Document 2: Master Software Requirements Specification (SRS)
**Project:** Convert It — Offline-First Windows Document Toolkit & Universal File Extractor  
**Document Version:** 1.0.0  
**Date:** 2026-11-28  
**Status:** Authoritative Specification  
**Related Documents:** [`00-Requirements-Traceability-Matrix.md`](00-Requirements-Traceability-Matrix.md), [`01-Project-Audit-Report.md`](01-Project-Audit-Report.md)

---

## 1. Purpose, Scope, and Assumptions

### 1.1 Purpose
This Master Software Requirements Specification (SRS) defines the complete functional, non-functional, security, privacy, user interface, installer, and module architecture requirements for **Convert It** (*Offline-First Windows Document Toolkit & Universal File Extractor*). It serves as the single authoritative contract for all specialized AI implementation and testing agents.

### 1.2 Product Scope
Convert It unifies 18 functional domains—including an iLovePDF-like document toolkit, universal archive/file extractor, multi-format converter, data transformer, media/image processor, developer binary inspector, database analyzer, CAD/GIS/3D/scientific inspector, cryptographic toolset, and visual workflow engine—into one modular, offline-first Windows 10/11 desktop application built on **Java 21 LTS** and **JavaFX**.

### 1.3 Key Assumptions & Constraints
1. **Strict Offline Operation:** No feature may depend on external cloud processing APIs or internet connectivity for normal file operations (`REQ-PRV-001`).
2. **Zero AI Models:** Neither local LLM/ML inference engines nor remote AI APIs are permitted (`REQ-PRV-005`). Traditional deterministic algorithms (e.g., deterministic heuristic layout parsing, classical optical character recognition via Tesseract in an optional module) are clearly distinguished from generative AI.
3. **Zero Operation History:** The application is stateless across sessions regarding user files (`REQ-PRV-008`).
4. **Honest Format Matrix:** Every format and operation pair must declare one of six explicit support levels (`REQ-OPS-004`).

---

## 2. Format Support Level Classification Standard

To prevent overpromising (`REQ-OPS-004`, Design Rule 7.A), every format and operation registered in Convert It must declare one of the following six deterministic `SupportLevel` values:

| Support Level Enum | UI Badge | Definition & Behavioral Contract |
| :--- | :--- | :--- |
| **`FULL`** | `Fully Supported` | Complete read, write, validation, and structural transformation coverage for standard-compliant files of this format. |
| **`LIMITED`** | `Supported with Limitations` | Core content (e.g., text, tables, primary streams) is accurately processed, but specific advanced/proprietary features (e.g., complex 3D animations in PDF, custom VBA macros, proprietary CAD shaders) are omitted or flattened with an explicit warning. |
| **`READ_ONLY`** | `Read-Only Inspection` | Structure, metadata, headers, tables, or previews can be inspected and exported to structured reports (`JSON`/`CSV`/`TXT`), but the native format cannot be modified or written back. |
| **`PARTIAL_RECOVERY`** | `Partial Extraction / Recovery` | Best-effort carving, salvage, or stream extraction from damaged, truncated, or undocumented container formats. Always produces an item-level recovery integrity report. |
| **`EXPERIMENTAL`** | `Experimental` | Available only in **Beta** or **Developer Preview** modules; functional on common test fixtures but subject to edge-case instability. Never installed by default in Basic, Pro, or Master profiles. |
| **`UNSUPPORTED`** | `Unsupported` | Explicitly recognized by magic bytes/extension so the app can give a clear, honest explanation (e.g., DRM-encrypted streams, proprietary RAR creation) rather than a generic crash. |

---

## 3. Functional Requirements by Product Domain

### 3.1 Core Application & Operation Catalogue (`REQ-GUI-001` – `REQ-GUI-005`)
- **FR-COR-01 (Operation Discovery):** The application shall provide a real-time searchable operation catalogue organized into top-level Categories and Subcategories, filterable by keyword, input file extension, output file extension, and installation status.
- **FR-COR-02 (Module Availability Awareness):** Operations belonging to uninstalled modules shall remain discoverable in the catalogue (tagged with their required module and profile) with a one-click shortcut to open the in-app Module Manager, or can be filtered out via a *"Show Installed Only"* toggle.
- **FR-COR-03 (Uniform 8-Stage Pipeline):** Every operation shall execute through the standardized 8-stage workflow:
  ```mermaid
  flowchart LR
      A["1. Open App"] --> B["2. Select Operation"]
      B --> C["3. Select Files/Folders"]
      C --> D["4. Configure Options"]
      D --> E["5. Pre-Flight Validate"]
      E --> F["6. Process (Staged)"]
      F --> G["7. Preview & Inspect"]
      G --> H["8. Save Output"]
  ```
- **FR-COR-04 (Batch & Folder Selection):** Users shall be able to add individual files, multiple files via drag-and-drop, or entire directory trees with recursive filters (include/exclude globs, size bounds, modification date ranges).
- **FR-COR-05 (Pre-Flight Validation):** Before processing begins, the core engine shall verify file readability, magic-byte format detection (never trusting file extensions alone), disk space availability in staging, password requirements, and format support level.
- **FR-COR-06 (Preview Before Save):** Output files are written to an isolated staging directory during step 6 (`Process`), allowing the user to preview rendered pages, extracted trees, tabular rows, diff highlights, or validation reports in step 7 (`Preview`) before committing to the final user-selected destination in step 8 (`Save Output`).

### 3.2 Domain 1: PDF & Document Toolkit (`REQ-DOM-001`)
1. **Structural Operations (`FULL`):** Merge multiple PDFs (with page-range selection), Split PDF (by page ranges, fixed intervals, bookmark levels, or target file size ceiling), Extract Pages, Delete Pages, Reorder/Rotate Pages.
2. **Optimization & Enhancement (`FULL` / `LIMITED`):** Compress PDF (configurable image downsampling & stream recompression), Add Text/Image Watermarks, Add Page Numbers / Headers / Footers, Flatten Form Fields & Annotations, Repair Damaged XRef Tables (`PARTIAL_RECOVERY`).
3. **Security & Redaction (`FULL`):** Encrypt PDF (AES-256 with transient password entry), Unlock PDF (given user's transient password), Strip Metadata/XMP/JavaScript actions, True Content Redaction (permanently removing underlying glyphs/image regions from content streams, not merely drawing black rectangles).
4. **Conversions (`FULL` / `LIMITED`):** PDF to Images (`PNG`, `JPEG`, `TIFF`, `WEBP` at configurable DPI), PDF to Text / Markdown / HTML / JSON (structural extraction), Images to PDF, Office Documents to PDF (`LIMITED` layout fidelity for pure-Java engine, documented clearly).

### 3.3 Domain 2: Office & Document Processing (`REQ-DOM-002`)
1. **Word Processing (`DOCX`, `ODT`, `RTF`, `TXT`, `MD`):** Extract text, embedded images, comments, revisions, and document properties; sanitize hidden metadata/track-changes; convert between `DOCX`, `Markdown`, `HTML`, `TXT`, and `PDF`.
2. **Spreadsheets (`XLSX`, `ODS`, `CSV`, `TSV`):** Multi-sheet conversion to `CSV`/`JSON`/`SQL`/`Parquet`/`HTML`/`Markdown` tables; sheet splitting and merging; formula evaluation or formula-to-value flattening; streaming parsing for 1M+ row sheets.
3. **Presentations (`PPTX`, `ODP`) & eBooks (`EPUB`):** Slide text/notes/media extraction, slide-to-image/PDF export, `EPUB` chapter/asset extraction and conversion to `Markdown`/`HTML`/`TXT`.

### 3.4 Domain 3: Universal File Extractor & Archive Management (`REQ-DOM-003`)
1. **Supported Extraction Formats:** `ZIP`, `7Z`, `TAR`, `GZ`, `TGZ`, `BZ2`, `XZ`, `ZSTD`, `LZ4`, `BROTLI`, `RAR` (v4/v5 extract-only), `CAB`, `ISO`, `UDF`, `WIM`, `MSI` (table & cab stream extraction), `AR`, `CPIO`, `DEB`, `RPM`, `VHD`/`VHDX` (read-only partition/file listing & extraction).
2. **Supported Archive Creation Formats:** `ZIP` (Deflate/Zstd, AES-256 encryption), `7Z` (LZMA2, AES-256 header+payload encryption), `TAR` (`GZ`, `BZ2`, `XZ`, `ZSTD`).
3. **Archive Workbench Features:** Browse nested archives without full upfront extraction; extract selected sub-paths; test archive integrity; convert archive format (e.g., `.rar` -> `.7z`); recover undamaged entries from partially corrupted archives (`PARTIAL_RECOVERY`).

### 3.5 Domain 4: Data Extraction, Transformation & AI-Ready Exports (`REQ-DOM-004`, `REQ-PRV-006`)
1. **Tabular & Hierarchical Conversions:** Bidirectional transformation across `CSV`, `TSV`, `JSON`, `JSON Lines (.jsonl)`, `XML`, `YAML`, `TOML`, `INI`/`.properties`, Apache `Parquet`, Apache `Avro`, and Excel `XLSX`.
2. **Schema & Query Operations:** JSON Schema / XML XSD validation, JSONPath / XPath extraction, CSV column projection/filtering/sorting/deduplication/join, encoding conversion (`UTF-8`, `UTF-16`, `Windows-1252`, `Shift-JIS`, `ISO-8859-1` with BOM control and line-ending normalization `CRLF` <-> `LF`).
3. **Deterministic AI-Ready Document Export:** Convert heterogeneous document folders (PDF, DOCX, HTML, EPUB, CSV) into clean, deterministic, chunked or structured `JSONL` / `Markdown` / `TXT` packages with structural headings and page/section provenance metadata—100% locally without any AI model or embedding generator.

### 3.6 Domain 5: Image, Audio & Video Processing (`REQ-DOM-005`)
1. **Image Toolkit:** Format conversion (`PNG`, `JPEG`, `WEBP`, `TIFF`, `BMP`, `GIF`, `ICO`, `SVG` rasterization, `PSD`/`RAW` read-only layer/preview extraction), batch resize/crop/rotate/flip, contact-sheet generator, ICC profile & EXIF/IPTC/XMP metadata inspection and stripping.
2. **Offline Classical OCR Module (`mod-ocr-tesseract`):** Optional locally executed Tesseract OCR module converting scanned PDFs/images into searchable PDFs or plain text/Markdown (`LIMITED` to installed language traineddata packs; zero network activity).
3. **Audio & Video Toolkit (`mod-media-ffmpeg`):** Container remuxing (`MP4`, `MKV`, `MOV`, `WEBM`, `AVI`), audio extraction/conversion (`MP3`, `FLAC`, `WAV`, `AAC`, `OGG`, `OPUS`), video trimming/splitting without re-encoding (keyframe copy) or with transcoding, subtitle track (`SRT`/`VTT`/`ASS`) extraction and conversion, metadata tag editing/stripping, frame/thumbnail extraction.

### 3.7 Domain 6: Binary, Executable & Developer Tools (`REQ-DOM-006`)
1. **Static Binary & Executable Inspector:** Read-only structural parsing of Windows `PE` (`.exe`, `.dll`, `.sys`), Linux `ELF`, macOS `Mach-O`, Java `.class` / `.jar` / `.jmod`, and `.NET` CLI metadata headers. Extracts sections, imports, exports, version resources, manifest XML, Authenticode signature metadata, and embedded icons/resources.
2. **Forensic & Low-Level Analysis:** Streaming Hex Viewer (supports 100+ GB files via `SeekableByteChannel`), ASCII/UTF-16 strings extraction, Shannon entropy block mapping, magic-byte file signature identification (libmagic/Tika signatures), and embedded sub-file signature scanning (static carving of embedded PNG/JPEG/ZIP/PDF streams inside binary blobs).
3. **Developer Utilities:** Base64/Base32/Hex encoder-decoder, JWT offline structure decoder & signature verifier (given public key), X.509 certificate (`.pem`, `.crt`, `.der`) inspector, regex tester over files, and source code formatting/minification (`JSON`, `XML`, `SQL`, `HTML`, `CSS`).

### 3.8 Domain 7: Database Analysis (`REQ-DOM-007`)
1. **Supported Formats:** `SQLite 3` (`.db`, `.sqlite`, `.sqlite3`), `DuckDB`, dBASE (`.dbf`), Microsoft Access (`.mdb`, `.accdb` via Jackcess read-only), and raw `.sql` DDL/DML dumps.
2. **Operations (`READ_ONLY` on source DB):** Inspect tables, views, indexes, triggers, and ER schema diagrams; run read-only `SELECT` filters; export tables or query results to `CSV`, `JSON`, `JSONL`, `Parquet`, `XLSX`, `Markdown`, or `SQL INSERT` scripts; verify SQLite integrity (`PRAGMA integrity_check`).

### 3.9 Domain 8: CAD, GIS, 3D & Scientific Specialist Processing (`REQ-DOM-008`)
1. **CAD & 3D Mesh Toolkit:** Inspect vertex/face/material counts, bounding boxes, and metadata; extract textures; convert between supported 3D mesh formats (`STL` ASCII/Binary, `OBJ`+`MTL`, `PLY`, `glTF 2.0` / `GLB`, `OFF`) and 2D vector `DXF` -> `SVG`/`PDF`/`JSON` entity table (`LIMITED` to 2D geometry entities).
2. **GIS & Geospatial Toolkit:** Inspect coordinate reference systems (CRS), feature tables, and geometry bounds; convert between `GeoJSON`, `KML`/`KMZ`, `GPX`, `Esri Shapefile (.shp/.dbf/.shx)`, `WKT`/`WKB`, and `CSV` (with lat/lon or WKT columns).
3. **Scientific & Medical Formats:**
   - **DICOM (`.dcm`):** Read-only tag inspector, pixel frame export to `PNG`/`TIFF`, and deterministic batch **DICOM Anonymizer** (stripping patient PHI tags per DICOM PS3.15 Basic Profile while preserving study structure).
   - **NetCDF / HDF5 / FITS:** Inspect dimensions, variables, attributes, and headers; export 1D/2D data slices and FITS image planes to `CSV`, `JSON`, `PNG`, or `TIFF`.
   - **Academic References:** Bidirectional conversion and deduplication across `BibTeX (.bib)`, `RIS`, `EndNote XML`, `CSL-JSON`, and formatted Markdown bibliographies.

### 3.10 Domain 9: Comparison, Recovery, Search, Encryption & Workflows (`REQ-DOM-009`, `REQ-DOM-010`)
1. **File Comparison & Duplicate Detection:**
   - Diff: Byte-level binary diff, line/word text diff, structured JSON/XML/YAML tree diff, CSV/XLSX key-based table diff, and PDF text/visual overlay diff.
   - Duplicate Finder: Fast two-stage size + cryptographic hash (`BLAKE3` / `SHA-256`) duplicate scanner across user-selected directories with exportable duplicate reports (no automatic deletion; manual review with mandatory confirmation).
2. **File Recovery & Repair (`PARTIAL_RECOVERY`):** ZIP central directory reconstruction, PDF XRef stream rebuilding, corrupted text encoding salvage, and signature-based file carving from raw unencrypted disk/image blobs.
3. **Ephemeral Search & Metadata Analyzer:** Session-only full-text and metadata search across a user-selected directory or archive; aggregates file type distribution, size histograms, and metadata anomalies; purged completely upon tab/app close (`REQ-PRV-008`).
4. **Encryption, Hashing & Verification:**
   - Hashing: Batch calculation and verification of `MD5` (legacy verification labeled appropriately), `SHA-1`, `SHA-256`, `SHA-512`, `SHA3-256`, `BLAKE3`, and `CRC32`, with `.sha256` / `.sfv` manifest generation and verification.
   - Encryption: Authenticated file/folder container encryption using `AES-256-GCM` or `ChaCha20-Poly1305` with `Argon2id` key derivation and transient zeroized password buffers (`REQ-SAF-010`).
5. **Visual Workflow Automation (`REQ-DOM-010`):** Node-based DAG pipeline builder allowing users to chain compatible operations (output of Node $A$ feeds input of Node $B$ via managed staging), validate type compatibility, run batch files through the pipeline, and save reusable `.citflow` templates free of any file path history.

---

## 4. Non-Functional Requirements (NFRs)

### 4.1 Privacy & Zero-Footprint Guarantees
- **NFR-PRV-01 (Air-Gapped Capability):** 100% of installed document/file operations shall execute with zero degradation when all network adapters are disabled.
- **NFR-PRV-02 (Zero-History Post-Condition):** After a user closes Convert It, a forensic diff of the Windows filesystem and registry before vs. after processing a file (excluding the user's explicitly saved output file and any user-modified app theme/preference or workflow template) shall contain **zero occurrences** of the input file's name, path, SHA hash, or content bytes.
- **NFR-PRV-03 (Zero Background Lifetime):** Within 3,000 ms of main window closure, zero OS processes (`ConvertIt.exe`, java workers, or native helper binaries) shall remain running in the Windows process table.

### 4.2 Security & File Safety Guarantees
- **NFR-SEC-01 (Source Immutability):** All input file handles opened by the core or modules shall strictly prohibit write access (`READ` only).
- **NFR-SEC-02 (Decompression Bomb Caps):** Archive and stream extractors shall enforce configurable safety ceilings (default: max expansion ratio `100:1`, max single extracted entry `10 GB`, max nested archive depth `5`, max total extracted files per archive `100,000`), aborting cleanly on violation unless the user explicitly overrides the limit for a trusted large archive.
- **NFR-SEC-03 (Path Traversal Immunity):** Every archive entry path must be canonicalized via `targetRoot.resolve(entryName).normalize()` and verified to start with `targetRoot` before any directory or file creation; symlinks/junctions pointing outside `targetRoot` are blocked.
- **NFR-SEC-04 (Cryptographic Module Verification):** No module package (`.citmod`) or shared engine shall be installed or loaded unless its Ed25519 signature validates against the pinned official Convert It Release Signing Public Key (or an explicit developer-mode local key configured only in a developer build).

### 4.3 Performance, Scalability & Resource Management
- **NFR-PERF-01 (UI Responsiveness):** No file I/O, parsing, or cryptographic operation may run on the JavaFX Application Thread. UI frame times during active background jobs shall remain $\le 16.7\text{ ms}$ (60 FPS) for navigation and progress updates.
- **NFR-PERF-02 (Large File Streaming):** Streaming-capable operations (archives, hashing, encryption, hex inspection, CSV/JSONL transformations, media transcoding) shall support individual files up to **50 GB+** while keeping JVM heap consumption bounded below the configured heap ceiling (default 1–2 GB).
- **NFR-PERF-03 (Cold Startup Time):** Application cold launch to interactive Operation Catalogue on a standard Windows 10/11 SSD system shall complete in $\le 1.8\text{ seconds}$ (achieved via lazy module discovery and metadata caching).
- **NFR-PERF-04 (Cancellation Latency):** User-initiated job cancellation shall halt worker processing, terminate any active child helper process, and begin staging cleanup within $\le 500\text{ ms}$.

### 4.4 Usability, Accessibility & Maintainability
- **NFR-USA-01 (Keyboard & Accessibility):** 100% of primary workflows (searching catalogue, selecting files, running a job, previewing, and saving output) shall be operable via keyboard shortcuts and standard Tab traversal with WCAG 2.1 AA contrast ratios in High-Contrast theme mode.
- **NFR-MNT-01 (Centralized Core Services):** Modules shall have zero direct access to JavaFX stage management, raw `System.exit()`, unmanaged `new Thread()`, or ad-hoc temp directories (`java.io.tmpdir`). All such services are mediated by the Core API (`Doc 4`).

---

## 5. Master SRS Acceptance Criteria Checklist

- [x] Every requirement from Section 4 of the Master Prompt is represented with measurable verification criteria.
- [x] Traceability links back to [`00-Requirements-Traceability-Matrix.md`](00-Requirements-Traceability-Matrix.md) (`REQ-FND-*`, `REQ-PRV-*`, `REQ-SAF-*`, `REQ-GUI-*`, `REQ-INS-*`, `REQ-MOD-*`, `REQ-DOM-*`, `REQ-OPS-*`).
- [x] Format support levels (`FULL`, `LIMITED`, `READ_ONLY`, `PARTIAL_RECOVERY`, `EXPERIMENTAL`, `UNSUPPORTED`) are formally defined.
- [x] Strict exclusions (No AI models, No telemetry, No operation history, No automatic overwrites, No background processes after exit, No antivirus claims, No password storage, No printing) are codified as hard invariants.
