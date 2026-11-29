# Document 10: Testing, QA and Release Strategy
**Project:** Convert It — Offline-First Windows Document Toolkit & Universal File Extractor  
**Document Version:** 1.0.0  
**Date:** 2026-11-28  
**Status:** Authoritative QA, Verification & Release Engineering Specification  
**Related Documents:** [`00-Requirements-Traceability-Matrix.md`](00-Requirements-Traceability-Matrix.md), [`02-Master-Software-Requirements-Specification.md`](02-Master-Software-Requirements-Specification.md), [`04-Core-API-and-Module-SDK-Specification.md`](04-Core-API-and-Module-SDK-Specification.md), [`08-Security-and-Privacy-Architecture.md`](08-Security-and-Privacy-Architecture.md)

---

## 1. Purpose, Scope, and Verification Philosophy

### 1.1 Purpose & Scope
This document establishes the comprehensive quality assurance, automated testing, security fuzzing, large-file stress testing, installer rollback verification, CI/CD gating, and release validation strategy for **Convert It**. Every test tier is mapped directly to measurable quantitative pass/fail gates so future implementation and testing agents cannot declare a feature "done" without deterministic proof.

### 1.2 Core Verification Principles
1. **Zero Untested Format Claims (Rule 7.A):** Every `(Operation, InputFormat, OutputFormat, SupportLevel)` entry registered in a module's `OperationDescriptor` must have at least three automated test fixtures: a standard valid fixture, an edge-case/limitation fixture, and a malformed/corrupted negative fixture.
2. **Mandatory Contract Harness (`REQ-MOD-005`):** No module can compile or package into a `.citmod` artifact unless it passes all 7 invariant checks of `ModuleContractTestHarness` (`Doc 4 Section 10.2`).
3. **Air-Gapped & Zero-History Proof (`REQ-PRV-001`, `REQ-PRV-008`):** Integration and E2E test suites execute with network access disabled at the OS/container level and run post-execution disk/registry canary scans to verify zero residual operation history.

---

## 2. Multi-Tier Testing Pyramid & Quantitative Thresholds

```mermaid
flowchart TB
    T1["Tier 1: Fast Unit & Contract Tests (JUnit 5 + AssertJ + jqwik Property Tests)<br/>Runs on every compile (< 60s) | Gate: >= 85% Core Line Coverage, 100% Contract Pass"]
    T2["Tier 2: Module & Engine Integration Tests (In-Process JPMS + Isolated Job Object Workers)<br/>Runs on every PR | Gate: 100% Format Fixture Matrix + Worker Crash Recovery"]
    T3["Tier 3: Headless & Visual JavaFX GUI Tests (TestFX + Monocle Headless / D3D)<br/>Runs on every PR | Gate: 8-Stage Pipeline, Keyboard Navigation, Zero UI Thread Blocking"]
    T4["Tier 4: Security, Fuzzing & Privacy Forensics Suite (Jazzer + Bomb Fixtures + Canary Scan)<br/>Runs on PR & Nightly | Gate: 0 Zip-Slip/XXE/OOM Escapes, 0 Canary History Leaks"]
    T5["Tier 5: Large-File, Memory Ceiling & Installer VM Matrix (Win 10/11 x64 & ARM64)<br/>Runs Pre-Release | Gate: 50GB Stream under 1.5GB Heap, 4-Profile Install/Rollback/Uninstall"]

    T1 --> T2 --> T3 --> T4 --> T5
```

---

## 3. Detailed Specification of the 14 Testing Disciplines

### 3.1 Unit Testing (`V-UNIT`)
- **Framework:** JUnit 5 (Jupiter), AssertJ, Mockito (strictly limited to external OS failure injection; real core services used wherever possible), and `jqwik` for property-based testing.
- **Scope & Coverage Targets:**
  - `convertit-core` & `convertit-sdk`: $\ge 85\%$ line coverage, $\ge 80\%$ branch coverage, $100\%$ coverage on `ModuleDependencyResolver`, `ManifestValidator`, `PackageVerifier` (Ed25519/SHA-256), `StagingOutputSink` path canonicalizer, and `TransientSecret` zeroization.
  - Property-based tests (`jqwik`) generate 10,000+ randomized relative/malicious file paths, SemVer range combinations, and dependency DAGs per run.

