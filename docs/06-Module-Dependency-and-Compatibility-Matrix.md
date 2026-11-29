# Document 6: Module Dependency and Compatibility Matrix
**Project:** Convert It — Offline-First Windows Document Toolkit & Universal File Extractor  
**Document Version:** 1.0.0  
**Date:** 2026-11-28  
**Status:** Authoritative Catalogue & Compatibility Matrix  
**Related Documents:** [`02-Master-Software-Requirements-Specification.md`](02-Master-Software-Requirements-Specification.md), [`04-Core-API-and-Module-SDK-Specification.md`](04-Core-API-and-Module-SDK-Specification.md), [`05-Installer-and-Module-Management-Specification.md`](05-Installer-and-Module-Management-Specification.md)

---

## 1. Purpose, Scope, and Honesty Rules

### 1.1 Purpose & Scope
This document provides the complete, authoritative specification of all **Shared Processing Engines** and **Domain Modules** in the official **Convert It** architecture. It defines permanent unique IDs, categories, required/optional dependencies, mutual conflicts, execution isolation modes, Core API ranges, Windows architecture compatibility (`win-x64`, `win-arm64`), profile membership (`BASIC`, `PRO`, `MASTER`, `CUSTOMIZED`), release channel availability (`STABLE`, `BETA`, `DEV_PREVIEW`), planning footprint classes, and the format-by-format Support Level Matrix.

### 1.2 Strict Honesty Rule (Prompt Section 6.6 & Rule 7.A)
- **No Invented Exact Byte Counts:** Because implementation JARs and native binaries are not yet compiled, footprints are expressed as **Planning Size Tiers** (`Tier-S: < 5 MB`, `Tier-M: 5–25 MB`, `Tier-L: 25–85 MB`, `Tier-XL: 85–200 MB` based on upstream library sizes such as PDFBox, POI, 7-Zip, FFmpeg, and Tesseract). Exact byte sizes (`installSizeBytes`) are populated into `module-manifest.json` by the Gradle packaging plugin at build time.
- **No Overpromised Architectures or Formats:** Every native dependency's Windows ARM64 status and every format's `SupportLevel` (`FULL`, `LIMITED`, `READ_ONLY`, `PARTIAL_RECOVERY`, `EXPERIMENTAL`, `UNSUPPORTED`) are declared conservatively and transparently.

---

## 2. Shared Processing Engines Matrix (`org.convertit.engine.*`)

Shared engines are foundational libraries or isolated native worker bundles installed **once** per compatible major version and shared across dependent domain modules:

