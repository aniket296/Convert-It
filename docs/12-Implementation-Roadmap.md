# Document 12: Implementation Roadmap
**Project:** Convert It — Offline-First Windows Document Toolkit & Universal File Extractor  
**Document Version:** 1.0.0  
**Date:** 2026-11-28  
**Status:** Authoritative Engineering Execution Plan  
**Related Documents:** [`00-Requirements-Traceability-Matrix.md`](00-Requirements-Traceability-Matrix.md), [`03-Complete-System-Architecture.md`](03-Complete-System-Architecture.md), [`06-Module-Dependency-and-Compatibility-Matrix.md`](06-Module-Dependency-and-Compatibility-Matrix.md), [`10-Testing-QA-and-Release-Strategy.md`](10-Testing-QA-and-Release-Strategy.md), [`11-Antigravity-Agent-Instructions.md`](11-Antigravity-Agent-Instructions.md)

---

## 1. Purpose, Scope, and Execution Governance

### 1.1 Purpose & Scope
This document defines the 10-Phase incremental engineering roadmap for building, testing, hardening, and releasing **Convert It** once the User approves transitioning from Architecture Planning into Implementation. It follows the exact priority sequence mandated in Section 6.12 of the Master Prompt:
1. **Phase Impl-1:** Project Foundation & Build Infrastructure
2. **Phase Impl-2:** Application Shell & 8-Stage JavaFX UI Pipeline
3. **Phase Impl-3:** Core Services & Safety/Privacy Substrate
4. **Phase Impl-4:** Module Infrastructure, Dual-Mode Sandbox & SDK Harness
5. **Phase Impl-5:** Native Installer, 4-Profile Engine & In-App Module Manager
6. **Phase Impl-6:** Practical MVP Modules (`BASIC` Profile Toolkit)
7. **Phase Impl-7:** Expanded Productivity Modules (`PRO` Profile Toolkit)
8. **Phase Impl-8:** Advanced Developer & Database Modules (`MASTER` Part 1)
9. **Phase Impl-9:** Specialist CAD, GIS, 3D, Scientific & Recovery Modules (`MASTER` Part 2)
10. **Phase Impl-10:** Security Hardening, Full VM Matrix QA & Release Sign-Off

### 1.2 Phased Gate Rule
Every Implementation Phase (`Impl-1` through `Impl-10`) is divided into deterministic Sub-Phases. The Primary Implementation Agent (`AGT-PRIMARY`) must execute one phase at a time, run all mandatory verification gates for that phase, present the verification evidence to the User, and **wait for the User to reply `"proceed"`** before starting the next phase.

---

## 2. Master Roadmap Dependency Flow

```mermaid
flowchart TD
    P1["Phase Impl-1: Project Foundation & Gradle/Java 21/SDK API Skeleton"]
    P2["Phase Impl-2: JavaFX 21 Application Shell & 8-Stage UI Pipeline"]
    P3["Phase Impl-3: Core Orchestration Services, VFS, Staging & Zero-History Vault"]
    P4["Phase Impl-4: Module Loader, Win32 Job Object Worker IPC, Ed25519 Verifier & SDK Test Harness"]
    P5["Phase Impl-5: 4-Profile Installer Bootstrapper, DAG Resolver, In-App Module Manager & Explorer Hooks"]
    P6["Phase Impl-6: Practical MVP Modules (BASIC Profile: PDF Core, Word, Sheet, Archive, Tabular, Hash)"]
    P7["Phase Impl-7: Expanded Productivity Modules (PRO Profile: PDF Sec, Media, Image, OCR, Diff, Vault, Workflows)"]
    P8["Phase Impl-8: Advanced Developer & Database Modules (MASTER Part 1: Binary/PE/ELF, Dev Utils, SQLite/DuckDB/Access)"]
    P9["Phase Impl-9: Specialist Modules (MASTER Part 2: CAD/3D, GIS, DICOM/FITS/NetCDF/BibTeX, Carver/Recovery)"]
    P10["Phase Impl-10: Security Hardening, Fuzzing, 50GB Stress Suite, Clean VM Matrix & Release v1.0.0"]

    P1 --> P2
    P1 --> P3
    P2 --> P4
    P3 --> P4
    P4 --> P5
    P4 --> P6
    P5 --> P7
    P6 --> P7
    P7 --> P8
    P7 --> P9
    P8 --> P10
    P9 --> P10
```