### 3.2 Module & Shared Engine Integration Testing (`V-INTEG`)
- Verifies real end-to-end interaction between Domain Modules (`org.convertit.mod.*`), Shared Processing Engines (`org.convertit.engine.*`), `JobOrchestratorService`, and `StagingAndScratchService`.
- Tests both `IN_PROCESS_JVM` (`ModuleLayer` isolation) and `ISOLATED_PROCESS` (spawning the real Windows Job Object worker over `AF_UNIX` domain sockets).
- Verifies **Worker Fault Injection**: Deliberately kills a worker process (`ProcessHandle.destroyForcibly()`) and injects a simulated `OutOfMemoryError` / hang mid-job to assert that `IsolatedWorkerSupervisor` reaps the Windows Job Object within $\le 1,500\text{ ms}$, cleans up staging, and returns `ErrorCategory.WORKER_PROCESS_FAULT` without affecting concurrent jobs.

### 3.3 End-to-End (E2E) Workflow & Pipeline Testing
- Exercises complete user workflows across single operations, 1,000-file batch jobs, and multi-node Visual Workflows (`.citflow` DAGs chaining `Archive Extract -> Word to PDF -> PDF Watermark -> AES-256-GCM Encrypt`).
- Verifies that cancelling a multi-step DAG at Step 3 immediately halts workers, deletes intermediate staging artifacts from Steps 1–3, and leaves the user's source folder and target destination folder untouched.

### 3.4 GUI & Accessibility Testing (`V-GUI`)
- **Framework:** **TestFX** (JUnit 5 integration) running in both Monocle headless mode (for fast CI) and real Windows Desktop Direct3D mode (on Windows runner VMs).
- **Mandatory GUI Test Scenarios:**
  1. **8-Stage Workflow Traversal:** Automates `Select Operation -> Drag/Select Files -> Configure Essential & Advanced Options -> Validate -> Run -> Inspect Preview -> Save Output (including Collision Rename Prompt)`.
  2. **UI Thread Freeze Detector:** Runs a background watchdog monitor during GUI tests that fails the test if the JavaFX Application Thread is blocked for $> 50\text{ ms}$ during a 10,000-file selection or active conversion job (`NFR-PERF-01`).
  3. **Keyboard-Only & High-Contrast Navigation:** Completes an entire operation using only `Tab`, `Shift+Tab`, `Arrow Keys`, `Enter`, `Space`, and `Ctrl+*` shortcuts (`NFR-USA-01`).
  4. **Multi-Window Isolation:** Opens two independent Convert It workspace windows simultaneously, runs a job in Window A and cancels a job in Window B, asserting zero cross-window state corruption (`REQ-GUI-007`).

### 3.5 Module Compatibility & API Versioning Testing
- Verifies binary and behavioral compatibility across module lifecycle transitions:
  - Loading a module compiled against Core SDK `1.0.0` on Core Host `1.2.0`.
  - Rejecting a module requiring Core SDK `[2.0.0, 3.0.0)` on Core Host `1.x` with `ERR_CORE_API_INCOMPATIBLE`.
  - Hot-enabling, disabling, and draining an active module while jobs are queued.

### 3.6 Authoritative File-Format Fixture Corpus
The repository maintains a versioned, license-clean, deterministic test fixture corpus under `test-fixtures/` (generated programmatically at build/test setup where possible to keep Git lean):