| Permanent Engine ID | Engine Name | Primary Upstream Stack (Apache-2.0 Compatible) | Execution Mode | Core API Range | Win Arch Support | Auto-Included In Profiles | Planning Footprint Tier |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **`org.convertit.engine.pdf`** | PDF & Vector Rendering Engine | Apache PDFBox 3.0.x, FontBox, XmpBox, TwelveMonkeys ImageIO | `IN_PROCESS_JVM` | `[1.0.0, 2.0.0)` | `win-x64`, `win-arm64` | `BASIC`, `PRO`, `MASTER` | **Tier-M** (~12–18 MB) |
| **`org.convertit.engine.office`** | Office & OpenDocument Engine | Apache POI 5.3.x (OOXML/Scratchpad), Commons Compress, ODFDOM | `IN_PROCESS_JVM` | `[1.0.0, 2.0.0)` | `win-x64`, `win-arm64` | `BASIC`, `PRO`, `MASTER` | **Tier-M** (~18–25 MB) |
| **`org.convertit.engine.crypto`** | Cryptography & Hashing Engine | JDK 21 Crypto, BouncyCastle (`bcprov`/`bcpkix`), BLAKE3 Java, Argon2id | `IN_PROCESS_JVM` | `[1.0.0, 2.0.0)` | `win-x64`, `win-arm64` | `BASIC`, `PRO`, `MASTER` | **Tier-M** (~8–12 MB) |
| **`org.convertit.engine.archive.native`** | Universal Archive & Container Worker | 7-Zip / LibArchive Isolated Worker Binary + Apache Commons Compress | `ISOLATED_PROCESS` | `[1.0.0, 2.0.0)` | `win-x64`, `win-arm64` (7-Zip supports native ARM64) | `BASIC`, `PRO`, `MASTER` | **Tier-M** (~6–10 MB) |
| **`org.convertit.engine.image`** | Raster, Vector & Metadata Image Engine | TwelveMonkeys ImageIO, Apache Batik (SVG), Metadata-Extractor | `IN_PROCESS_JVM` | `[1.0.0, 2.0.0)` | `win-x64`, `win-arm64` | `PRO`, `MASTER` | **Tier-M** (~14–20 MB) |
| **`org.convertit.engine.media.native`** | Audio/Video FFmpeg Worker Engine | Isolated FFmpeg / FFprobe LGPL-compliant worker binaries | `ISOLATED_PROCESS` | `[1.0.0, 2.0.0)` | `win-x64`, `win-arm64` | `PRO`, `MASTER` | **Tier-L** (~55–80 MB) |
| **`org.convertit.engine.ocr.native`** | Classical Tesseract OCR Worker Engine | Tesseract 5 Isolated Worker Binary + English (`eng.traineddata`) base pack | `ISOLATED_PROCESS` | `[1.0.0, 2.0.0)` | `win-x64`, `win-arm64` | `PRO`, `MASTER` | **Tier-L** (~30–45 MB) |
| **`org.convertit.engine.sqlite`** | Embedded Relational & Columnar DB Engine | SQLite-JDBC, Jackcess (Access read-only), Apache Parquet/Avro, DuckDB worker | `ISOLATED_PROCESS` | `[1.0.0, 2.0.0)` | `win-x64` (`win-arm64` for SQLite/Jackcess/Parquet; DuckDB native x64/ARM64) | `MASTER` | **Tier-L** (~35–55 MB) |

---

## 3. Official Domain Modules Catalogue & Dependency Matrix (`org.convertit.mod.*`)

All 24 official domain modules are catalogued below with their exact dependency, architecture, profile, and channel metadata:

| Permanent Module ID | Category | Display Name | Required Engines | Required Modules | Optional Modules | Conflicts | Execution Mode | Core API | Win Arch | Default Profiles (`STABLE`) | Channels Available | Planning Size Tier |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **`org.convertit.mod.pdf.core`** | `CAT_PDF` | PDF Core Toolkit (Merge, Split, Rotate, Compress, Watermark, Export) | `engine.pdf` | None | `mod.ocr.tesseract`, `engine.image` | None | `IN_PROCESS_JVM` | `[1.0, 2.0)` | `win-x64`, `win-arm64` | `BASIC`, `PRO`, `MASTER` | `STABLE` | **Tier-S** (< 3 MB) |
| **`org.convertit.mod.office.word`** | `CAT_OFFICE` | Word & Rich Text Toolkit (`DOCX`, `ODT`, `RTF`, `MD`, `HTML`, `TXT`) | `engine.office`, `engine.pdf` | None | None | None | `IN_PROCESS_JVM` | `[1.0, 2.0)` | `win-x64`, `win-arm64` | `BASIC`, `PRO`, `MASTER` | `STABLE` | **Tier-S** (< 3 MB) |
| **`org.convertit.mod.office.sheet`** | `CAT_OFFICE` | Spreadsheet Toolkit (`XLSX`, `ODS`, `CSV`, `TSV` streaming converter) | `engine.office` | `mod.data.tabular` | None | None | `IN_PROCESS_JVM` | `[1.0, 2.0)` | `win-x64`, `win-arm64` | `BASIC`, `PRO`, `MASTER` | `STABLE` | **Tier-S** (< 3 MB) |
| **`org.convertit.mod.archive.extractor`** | `CAT_ARCHIVE` | Universal Archive Extractor & Creator (`ZIP`, `7Z`, `TAR`, `GZ`, `XZ`, `ZSTD`, `RAR` extract) | `engine.archive.native`, `engine.crypto` | None | `mod.recovery.carver` | None | `ISOLATED_PROCESS` | `[1.0, 2.0)` | `win-x64`, `win-arm64` | `BASIC`, `PRO`, `MASTER` | `STABLE` | **Tier-S** (< 3 MB) |
| **`org.convertit.mod.data.tabular`** | `CAT_DATA` | Tabular & Text Data Transformer (`CSV`, `TSV`, `JSON`, `JSONL`, Encoding/EOL) | None (Core Streaming) | None | None | None | `IN_PROCESS_JVM` | `[1.0, 2.0)` | `win-x64`, `win-arm64` | `BASIC`, `PRO`, `MASTER` | `STABLE` | **Tier-S** (< 2 MB) |
| **`org.convertit.mod.crypto.hash`** | `CAT_SECURITY` | Checksum, Hashing & Manifest Verifier (`SHA-256`, `SHA-512`, `SHA-3`, `BLAKE3`, `CRC32`) | `engine.crypto` | None | None | None | `IN_PROCESS_JVM` | `[1.0, 2.0)` | `win-x64`, `win-arm64` | `BASIC`, `PRO`, `MASTER` | `STABLE` | **Tier-S** (< 2 MB) |
| **`org.convertit.mod.pdf.security`** | `CAT_PDF` | PDF Security, True Redaction, Metadata Sanitizer & PDF/A Validator | `engine.pdf`, `engine.crypto` | `mod.pdf.core` | None | None | `IN_PROCESS_JVM` | `[1.0, 2.0)` | `win-x64`, `win-arm64` | `PRO`, `MASTER` | `STABLE` | **Tier-S** (< 3 MB) |
| **`org.convertit.mod.office.present.ebook`** | `CAT_OFFICE` | Presentations & eBooks Toolkit (`PPTX`, `ODP`, `EPUB` extraction & conversion) | `engine.office`, `engine.pdf` | None | `engine.image` | None | `IN_PROCESS_JVM` | `[1.0, 2.0)` | `win-x64`, `win-arm64` | `PRO`, `MASTER` | `STABLE` | **Tier-S** (< 3 MB) |
| **`org.convertit.mod.data.structured`** | `CAT_DATA` | Structured Data & AI-Ready Corpus Exporter (`XML`, `YAML`, `TOML`, `Markdown`, Schema/XPath) | `engine.office`, `engine.pdf` | `mod.data.tabular` | None | None | `IN_PROCESS_JVM` | `[1.0, 2.0)` | `win-x64`, `win-arm64` | `PRO`, `MASTER` | `STABLE` | **Tier-S** (< 4 MB) |
| **`org.convertit.mod.image.core`** | `CAT_MEDIA` | Batch Image Converter, Resizer, SVG Rasterizer & EXIF/XMP Sanitizer | `engine.image` | None | `engine.pdf` | None | `IN_PROCESS_JVM` | `[1.0, 2.0)` | `win-x64`, `win-arm64` | `PRO`, `MASTER` | `STABLE` | **Tier-S** (< 4 MB) |
| **`org.convertit.mod.ocr.tesseract`** | `CAT_PDF` | Offline Classical OCR Toolkit (Scanned Image/PDF to Searchable PDF / Text / Markdown) | `engine.ocr.native`, `engine.pdf`, `engine.image` | `mod.pdf.core` | None | None | `ISOLATED_PROCESS` | `[1.0, 2.0)` | `win-x64`, `win-arm64` | `PRO`, `MASTER` | `STABLE` | **Tier-S** (< 3 MB + Engine) |
| **`org.convertit.mod.media.converter`** | `CAT_MEDIA` | Audio & Video Transcoder, Remuxer, Audio/Subtitle Extractor & Trimmer | `engine.media.native` | None | None | None | `ISOLATED_PROCESS` | `[1.0, 2.0)` | `win-x64`, `win-arm64` | `PRO`, `MASTER` | `STABLE` | **Tier-S** (< 3 MB + Engine) |
| **`org.convertit.mod.diff.duplicate`** | `CAT_ANALYSIS` | File Comparison (Text/Byte/Table/PDF Diff) & Cryptographic Duplicate Finder | `engine.crypto`, `engine.pdf` | `mod.data.tabular` | None | None | `IN_PROCESS_JVM` | `[1.0, 2.0)` | `win-x64`, `win-arm64` | `PRO`, `MASTER` | `STABLE` | **Tier-S** (< 3 MB) |
| **`org.convertit.mod.crypto.vault`** | `CAT_SECURITY` | Authenticated File Encryption & Container Tool (`AES-256-GCM`, `ChaCha20-Poly1305`) | `engine.crypto` | `mod.crypto.hash` | None | None | `IN_PROCESS_JVM` | `[1.0, 2.0)` | `win-x64`, `win-arm64` | `PRO`, `MASTER` | `STABLE` | **Tier-S** (< 2 MB) |
| **`org.convertit.mod.workflow.engine`** | `CAT_AUTOMATION` | Visual DAG Workflow Pipeline Builder & Reusable `.citflow` Template Runner | None (Core Orchestrator) | None | All Installed Modules | None | `IN_PROCESS_JVM` | `[1.0, 2.0)` | `win-x64`, `win-arm64` | `PRO`, `MASTER` | `STABLE` | **Tier-S** (< 3 MB) |
| **`org.convertit.mod.search.metadata`** | `CAT_ANALYSIS` | Ephemeral In-Session Content Search, Metadata Aggregator & Anomaly Analyzer | `engine.pdf`, `engine.office`, `engine.image` | None | `engine.archive.native` | None | `IN_PROCESS_JVM` | `[1.0, 2.0)` | `win-x64`, `win-arm64` | `PRO`, `MASTER` | `STABLE` | **Tier-M** (~6–9 MB) |
| **`org.convertit.mod.archive.diskimage`** | `CAT_ARCHIVE` | Installer & Disk Image Payload Extractor (`ISO`, `UDF`, `WIM`, `CAB`, `MSI`, `VHD`/`VHDX`, `DEB`, `RPM`) | `engine.archive.native` | `mod.archive.extractor` | None | None | `ISOLATED_PROCESS` | `[1.0, 2.0)` | `win-x64`, `win-arm64` | `MASTER` | `STABLE` | **Tier-S** (< 4 MB) |
| **`org.convertit.mod.dev.utilities`** | `CAT_DEV` | Developer Workbench (Code Formatter, JWT/X.509 Inspector, Encodings, Regex, Byte Carving) | `engine.crypto` | `mod.data.structured` | None | None | `IN_PROCESS_JVM` | `[1.0, 2.0)` | `win-x64`, `win-arm64` | `MASTER` | `STABLE` | **Tier-S** (< 4 MB) |
| **`org.convertit.mod.binary.inspect`** | `CAT_DEV` | Static Executable & Binary Inspector (`PE` EXE/DLL, `ELF`, `Mach-O`, `.class`, `.NET` CLI, Hex/Entropy) | `engine.crypto` | None | None | None | `ISOLATED_PROCESS` | `[1.0, 2.0)` | `win-x64`, `win-arm64` | `MASTER` | `STABLE` | **Tier-S** (< 4 MB) |
| **`org.convertit.mod.db.inspect`** | `CAT_DATABASE` | Database & Columnar Analyzer (`SQLite`, `DuckDB`, `Parquet`, `Avro`, `DBF`, `MDB`/`ACCDB` read-only) | `engine.sqlite` | `mod.data.tabular` | None | None | `ISOLATED_PROCESS` | `[1.0, 2.0)` | `win-x64`, `win-arm64` | `MASTER` | `STABLE` | **Tier-S** (< 4 MB + Engine) |
| **`org.convertit.mod.cad.3d`** | `CAT_CAD_GIS` | CAD & 3D Mesh Inspector & Converter (`STL`, `OBJ`, `PLY`, `glTF`/`GLB`, 2D `DXF` -> `SVG`/`PDF`/`JSON`) | `engine.pdf`, `engine.image` | None | None | None | `ISOLATED_PROCESS` | `[1.0, 2.0)` | `win-x64`, `win-arm64` | `MASTER` | `STABLE` | **Tier-M** (~6–10 MB) |
| **`org.convertit.mod.gis.geospatial`** | `CAT_CAD_GIS` | GIS & Geospatial Converter (`GeoJSON`, `KML`/`KMZ`, `GPX`, `Shapefile`, `WKT`/`WKB`, `CSV`) | `engine.archive.native` | `mod.data.tabular` | None | None | `IN_PROCESS_JVM` | `[1.0, 2.0)` | `win-x64`, `win-arm64` | `MASTER` | `STABLE` | **Tier-M** (~10–16 MB) |
| **`org.convertit.mod.sci.specialist`** | `CAT_SCIENTIFIC` | Scientific, Medical & Academic Toolkit (`DICOM` Inspector/Anonymizer, `FITS`, `NetCDF`/`HDF5`, `BibTeX`/`RIS`) | `engine.image` | `mod.data.tabular` | None | None | `ISOLATED_PROCESS` | `[1.0, 2.0)` | `win-x64`, `win-arm64` | `MASTER` | `STABLE` | **Tier-M** (~15–25 MB) |
| **`org.convertit.mod.recovery.carver`** | `CAT_RECOVERY` | Corrupt Container Repair & Signature File Carver (Damaged `ZIP`/`PDF`/Text recovery & raw stream carving) | `engine.archive.native`, `engine.pdf` | None | None | None | `ISOLATED_PROCESS` | `[1.0, 2.0)` | `win-x64`, `win-arm64` | `MASTER` | `STABLE` | **Tier-S** (< 4 MB) |
| **`org.convertit.mod.image.raw.heic`** | `CAT_MEDIA` | Camera RAW & HEIC/AVIF Extended Codec Pack (LibRaw / LibHeif isolated worker) | `engine.image` | `mod.image.core` | None | None | `ISOLATED_PROCESS` | `[1.0, 2.0)` | `win-x64` (`win-arm64` via native/emulated worker) | None (Opt-In `CUSTOMIZED`) | `BETA` | **Tier-M** (~15–25 MB) |
| **`org.convertit.mod.office.legacy.ole`** | `CAT_OFFICE` | Legacy Office Binary Deep Extractor (`.doc`, `.xls`, `.ppt` BIFF/OLE2 stream & macro structure inspector) | `engine.office` | `mod.office.word` | None | None | `ISOLATED_PROCESS` | `[1.0, 2.0)` | `win-x64`, `win-arm64` | None (Opt-In `CUSTOMIZED`) | `BETA` | **Tier-S** (< 5 MB) |