---

## 3. Detailed Phase & Sub-Phase Specifications

### Phase Impl-1: Project Foundation & Core SDK Contracts
- **Lead Agents:** `AGT-PRIMARY`, `AGT-ARCH`, `AGT-SECURITY`, `AGT-TESTING`
- **Prerequisites:** User sign-off on Phase 1–6 Architecture Documentation and Unresolved Technical Proposals (`UDP-001` – `UDP-006`).
- **Sub-Phases & Deliverables:**
  - **Impl-1.1 (Multi-Project Gradle & VS Code Setup):** Initialize `settings.gradle.kts`, `build.gradle.kts`, version catalog `gradle/libs.versions.toml` (Java 21 LTS, JavaFX 21+, JUnit 5, AssertJ, jqwik), and `.vscode/` launch/settings configs (`REQ-FND-002`, `REQ-FND-004`, `REQ-FND-005`).
  - **Impl-1.2 (Automated Governance Plugins):** Configure Gradle Apache-2.0 dependency license scanner (`REQ-FND-009`) and the Forbidden API bytecode enforcement task (`Doc 10 Section 4.1`).
  - **Impl-1.3 (Core SDK API Compilation):** Implement `sdk/convertit-sdk-api` containing 100% of the Java 21 interfaces, records, and enums defined in `Document 4` (`ConvertItModuleProvider`, `FormatDescriptor`, `SupportLevel`, `OptionDescriptor<T>`, `OperationHandler`, `InputSource`, `StagingOutputSink`, `TransientSecret`, `OperationResult`).
- **Risks:** Third-party transitive dependency pulling an incompatible GPL license. *Mitigation:* License check runs on every Gradle configuration resolution.
- **Measurable Completion Criteria:**
  - `./gradlew build checkLicenses verifyForbiddenApis` passes in `< 30s` with 0 warnings.
  - `convertit-sdk-api` has 100% Javadoc coverage and 100% unit test coverage on value/record invariants (`TransientSecret` zeroization test passes).

---

### Phase Impl-2: Application Shell & 8-Stage JavaFX UI Pipeline
- **Lead Agents:** `AGT-FRONTEND`, `AGT-ARCH`, `AGT-TESTING`
- **Prerequisites:** Phase `Impl-1` completed.
- **Sub-Phases & Deliverables:**
  - **Impl-2.1 (Multi-Window Shell & Theme Engine):** Build JavaFX 21+ main stage, tear-off multi-window workspace manager, Dark/Light/High-Contrast themes, font scaling (`100%`–`200%`), and 1-click skippable onboarding (`REQ-GUI-006`, `REQ-GUI-007`).
  - **Impl-2.2 (Searchable Operation Catalogue):** Build category/subcategory sidebar, `< 50 ms` keyword/extension filter bar, support-level badges (`FULL`, `LIMITED`, `READ_ONLY`, etc.), and module installation status badges (`REQ-GUI-002`).
  - **Impl-2.3 (8-Stage Workflow UI & Declarative Option Renderer):** Build the uniform 8-stage pipeline view (`Select Operation -> Select Files/Folders -> Configure Essential/Advanced Options -> Pre-Flight Validate -> Process Progress/Pause/Cancel -> Read-Only Preview -> Save Output with Collision Dialog`) driven dynamically by `OptionDescriptor<T>` (`REQ-GUI-001`, `REQ-GUI-003`, `REQ-GUI-004`, `REQ-GUI-005`).
  - **Impl-2.4 (Contextual Offline Help & Diagnostic Export Dialog):** Integrate offline Markdown help drawer (`REQ-GUI-008`) and user-previewable Sanitized Diagnostic Export dialog (`REQ-PRV-007`).