| Fixture Suite | Required Test Corpus Contents |
| :--- | :--- |
| **`fixtures-valid/`** | Standard-compliant samples for every supported format: multi-page PDF 1.4/1.7/2.0, PDF/A-2b, encrypted AES-256 PDF, AcroForm PDF, `DOCX`, `XLSX` (multi-sheet + formulas), `PPTX`, `ODT`/`ODS`/`ODP`, `RTF`, `EPUB`, `ZIP`, `7Z`, `TAR.GZ`/`XZ`/`ZSTD`, `RAR` v4/v5, `ISO`, `CSV`/`TSV`/`JSON`/`JSONL`/`XML`/`YAML`/`TOML`/`Parquet`/`Avro`, `PNG`/`JPEG`/`WEBP`/`TIFF`/`SVG`, `MP4`/`MP3`/`FLAC`/`WAV`/`SRT`, `PE` (harmless synthetic dummy `.exe`/`.dll` header binary), `ELF`, `SQLite`, `STL`/`OBJ`/`GLB`/`DXF`, `GeoJSON`/`KML`/`GPX`/`Shapefile`, synthetic PHI-free `DICOM`, `FITS`, `BibTeX`/`RIS`. |
| **`fixtures-edge-cases/`** | Unicode filenames (`日本語_🚀_ملف.pdf`), Windows long paths (`320` characters), zero-byte files, single-pixel images, password-protected archives with Unicode passwords, PDFs with missing fonts or XFA forms (to test `LIMITED` disclosure). |
| **`fixtures-corrupted/`** | Truncated `.zip` (missing central directory), PDF with corrupted XRef offset table, CSV with unclosed quotes and mixed `UTF-8`/`Windows-1252` byte sequences, damaged `.7z` payload block (verifies `PARTIAL_RECOVERY` item-level diagnostics). |
| **`fixtures-hostile/`** | Zip-Slip traversal archive (`../../evil.txt`), symlink escape archive, 1000:1 compression ratio bomb, deep 15-level nested archive, XML Billion Laughs entity expansion, SVG with external `<image xlink:href="http://127.0.0.1:9999/ssrf">` and `<script>`, PDF with `/Launch` and `/JavaScript` actions, SQLite file with malicious trigger. |

### 3.7 Security, Fuzzing & Privacy Forensics Testing (`V-SEC`)
1. **Coverage-Guided Fuzzing:** Uses **Jazzer** (libFuzzer for JVM) and isolated worker fuzz harnesses targeting archive header parsers, PDF stream redactors, XML/JSON/CSV streamers, PE/ELF binary header parsers, and IPC frame decoders (`CIT1`).
2. **Hostile Fixture Gate:** 100% of fixtures in `fixtures-hostile/` must be caught by `StagingOutputSink` or parser guardrails and return `ErrorCategory.SECURITY_GUARDRAIL_TRIPPED` with zero files written outside staging and zero outbound network packets.
3. **Canary Privacy Forensics Gate:** Executes the automated pre/post-execution filesystem and registry scan defined in `Doc 8 Section 6.3` (`REQ-PRV-008`), plus heap dump inspection verifying `TransientSecret` password zeroization (`REQ-SAF-010`).

### 3.8 Performance, Memory Ceiling & Large-File Stress Testing
- **Constrained Heap Execution:** Runs the Large-File Stress Suite inside a JVM started with a hard `-Xmx1024m` (1 GB heap) flag while processing:
  - A **25 GB** `.zip` / `.7z` archive containing 100,000 files.
  - A **10 GB** `.csv` / `.jsonl` dataset transformation.
  - A **5,000-page** PDF split/merge and text extraction job.
  - A **50 GB** binary file opened in the Streaming Hex & Strings Inspector.
- **Measurable Pass Criteria:**
  - Zero `OutOfMemoryError` exceptions; peak heap stays `< 800 MB`.
  - Cold startup time to interactive catalogue $\le 1,800\text{ ms}$ (`NFR-PERF-03`).
  - Cooperative job cancellation halts workers and begins staging cleanup within $\le 500\text{ ms}$ (`NFR-PERF-04`).
  - Zero lingering helper processes $> 3,000\text{ ms}$ after main window closes (`NFR-PRV-03`).