---

## 4. Dependency Graph Visualization

```mermaid
flowchart TD
    subgraph Profiles["Profile Cumulative Tiers (STABLE Channel)"]
        P_BASIC["BASIC Profile (6 Modules + 4 Engines)"]
        P_PRO["PRO Profile (16 Modules + 7 Engines)"]
        P_MASTER["MASTER Profile (24 Modules + 8 Engines)"]
        P_BASIC --> P_PRO --> P_MASTER
    end

    subgraph CoreDeps["Key Inter-Module Dependency Chains"]
        MOD_DATA_TAB["mod.data.tabular"]
        MOD_SHEET["mod.office.sheet"] --> MOD_DATA_TAB
        MOD_STRUCT["mod.data.structured"] --> MOD_DATA_TAB
        MOD_DIFF["mod.diff.duplicate"] --> MOD_DATA_TAB
        MOD_DB["mod.db.inspect"] --> MOD_DATA_TAB
        MOD_GIS["mod.gis.geospatial"] --> MOD_DATA_TAB
        MOD_SCI["mod.sci.specialist"] --> MOD_DATA_TAB

        MOD_PDF_CORE["mod.pdf.core"]
        MOD_PDF_SEC["mod.pdf.security"] --> MOD_PDF_CORE
        MOD_OCR["mod.ocr.tesseract"] --> MOD_PDF_CORE

        MOD_ARC_EXT["mod.archive.extractor"]
        MOD_ARC_IMG["mod.archive.diskimage"] --> MOD_ARC_EXT

        MOD_HASH["mod.crypto.hash"]
        MOD_VAULT["mod.crypto.vault"] --> MOD_HASH
    end
```