- **Risks:** UI thread lag when dragging 10,000+ files into the file selector. *Mitigation:* Virtualized `TableView`/`ListView` backed by background Virtual Thread directory traversal.
- **Measurable Completion Criteria:**
  - Automated TestFX suite verifies full keyboard-only traversal of all 8 stages using a mock in-memory operation provider.
  - Cold UI startup renders interactive catalogue in $\le 1.8\text{ s}$; zero `javafx.print` references exist (`REQ-GUI-010`).

---

### Phase Impl-3: Core Services & Safety/Privacy Substrate
- **Lead Agents:** `AGT-BACKEND`, `AGT-SECURITY`, `AGT-TESTING`
- **Prerequisites:** Phase `Impl-1` completed.
- **Sub-Phases & Deliverables:**
  - **Impl-3.1 (Storage & Zero-History Configuration Service):** Implement `storage-locations.json`, `settings.json`, `module-settings\`, atomic directory relocation (`REQ-OPS-002`), and schema backup/migration (`Doc 7`).
  - **Impl-3.2 (Safe File Access, Staging & Scratch Service):** Implement `SafeFileAccessService` (strict `READ`-only input channels, `CREATE_NEW` collision-safe output commits), `StagingAndScratchService` (NTFS current-user-only DACL, crash-recovery orphan sweep, deterministic job/session wipe, `REQ-SAF-001` – `REQ-SAF-005`).
  - **Impl-3.3 (Guardrails, Format Detector & Credential Vault):** Implement magic-byte `FormatDetectionService`, `StagingOutputSink` Zip-Slip and decompression bomb ratio/size guardrails (`REQ-SAF-006`), and `TransientCredentialService` (`REQ-SAF-010`).
  - **Impl-3.4 (Job Orchestrator & Adaptive Resource Governor):** Implement virtual-thread / bounded-pool `JobOrchestratorService` supporting pause/resume checkpoints, $\le 500\text{ ms}$ cancellation, and `AdaptiveResourceGovernor` (64 MB hybrid memory-to-disk streaming threshold, `REQ-OPS-001`).
- **Risks:** Windows file-locking preventing immediate deletion of memory-mapped scratch files. *Mitigation:* Use `SeekableByteChannel` (`Files.newByteChannel`) instead of unclosed `MappedByteBuffer` views, or invoke explicit `Arena.ofConfined().close()` via Java 21 FFM API.
- **Measurable Completion Criteria:**
  - 100% of hostile path-traversal and decompression-bomb unit fixtures are blocked by `StagingOutputSink`.
  - Canary Privacy Forensics test confirms zero trace of processed filenames or `TransientSecret` passwords on disk or in memory after job completion/cancellation.

---

### Phase Impl-4: Module Infrastructure, Dual-Mode Sandbox & SDK Test Harness
- **Lead Agents:** `AGT-BACKEND`, `AGT-SECURITY`, `AGT-TESTING`, `AGT-INSTALLER`
- **Prerequisites:** Phases `Impl-2` and `Impl-3` completed.
- **Sub-Phases & Deliverables:**
  - **Impl-4.1 (`.citmod` Packaging Plugin & Ed25519 Verifier):** Build Gradle plugin `org.convertit.sdk.module-packaging`, `ManifestValidator`, and `PackageVerifier` (Ed25519 signature verification, SHA-256 entry checks, key rotation & `revocation-list.json` enforcement, `REQ-MOD-001`, `REQ-MOD-002`).
  - **Impl-4.2 (In-Process JPMS `ModuleLayer` Loader):** Implement lazy discovery, manifest indexing, shared engine deduplicated layer graph, and lifecycle management (`DISCOVERED -> VERIFIED -> INSTALLED_INACTIVE -> ACTIVE -> DRAINING`) for `IN_PROCESS_JVM` modules (`REQ-MOD-003`).
  - **Impl-4.3 (Isolated OS Worker Process & Win32 Job Object Sandbox):** Implement Java 21 FFM bindings to `kernel32.dll` (`CreateJobObjectW`, memory caps, `JOB_OBJECT_LIMIT_KILL_ON_JOB_CLOSE`, UI limits) and the `CIT1` length-prefixed binary IPC protocol over Windows `AF_UNIX` domain sockets (`REQ-MOD-004`, `REQ-PRV-010`).
  - **Impl-4.4 (`ModuleContractTestHarness`):** Implement the 7-point automated JUnit 5 contract test suite in `sdk/convertit-module-sdk-test` (`REQ-MOD-005`).
- **Risks:** Orphaned native child processes if the JVM crashes violently (`SIGKILL` / power loss). *Mitigation:* Verified by `JOB_OBJECT_LIMIT_KILL_ON_JOB_CLOSE` kernel guarantee.
- **Measurable Completion Criteria:**
  - Tampering with 1 byte of a test `.citmod` archive causes immediate deterministic rejection (`ERR_SIGNATURE_INVALID`).
  - Forcibly crashing or OOM-ing an `ISOLATED_PROCESS` worker returns a structured `WORKER_PROCESS_FAULT` to the UI in `< 1.5s`, and killing `ConvertIt.exe` leaves `0` child processes in Windows Task Manager within `< 1s`.

---

### Phase Impl-5: Native Installer, 4-Profile Engine & In-App Module Manager
- **Lead Agents:** `AGT-INSTALLER`, `AGT-FRONTEND`, `AGT-SECURITY`, `AGT-TESTING`
- **Prerequisites:** Phase `Impl-4` completed.
- **Sub-Phases & Deliverables:**
  - **Impl-5.1 (Shared Dependency DAG Resolver & Transaction Engine):** Implement `ModuleDependencyResolver` (transitive closure, shared engine deduplication, conflict detection, reverse-dependency removal blocks) and the crash-recoverable journaled atomic installer engine (`REQ-INS-003`, `REQ-INS-006`).
  - **Impl-5.2 (In-App Module Manager UI & Profile Switcher):** Connect the JavaFX Module Manager view to the Transaction Engine, implementing `installOrigin` preservation (`PROFILE_AUTOMATIC`, `USER_MANUAL`, `DEPENDENCY_AUTOMATIC`), per-volume disk-space gate, Verified Package Cache reuse, and granular Core/Module update approval (`REQ-INS-004`, `REQ-INS-005`, `REQ-OPS-003`).
  - **Impl-5.3 (`jlink` / `jpackage` Runtime & 4-Profile Native Bootstrapper):** Build `ConvertItSetup.exe` presenting the **Basic**, **Pro**, **Master**, and **Customized** profiles (`REQ-INS-001`, `REQ-INS-002`, `REQ-FND-006`).
  - **Impl-5.4 (Windows Explorer Shell Integration & Clean Uninstaller):** Implement single-instance `AF_UNIX` CLI argument handoff, Explorer Context Menu (`Process with Convert It...`), `Send To`, `Open With`, `.citflow`/`.citmod` file associations (`REQ-GUI-009`), and default settings-preserving Uninstaller.
- **Risks:** Standard user unable to install modules when Core is installed system-wide in `C:\Program Files`. *Mitigation:* Overlay user-installed modules in `%LOCALAPPDATA%\ConvertIt\modules\` (`Doc 9 Section 4`).
- **Measurable Completion Criteria:**
  - Clean VM tests pass for all 4 profiles (`Basic`, `Pro`, `Master`, `Customized`), mid-upgrade kill rollback test, profile downgrade manual-module preservation test, and Explorer right-click handoff test.

---

### Phase Impl-6: Practical MVP Modules (`BASIC` Installation Profile)
- **Lead Agents:** `AGT-BACKEND`, `AGT-TESTING`, `AGT-SECURITY`, `AGT-DOCS`
- **Prerequisites:** Phases `Impl-4` and `Impl-5` completed.
- **Sub-Phases & Deliverables:**
  - **Impl-6.1 (Basic Shared Engines):** Package and verify `org.convertit.engine.pdf`, `org.convertit.engine.office`, `org.convertit.engine.crypto`, and `org.convertit.engine.archive.native`.
  - **Impl-6.2 (`mod-pdf-core`):** PDF Merge, Split, Extract Pages, Delete/Reorder/Rotate, Compress, Watermark, Page Numbers, Images-to-PDF, and PDF-to-Images/Text/Markdown/HTML (`REQ-DOM-001`).
  - **Impl-6.3 (`mod-office-word` & `mod-office-sheet`):** `DOCX`/`ODT`/`RTF`/`TXT`/`MD` conversion & metadata stripping; streaming `XLSX`/`ODS`/`CSV`/`TSV` multi-sheet converter (`REQ-DOM-002`).
  - **Impl-6.4 (`mod-archive-extractor`):** Universal archive inspection, integrity check, extraction (`ZIP`, `7Z`, `TAR`, `GZ`, `BZ2`, `XZ`, `ZSTD`, `RAR` v4/v5) and archive creation (`ZIP`, `7Z`, `TAR.*`) in isolated worker (`REQ-DOM-003`).
  - **Impl-6.5 (`mod-data-tabular` & `mod-crypto-hash`):** Streaming `CSV`/`TSV`/`JSON`/`JSONL` converter, filter, encoding normalizer (`REQ-DOM-004`, `REQ-PRV-006`), and batch `SHA-256`/`SHA-512`/`SHA-3`/`BLAKE3`/`CRC32` checksum calculator & manifest verifier (`REQ-DOM-009`).
- **Risks:** Heap spike on 1,000,000-row `.xlsx` files. *Mitigation:* Enforce Apache POI SAX `XSSFReader` streaming event parser rather than full DOM `XSSFWorkbook` for large sheets.
- **Measurable Completion Criteria:**
  - All 6 `BASIC` modules and 4 shared engines pass 100% of `ModuleContractTestHarness` and all valid, edge-case, corrupted, and hostile format fixtures.

---

### Phase Impl-7: Expanded Productivity Modules (`PRO` Installation Profile)
- **Lead Agents:** `AGT-BACKEND`, `AGT-FRONTEND`, `AGT-TESTING`, `AGT-SECURITY`, `AGT-DOCS`
- **Prerequisites:** Phase `Impl-6` completed.
- **Sub-Phases & Deliverables:**
  - **Impl-7.1 (Pro Shared Engines):** Package `org.convertit.engine.image`, `org.convertit.engine.media.native` (isolated FFmpeg), and `org.convertit.engine.ocr.native` (isolated Tesseract).
  - **Impl-7.2 (`mod-pdf-security` & `mod-ocr-tesseract`):** PDF AES-256 Encrypt/Unlock (via `TransientSecret`), True Content Stream Redaction, XMP/JS Stripper, PDF/A Validator, and offline Classical OCR to Searchable PDF/Markdown (`REQ-DOM-001`, `REQ-DOM-005`).
  - **Impl-7.3 (`mod-office-present-ebook` & `mod-data-structured`):** `PPTX`/`ODP`/`EPUB` extraction and conversion; `XML`/`YAML`/`TOML` transformation, JSON Schema/XSD validation, and AI-ready deterministic Markdown/JSONL corpus exporter (`REQ-DOM-002`, `REQ-DOM-004`, `REQ-PRV-006`).
  - **Impl-7.4 (`mod-image-core` & `mod-media-converter`):** Batch image converter/resizer/EXIF sanitizer (`PNG`, `JPEG`, `WEBP`, `TIFF`, `BMP`, `GIF`, `ICO`, `SVG`) and isolated audio/video remuxer, trimmer, and transcoder (`MP4`, `MKV`, `MP3`, `FLAC`, `WAV`, `OGG`, `SRT`/`VTT`) (`REQ-DOM-005`).
  - **Impl-7.5 (`mod-diff-duplicate`, `mod-crypto-vault`, `mod-search-metadata` & `mod-workflow-engine`):** File/table/PDF diff & BLAKE3 duplicate scanner; `AES-256-GCM` / `ChaCha20-Poly1305` (Argon2id) file encryption; ephemeral session-only folder/archive search & metadata analyzer; and the Visual DAG Workflow Designer saving history-free `.citflow` templates (`REQ-DOM-009`, `REQ-DOM-010`).
- **Risks:** Fake PDF redaction leaving underlying selectable text in the PDF COS stream. *Mitigation:* Dedicated unit test extracts all text primitives from the redacted PDF via PDFBox `PDFTextStripper` and raw byte grep to prove the redacted string is 100% absent from the output file bytes.
- **Measurable Completion Criteria:**
  - All 10 `PRO` modules pass `ModuleContractTestHarness`, true-redaction byte verification, `.citflow` zero-history schema validation, and ephemeral search index wipe verification.

---

### Phase Impl-8: Advanced Developer & Database Modules (`MASTER` Profile Part 1)
- **Lead Agents:** `AGT-BACKEND`, `AGT-TESTING`, `AGT-SECURITY`, `AGT-DOCS`
- **Prerequisites:** Phase `Impl-7` completed.
- **Sub-Phases & Deliverables:**
  - **Impl-8.1 (`engine-sqlite` & `mod-db-inspect`):** Immutable read-only database inspector, schema/ER extractor, and streaming table exporter (`CSV`, `JSON`, `JSONL`, `Parquet`, `XLSX`, `Markdown`, `SQL`) for `SQLite 3`, `DuckDB`, `Parquet`, `Avro`, `DBF`, and `Access` (`.mdb`/`.accdb`) (`REQ-DOM-007`).
  - **Impl-8.2 (`mod-binary-inspect` & `mod-dev-utilities`):** Isolated static binary inspector for `PE` (`EXE`/`DLL`/`SYS`), `ELF`, `Mach-O`, Java `.class`/`.jar`, and `.NET` assemblies; 50 GB+ streaming Hex Viewer, Strings & Entropy mapper; offline JWT/X.509 certificate inspector, code formatter, and embedded sub-file signature carver (`REQ-DOM-006`).
  - **Impl-8.3 (`mod-archive-diskimage`):** Isolated read-only payload extractor for `ISO`, `UDF`, `WIM`, `CAB`, `MSI`, `VHD`/`VHDX`, `DEB`, and `RPM` containers (`REQ-DOM-003`).
- **Risks:** Malicious PE/ELF/SQLite file exploiting parser arithmetic overflow. *Mitigation:* `mod-binary-inspect`, `mod-db-inspect`, and `mod-archive-diskimage` all run in `ISOLATED_PROCESS` mode under Win32 Job Objects with Jazzer fuzzing gates.
- **Measurable Completion Criteria:**
  - 100% static read-only analysis verified (`0` process executions of inspected binaries); 50 GB synthetic file opens in Hex Viewer in `< 200 ms` using `< 50 MB` heap.

---

### Phase Impl-9: Specialist CAD, GIS, 3D, Scientific & Recovery Modules (`MASTER` Profile Part 2 & Beta Opt-Ins)
- **Lead Agents:** `AGT-BACKEND`, `AGT-TESTING`, `AGT-SECURITY`, `AGT-DOCS`
- **Prerequisites:** Phase `Impl-8` completed.
- **Sub-Phases & Deliverables:**
  - **Impl-9.1 (`mod-cad-3d` & `mod-gis-geospatial`):** 3D mesh inspector and bidirectional converter (`STL`, `OBJ`+`MTL`, `PLY`, `glTF 2.0`/`GLB`, `OFF`), 2D `DXF` -> `SVG`/`PDF`/`JSON` entity exporter; GIS converter (`GeoJSON`, `KML`/`KMZ`, `GPX`, `Esri Shapefile`, `WKT`/`WKB`, `CSV`) (`REQ-DOM-008`).
  - **Impl-9.2 (`mod-sci-specialist`):** `DICOM` tag/frame inspector and deterministic batch **DICOM PHI Anonymizer**; `FITS`, `NetCDF`, and `HDF5` header/array slice exporter (`CSV`/`JSON`/`PNG`/`TIFF`); academic bibliography converter (`BibTeX`, `RIS`, `EndNote XML`, `CSL-JSON`, `Markdown`) (`REQ-DOM-008`).
  - **Impl-9.3 (`mod-recovery-carver` & Opt-In `BETA` Modules):** Best-effort damaged `ZIP` central directory rebuilder, damaged `PDF` XRef recovery, raw stream carver (`REQ-DOM-009`), plus opt-in Beta modules `mod-image-raw-heic` and `mod-office-legacy-ole` (`Doc 6 Section 3`).
- **Risks:** Users expecting 3D proprietary AutoCAD `.dwg` solids to convert to editable CAD. *Mitigation:* Explicit `SupportLevel.LIMITED` / `UNSUPPORTED` disclosures enforced in catalogue and pre-flight validation.
- **Measurable Completion Criteria:**
  - All `MASTER` and `BETA` modules pass `ModuleContractTestHarness`, DICOM PHI tag removal verification, and explicit `SupportLevel` badge verification.

---

### Phase Impl-10: Security Hardening, Full VM Matrix QA & Release v1.0.0 Sign-Off
- **Lead Agents:** `AGT-SECURITY`, `AGT-TESTING`, `AGT-INSTALLER`, `AGT-DOCS`, `AGT-PRIMARY`
- **Prerequisites:** Phases `Impl-1` through `Impl-9` completed.
- **Sub-Phases & Deliverables:**
  - **Impl-10.1 (24-Hour Fuzzing & Large-File Endurance Run):** Execute Jazzer fuzzers across all parser entry points and run the 25–50 GB Large-File Stress Suite under a 1 GB JVM heap ceiling (`Doc 10 Section 3.7 & 3.8`).
  - **Impl-10.2 (Canary Privacy Forensics & Air-Gapped Audit):** Execute the full pre/post-execution filesystem, registry, memory dump, and zero-socket air-gapped verification across all 26 modules (`Doc 8 Section 6.3`).
  - **Impl-10.3 (Clean Windows 10/11 x64 & ARM64 VM Matrix):** Execute `WIN-ENV-01` through `WIN-ENV-04` (`Doc 9 Section 7`) testing all 4 installation profiles, offline bundle installation, profile switching, rollback recovery, Explorer hooks, and clean uninstallation.
  - **Impl-10.4 (Release Signing & Final Audit Package):** Sign all `.citmod` packages, `catalogue-index.json`, and `ConvertItSetup.exe`, and generate the Release v1.0.0 Bill of Materials (SBOM) and Apache-2.0 `NOTICE` file.
- **Measurable Completion Criteria:**
  - 100% pass rate across all 6 CI/CD Release Gates (`Doc 10 Section 4`) with 0 open P0/P1 defects and 0 privacy/security violations.

---

## 4. Implementation Roadmap Acceptance Criteria
- [x] Prioritizes all 10 engineering stages in the exact logical sequence mandated by Prompt Section 6.12.
- [x] Defines concrete sub-phases, lead agents, prerequisites, dependencies, risks/mitigations, and measurable completion criteria for every phase.
- [x] Preserves the user-controlled phase-by-phase execution gate (`"proceed"` required before advancing to each subsequent phase).