### 3.9 Installation, Profile Switching, Upgrade & Rollback Testing (`V-INST`)
Executed on clean Windows 10/11 VMs snapshots:
1. **Four-Profile Matrix:** Installs `Basic`, `Pro`, `Master`, and a `Customized` selection; asserts `installed-modules.json` matches exact expected DAG closure and `Master` includes zero `BETA` or `DEV_PREVIEW` modules (`REQ-INS-001`, `REQ-INS-002`).
2. **Disk-Space Block Verification:** Mounts a constrained virtual disk (`VHD`) with insufficient free space and asserts the installer blocks installation with an accurate byte deficit message (`REQ-INS-004`).
3. **Cache Reuse Verification:** Runs an install with pre-populated Verified Package Cache while the VM network adapter is disconnected; asserts 100% cache reuse with zero network errors (`REQ-INS-004`).
4. **Profile Downgrade Preservation:** Installs `Basic`, manually installs `mod-sci-specialist` (`USER_MANUAL`), upgrades profile to `Master`, then switches profile back to `Pro`; asserts `mod-sci-specialist` is preserved (`REQ-INS-005`).
5. **Fault-Injected Rollback Recovery:** Injects a simulated process kill (`taskkill /F`) during `TX_STAGE_UNPACK` and `TX_BACKUP_PRIOR` mid-upgrade; relaunches app and asserts automatic rollback to the intact prior version (`REQ-INS-006`).

---

## 4. CI/CD Pipeline & Automated Release Gates

Every pull request and release tag in the GitHub repository must pass the following 6 mandatory automated CI gates before merging or publishing:

```mermaid
flowchart LR
    G1["Gate 1: Static & License Audit<br/>(Java 21 Compile, SpotBugs, Apache-2.0 License Check, Forbidden API Check)"]
    G2["Gate 2: Unit & SDK Contract Suite<br/>(JUnit 5 + jqwik + ModuleContractTestHarness on all 26 Modules)"]
    G3["Gate 3: Security & Zero-History Gate<br/>(Hostile Fixtures, Jazzer Fuzz Regression, Canary Privacy Forensics Scan)"]
    G4["Gate 4: GUI & Large-File Stress Gate<br/>(TestFX 8-Stage Pipeline + 1GB-Heap Multi-GB Streaming Tests)"]
    G5["Gate 5: Reproducible Packaging & Signing<br/>(jlink + jpackage + .citmod Ed25519 Signing + Manifest Size Verification)"]
    G6["Gate 6: Clean Windows VM Installer Matrix<br/>(Win 10/11 x64 & ARM64 4-Profile Install, Upgrade, Rollback & Uninstall)"]

    G1 --> G2 --> G3 --> G4 --> G5 --> G6
```

### 4.1 Forbidden API Bytecode Enforcement (Gate 1)
A custom Gradle bytecode verification task (`verifyModuleSandboxBytecode`) scans all compiled module JARs (`org.convertit.mod.*`) and fails the build immediately if any module references:
- `javafx.print.*` or `javax.print.*` (enforcing `REQ-GUI-010` No Printing).
- `java.net.Socket`, `java.net.http.HttpClient`, `java.net.URL.openConnection` (enforcing `REQ-PRV-001` / `REQ-PRV-002` Zero Network in modules).
- `java.lang.Runtime.exec` or `java.lang.ProcessBuilder` inside `IN_PROCESS_JVM` modules (enforcing `REQ-SAF-007` and `REQ-MOD-004`).
- `java.util.prefs.Preferences` or raw `java.io.FileOutputStream` bypassing `StagingOutputSink` (enforcing `REQ-PRV-008` Zero History).

---

## 5. Testing & QA Acceptance Criteria
- [x] Defines all 14 required testing disciplines (Unit, Integration, E2E, GUI, Module Compatibility, Format Fixtures, Security/Fuzzing, Performance, Memory, Large-File, Installation, Upgrade/Rollback, Regression, CI/CD Gates).
- [x] Specifies quantitative, measurable pass/fail thresholds ($\ge 85\%$ core coverage, $\le 1.8\text{ s}$ startup, $\le 500\text{ ms}$ cancellation, $\le 3\text{ s}$ process exit, $0$ canary history matches, 25–50 GB streaming under 1 GB heap).
- [x] Integrates `ModuleContractTestHarness` and Forbidden API bytecode scanning directly into the automated CI/CD pipeline.