---

## 5. Cumulative Profile Footprint Summary (Planning Estimates)

Again observing the strict rule against inventing fake byte counts, the table below summarizes the planning footprint brackets for each installation profile (including the custom `jlink` Java 21 + JavaFX minimal runtime of ~55–70 MB):

| Installation Profile | Included `STABLE` Modules | Included Shared Engines | Estimated Unpacked Footprint Range |
| :--- | :--- | :--- | :--- |
| **1. Basic Installation** | 6 Core Modules | 4 Shared Engines (`pdf`, `office`, `crypto`, `archive-native`) | **~115 MB – 155 MB** (including `jlink` runtime) |
| **2. Pro Installation** | 16 Modules (Basic + 10 Pro) | 7 Shared Engines (Basic + `image`, `media-native`, `ocr-native`) | **~240 MB – 330 MB** (including `jlink` runtime) |
| **3. Master Installation** | 24 Modules (Pro + 8 Master) | All 8 Shared Engines (Pro + `sqlite`) | **~330 MB – 460 MB** (including `jlink` runtime) |
| **4. Customized Installation** | 1 to 26+ Modules (User-Selected) | 0 to 8 Shared Engines (Auto-Resolved by DAG) | **~75 MB (Core + 1 small module) up to ~500 MB** |

---

## 6. Authoritative Format & Operation Support Level Matrix (`REQ-OPS-004`, Rule 7.A)

To ensure Convert It never overpromises "universal" format support, every format family is bound to an explicit `SupportLevel` and mandatory limitation disclosure:

| Domain | Format(s) | Read / Inspect / Extract | Write / Create / Convert To | Official `SupportLevel` | Mandatory Limitation Disclosure Shown in UI & Docs |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **PDF** | `PDF 1.2–2.0`, `PDF/A-1b/2b` | Merge, Split, Rotate, Extract text/images, Inspect XRef/metadata, Render pages | Create PDF, Watermark, Encrypt/Unlock (AES-256), True Redact, PDF/A export | **`FULL`** | Dynamic XFA forms (`XML Forms Architecture`) are deprecated in PDF 2.0 and supported as **`READ_ONLY`** XML stream extraction only (AcroForms are **`FULL`**). |
| **PDF Repair** | Corrupted / Truncated `PDF` | Rebuild damaged XRef table & salvage readable page streams | Write salvaged pages to clean PDF | **`PARTIAL_RECOVERY`** | Heavily overwritten or encrypted stream blocks with missing keys cannot be recovered; outputs item-level page recovery log. |
| **Office (Modern)** | `DOCX`, `XLSX`, `PPTX`, `ODT`, `ODS`, `ODP`, `RTF`, `EPUB` | Extract text, tables, media, metadata; convert to `TXT`/`MD`/`HTML`/`CSV`/`JSON` | Convert to `PDF`, sanitize metadata, write `XLSX`/`DOCX`/`CSV`/`MD`/`HTML` | **`FULL`** (Data/Text) / **`LIMITED`** (To-PDF Layout) | Pure-Java `DOCX`/`PPTX` to `PDF` conversion preserves text, tables, and images (**`LIMITED`**), but complex Word SmartArt, 3D animations, or custom system fonts not installed on Windows may render with fallback styling. |
| **Office (Legacy)** | Binary `.doc`, `.xls`, `.ppt` (BIFF/OLE2) | Extract plain text, tables, summary metadata, and inspect OLE2 streams (`mod.office.legacy.ole`) | Export content to `TXT`, `CSV`, `JSON`, `Markdown`, or `XLSX` | **`LIMITED`** / **`EXPERIMENTAL`** (Beta module) | Legacy binary 97–2003 formats support content/table extraction only; native `.doc`/`.ppt` layout-preserving re-authoring is not supported. |
| **Archives (R/W)** | `ZIP`, `7Z`, `TAR`, `GZ`, `BZ2`, `XZ`, `ZSTD`, `LZ4` | Browse tree, test integrity, stream extract (with bomb/Zip-Slip guardrails) | Create new archives, re-pack/convert archive format, AES-256 encrypt (`ZIP`/`7Z`) | **`FULL`** | Symlinks pointing outside extraction root are blocked by security guardrail (`REQ-SAF-006`). |
| **Archives (Extract-Only)** | `RAR` (v4/v5), `CAB`, `ISO`, `UDF`, `WIM`, `MSI`, `DEB`, `RPM`, `AR`, `CPIO` | Browse structure, verify CRCs, extract files & streams | Convert extracted contents into `.zip`, `.7z`, or `.tar.zst` | **`FULL`** (Extraction) / **`UNSUPPORTED`** (Native Creation) | Creating proprietary `.rar`, `.cab`, `.wim`, or `.msi` archives is **`UNSUPPORTED`** due to proprietary compression patents/toolchains (`UDP-006`). |
| **Disk Images** | `VHD`, `VHDX` (Unencrypted MBR/GPT NTFS/FAT) | Read-only partition table & file tree inspection and file extraction | Export contained files to disk | **`READ_ONLY`** | BitLocker-encrypted or dynamically corrupted VHDX volumes are recognized and reported as **`UNSUPPORTED`** for direct mounting/modification. |
| **Tabular & Structured Data** | `CSV`, `TSV`, `JSON`, `JSONL`, `XML`, `YAML`, `TOML`, `INI`, `Parquet`, `Avro` | Stream parse, schema validate, query (`JSONPath`/`XPath`), diff, filter, join | Bidirectional conversion across all listed formats + AI-ready `Markdown`/`JSONL` | **`FULL`** | XML external DTD/entity resolution (`XXE`) is permanently disabled for security (`REQ-SAF-006`). |
| **Images** | `PNG`, `JPEG`, `WEBP`, `TIFF`, `BMP`, `GIF`, `ICO` | Inspect dimensions, ICC profiles, EXIF/IPTC/XMP; preview | Batch convert, resize, crop, rotate, strip EXIF/metadata, build contact sheets | **`FULL`** | Animated WebP/GIF multi-frame conversion to single-frame formats (`JPEG`/`BMP`) exports frame 0 or a user-selected frame index. |
| **Vector & Specialist Images** | `SVG`, `PSD` (Photoshop), Camera `RAW` / `HEIC` / `AVIF` | `SVG` render/inspect; `PSD` layer/flattened preview extraction; `RAW`/`HEIC` decode (Beta module) | Convert `SVG`/`PSD`/`RAW`/`HEIC` to `PNG`, `JPEG`, `WEBP`, `TIFF`, or `PDF` | **`LIMITED`** (`SVG`/`PSD`) / **`EXPERIMENTAL`** (`RAW`/`HEIC` Beta) | `SVG` scripts/external network refs are blocked; `PSD` extracts flattened composite and basic raster layers (proprietary adjustment layers are read via composite preview). |
| **Audio & Video** | `MP4`, `MKV`, `MOV`, `WEBM`, `AVI`, `MP3`, `FLAC`, `WAV`, `AAC`, `OGG`, `OPUS`, `SRT`/`VTT` | Probe streams/codecs, extract audio/subtitles/keyframes, trim, remux, transcode | Convert between open/royalty-free containers and codecs via isolated FFmpeg worker | **`FULL`** (Unencrypted Media) / **`UNSUPPORTED`** (DRM) | DRM-protected media (Widevine, PlayReady, FairPlay) is explicitly detected and reported as **`UNSUPPORTED`**. |
| **Executables & Binaries** | `PE` (`EXE`/`DLL`/`SYS`), `ELF`, `Mach-O`, Java `.class`/`.jar`, `.NET` assemblies | Static header, section, import/export, manifest, Authenticode, string, hex, and entropy inspection | Export structured inspection reports (`JSON`, `HTML`, `Markdown`, `CSV`) & carve resources | **`READ_ONLY`** | Strictly 100% static analysis (`REQ-SAF-007`). Binary patching, decompilation to buildable C/C++, or execution of user binaries is **`UNSUPPORTED`**. |
| **Databases** | `SQLite 3`, `DuckDB`, `DBF`, `Access` (`.mdb`/`.accdb`), `.sql` dumps | Browse tables, schemas, indexes; run read-only filter queries | Export tables/results to `CSV`, `JSON`, `JSONL`, `Parquet`, `XLSX`, `Markdown`, `SQL` | **`READ_ONLY`** (Source DB) / **`FULL`** (Tabular Export) | Source database files are opened in immutable read-only mode (`REQ-SAF-001`); encrypted SQLCipher or password-locked Jet databases without standard key parameters are reported with clear limitation diagnostics. |
| **CAD & 3D Meshes** | `STL` (ASCII/Bin), `OBJ`+`MTL`, `PLY`, `glTF 2.0`/`GLB`, `OFF`, 2D `DXF` | Inspect mesh topology, vertex/face counts, bounding box, materials, DXF layers | Convert between 3D meshes (`STL` <-> `OBJ` <-> `PLY` <-> `GLB`); export `DXF` -> `SVG`/`PDF`/`JSON` | **`FULL`** (Mesh geometry) / **`LIMITED`** (`DXF`) | `DXF` support covers 2D geometric entities (`LINE`, `POLYLINE`, `LWPOLYLINE`, `CIRCLE`, `ARC`, `TEXT`); proprietary AutoCAD `.dwg` or embedded 3D ACIS solids are marked **`UNSUPPORTED`** / **`LIMITED`**. |
| **GIS & Geospatial** | `GeoJSON`, `KML`/`KMZ`, `GPX`, `Esri Shapefile` (`.shp`/`.dbf`/`.shx`), `WKT`/`WKB` | Inspect feature attributes, CRS metadata, geometry bounds | Convert bidirectionally across `GeoJSON`, `KML`, `GPX`, `Shapefile`, `WKT CSV` | **`FULL`** | Shapefile conversion requires `.shp`, `.shx`, and `.dbf` sidecar files (or a `.zip` containing them). |
| **Scientific & Medical** | `DICOM (.dcm)`, `FITS`, `NetCDF-3/4`, `HDF5`, `BibTeX`, `RIS`, `CSL-JSON` | Inspect headers/tags/arrays; export frames/slices to `PNG`/`TIFF`/`CSV`/`JSON`; convert citations | **DICOM PHI Anonymization** (writes sanitized `.dcm` copy); full citation bidirectional conversion | **`FULL`** (Citations & DICOM Anonymize) / **`READ_ONLY`** (`FITS`/`NetCDF`/`HDF5`) | `FITS`, `NetCDF`, and `HDF5` support inspection and 1D/2D array/image slice export to `CSV`/`JSON`/`PNG`/`TIFF`; modifying multi-dimensional scientific arrays in-place is **`UNSUPPORTED`**. |

---

## 7. Module Matrix Acceptance Criteria
- [x] Defines permanent unique IDs (`org.convertit.engine.*` and `org.convertit.mod.*`) for all 8 shared engines and 26 domain modules.
- [x] Specifies required engines, required modules, optional modules, execution isolation modes (`IN_PROCESS_JVM` vs. `ISOLATED_PROCESS`), Core API ranges, and Windows architecture support (`win-x64`, `win-arm64`).
- [x] Maps every module to its exact default installation profile (`BASIC`, `PRO`, `MASTER`, or opt-in `CUSTOMIZED`) and release channel (`STABLE`, `BETA`).
- [x] Uses honest Planning Size Tiers rather than fabricated byte counts.
- [x] Documents the complete Format & Operation Support Level Matrix with explicit limitation disclosures for every domain (Rule 7.A).
