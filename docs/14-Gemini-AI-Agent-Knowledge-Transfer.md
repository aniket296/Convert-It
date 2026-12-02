# Document 14: Gemini AI Agent Knowledge Transfer (KT) Guide
**Project:** Convert It — Offline-First Windows Document Toolkit & Universal File Extractor  
**Baseline Version:** `v1.0.0` (Docs `00–13` + Implementation Phases `Impl-1` through `Impl-10` Complete)  
**Repository Path (Local):** `d:\projects\Convert It`  
**Git Remote:** `https://github.com/aniket296/Convert-It.git` (Branch: `main`, Tag `v1.0.0` at `9451165`, Latest prior commit: `716bab1`)  
**License:** Apache License 2.0 ([`LICENSE`](../LICENSE), [`NOTICE`](../NOTICE))  
**Intended Audience:** Incoming Gemini AI Coding / Architecture Agents taking over development, maintenance, or `v1.1+` production hardening of this repository.

---

## 1. Executive Briefing (60-Second Onboarding)

**Convert It** is a 100% offline-first, privacy-hardened Windows desktop application combining a PDF/document toolkit, universal archive extractor, universal file converter, structured data transformer, media/OCR utilities, static binary/database/disk-image inspectors, specialist CAD/GIS/scientific/carving modules, and a visual `.citflow` workflow engine — all unified under one modular Java 21 LTS JPMS architecture.

### Current Ground Truth (`v1.0.0`)
- **Specification Suite:** 14 cross-audited engineering documents in [`docs/`](.) (`docs/00` through `docs/13`), covering 65 consolidated requirement blocks (`Q1–Q186`).
- **Codebase:** **13 JPMS modules** totaling **135 Java source files**, compiling with zero warnings under `javac --release 21 -Xlint:all,-serial -Werror`.
- **Catalogue:** **34 official packages** (8 Shared Processing Engines + 26 Domain Modules exposing **33 live operations** across 4 installation profiles: `BASIC`, `PRO`, `MASTER`, `CUSTOMIZED`).
- **Desktop Workbench:** Launches locally via [`run-convert-it.ps1`](../run-convert-it.ps1) or double-clicking [`Launch-Convert-It.bat`](../Launch-Convert-It.bat) into a Windows 11 Fluent dark-card Swing workbench (`ConvertItDesktopWorkbenchFrame`) wired to all 26 modules, 8-stage pipeline stepper, drag-and-drop input zone, 1-click demo fixtures, live Module Manager, and 4 themes.
- **Verification:** All **6 CI/CD Release Gates** pass via `ReleaseV1VerificationSuite` (`.\run-convert-it.ps1 --verify-release-gates`), including Forbidden API scan, 34-package Ed25519 signing/tamper checks, 1,000-iteration fuzzing, 50 GB sparse streaming under `-Xmx1024m`, and Canary Privacy Forensics.
- **Critical Honesty Note:** Because Gradle CLI, Maven Central downloads, JavaFX 21 SDK, and native CLI tools (`7-Zip`, `FFmpeg`, `Tesseract`, WiX v4) are **not yet installed on this dev machine**, the `v1.0.0` baseline runs on **pure-JDK self-contained lightweight engine implementations** and a **pure-`java.desktop` Swing Fluent UI**. Replacing those baseline stubs with real third-party production engines, JavaFX 21 + AtlantaFX UI, Win32 FFM Job Objects, and `jpackage`/WiX native installer packaging is the primary engineering mission for `v1.1+` (detailed in **Section 6 & Section 7**).

---

## 2. Non-Negotiable Product, Security & Privacy Invariants

**NEVER weaken, bypass, or compromise any of the following hard invariants.** Every PR or phase change is audited against these rules (enforced automatically by `ReleaseV1VerificationSuite` and `ModuleContractTestHarness`):

| # | Hard Invariant | Concrete Technical Rule | Enforcing Gate / Class |
| :--- | :--- | :--- | :--- |
| **1** | **100% Offline Local Execution** | Zero external file uploads, zero telemetry/analytics/crash-reporting beacons, zero built-in or cloud AI/LLM models (`REQ-PRV-001`, `003`, `005`). | Gate 1 Forbidden API Scan (`java.net.http`, `java.net.URL`, `java.net.Socket` banned in modules & core) |
| **2** | **Strict Zero Persistent History** | Never persist MRU lists, input/output filenames, directory paths, content hashes, or execution timestamps in `settings.json`, `module-settings\`, `.citflow` templates, or diagnostic logs (`REQ-PRV-002`, `006`). Ephemeral search indexes (`mod.search.metadata`) MUST live in RAM/session scratch and wipe on exit. | `ZeroHistoryConfigurationService`, `SanitizedDiagnosticsExporter`, Gate 5 Canary Privacy Forensics |
| **3** | **Zero Background Processes After Close** | No tray daemons, no Windows Services, no scheduled tasks, no background updaters. All child worker processes MUST terminate within `<= 3,000 ms` of closing the last window. | `IsolatedWorkerSupervisor`, `MultiWindowWorkspaceManager` |
| **4** | **Read-Only Inputs & Non-Destructive Outputs** | All user inputs MUST open strictly `StandardOpenOption.READ`. Output commits MUST use `StandardOpenOption.CREATE_NEW` with safe auto-rename (`file (1).ext`) default — NEVER silently overwrite an existing file. | `ReadOnlyFileInputSource`, `StagingAndScratchService`, `ModuleContractTestHarness` |
| **5** | **Transient Zeroizable Passwords** | Passwords MUST ONLY be handled via `TransientSecret` (`char[]`/`byte[]` zeroized via `Arrays.fill(..., '\0')` in `close()`/`finally`). Never store in `String`, never persist to disk, never silently reuse across unrelated jobs. | `TransientSecret`, `TransientCredentialService` |
| **6** | **No Execution of User Files & No Printing** | Never execute, dynamically load, or shell-launch inspected user binaries, macros, scripts, or SQL triggers. Never claim antivirus/malware scanning. **ZERO** printing APIs (`javafx.print`, `javax.print`, `java.awt.print`) anywhere in the codebase (`REQ-GUI-010`). | Gate 1 Forbidden API Scan (`javax.print`, `javafx.print`, `java.awt.Desktop.open/print`) |
| **7** | **Honest 6-Tier Support Classification** | Every format-operation pair MUST declare an explicit `SupportLevel` (`FULL`, `LIMITED`, `READ_ONLY`, `PARTIAL_RECOVERY`, `EXPERIMENTAL`, `UNSUPPORTED`) with honest limitation notes. Never overpromise. | `FormatSupportEntry`, `OperationDescriptor`, `Doc 06` |
| **8** | **4 Unified Profiles & Channel Safety** | One application with 4 profiles (`BASIC`, `PRO`, `MASTER`, `CUSTOMIZED`). `MASTER` installs ONLY `STABLE` modules; `BETA`/`DEV_PREVIEW` require explicit opt-in. Profile switching MUST NEVER silently delete `USER_MANUAL` modules. | `FourProfileInstallerBootstrapper`, `InAppModuleManagerService` |
| **9** | **Parser & Archive Guardrails** | Enforce Zip-Slip canonical path containment, decompression-bomb ratio/byte/file-count caps, symlink rejection, and bounded heap (`-Xmx1024m`) streaming via `SeekableByteChannel`. | `DecompressionBombPolicy`, `GuardedStagingOutputSink`, Gate 3 Fuzzing, Gate 4 50 GB Stress Test |
| **10** | **Cryptographic Module Authenticity** | Official `.citmod` packages and catalogues MUST pass 4-stage Ed25519 signature + per-entry SHA-256 + revocation checks before installation/load. | `Ed25519PackageVerifier`, `RevocationList`, Gate 2 |

---

## 3. Architecture & SPI Topology at a Glance

Convert It follows a strict **5-Layer JPMS Architecture** (full spec in [`docs/03-Complete-System-Architecture.md`](03-Complete-System-Architecture.md) and [`docs/04-Core-API-and-Module-SDK-Specification.md`](04-Core-API-and-Module-SDK-Specification.md)):

```text
Layer 1: Presentation Shell (ui/convertit-ui-shell)
   ├── ConvertItDesktopWorkbenchFrame (Active Windows 11 Fluent Swing Workbench)
   ├── OperationCatalogueService, EightStagePipelineController, DeclarativeOptionFormModel
   ├── MultiWindowWorkspaceManager, ThemeAndAccessibilityManager
   └── ContextualOfflineHelpService, SanitizedDiagnosticsExporter
         │
         ▼
Layer 2: Core Orchestration, Security & Packaging Services
   ├── core/convertit-core-services (JobOrchestratorService, FormatDetectionService,
   │     StagingAndScratchService, GuardedStagingOutputSink, ReadOnlyFileInputSource,
   │     AdaptiveResourceGovernor, ZeroHistoryConfigurationService, TransientCredentialService)
   ├── core/convertit-core-security (Ed25519PackageVerifier, RevocationList)
   ├── packaging/convertit-packaging-resolver (ModuleDependencyResolver, DiskSpaceAndCacheCalculator,
   │     AtomicPackageTransactionEngine, InAppModuleManagerService)
   └── packaging/convertit-installer-bootstrapper (OfficialCatalogueSeeder,
         FourProfileInstallerBootstrapper, WindowsExplorerIntegrationService, CleanUninstallerService)
         │
         ▼
Layer 3: Dual-Mode Module Host & Isolation (core/convertit-worker-host)
   ├── LazyModuleLifecycleRegistry (DISCOVERED -> VERIFIED -> LOADED -> ACTIVE -> UNLOADED)
   ├── Cit1IpcProtocol (Length-prefixed binary framing + 256-bit nonce auth)
   └── IsolatedWorkerSupervisor (IN_PROCESS_JVM vs ISOLATED_PROCESS child worker)
         │
         ▼
Layer 4: Public Module SDK SPI & Contract Harness
   ├── sdk/convertit-sdk-api (ConvertItModuleProvider, OperationHandler, InputSource,
   │     StagingOutputSink, OptionDescriptor<T> sealed hierarchy, OperationResult sealed hierarchy,
   │     TransientSecret, SupportLevel, MagicSignature, ModuleManifest)
   └── sdk/convertit-module-sdk-test (7-Point ModuleContractTestHarness)
         │
         ▼
Layer 5: Shared Processing Engines (8) & Domain Modules (26)
   ├── modules/convertit-modules-basic (4 Engines + 6 BASIC Modules)
   ├── modules/convertit-modules-pro (3 Engines + 10 PRO Modules)
   ├── modules/convertit-modules-master-dev (1 Engine + 4 MASTER Part 1 Modules)
   └── modules/convertit-modules-master-specialist (4 MASTER Part 2 Modules + 2 Opt-In BETA Modules)
```

### Canonical 8-Stage User Workflow (`PipelineStage`)
Every operation runs through the same deterministic state machine in `EightStagePipelineController`:
1. `OPEN_APP` -> 2. `SELECT_OPERATION` -> 3. `SELECT_FILES` -> 4. `CONFIGURE_OPTIONS` -> 5. `VALIDATE` -> 6. `PROCESS` -> 7. `PREVIEW` -> 8. `SAVE_OUTPUT`

### Key SPI Contracts (`org.convertit.sdk.api`)
- **`ConvertItModuleProvider`**: Entry point implemented by every module (`manifest()`, `operations()`, `formats()`, `initialize(ModuleContext)`, `shutdown()`).
- **`OperationHandler`**: Implements `descriptor()`, `validate(inputs, options)`, and `execute(ExecutionContext)` returning sealed `OperationResult` (`Success`, `PartialSuccess`, `Cancelled`, `Failure`).
- **`OptionDescriptor<T>`** (sealed): `BooleanOption`, `IntRangeOption`, `DoubleRangeOption`, `EnumChoiceOption`, `StringPatternOption`, `TransientPasswordOption` — each tagged `OptionVisibility.ESSENTIAL` or `ADVANCED` for progressive-disclosure UI generation.
- **`ExecutionContext`**: Gives handlers `inputs()` (read-only), `outputSink()` (guarded staging), `options()`, `progressTracker()`, `cancellationToken()`, `pauseGate()`, `credentialProvider()`, and `diagnostics()`.

---

## 4. Complete Repository Map

### 4.1 Specification Suite (`docs/`)
Read the relevant spec before modifying any subsystem:

| Document | Scope |
| :--- | :--- |
| [`docs/00-Requirements-Traceability-Matrix.md`](00-Requirements-Traceability-Matrix.md) | 65 consolidated requirement blocks (`Q1–Q186`), contradiction resolutions, `UDP-001`–`UDP-006` |
| [`docs/01-Project-Audit-Report.md`](01-Project-Audit-Report.md) | Greenfield baseline audit & risk register |
| [`docs/02-Master-Software-Requirements-Specification.md`](02-Master-Software-Requirements-Specification.md) | Master SRS, 6-tier `SupportLevel` standard, 18 domains, quantitative NFRs |
| [`docs/03-Complete-System-Architecture.md`](03-Complete-System-Architecture.md) | 5-layer topology, 8 core services, dual-mode isolation, lifecycle |
| [`docs/04-Core-API-and-Module-SDK-Specification.md`](04-Core-API-and-Module-SDK-Specification.md) | `.citmod` format, `module-manifest.json`, Java 21 SPI, `CIT1` IPC, 7-point harness |
| [`docs/05-Installer-and-Module-Management-Specification.md`](05-Installer-and-Module-Management-Specification.md) | 4 profiles, DAG resolver, disk-space gate, rollback journal, Module Manager |
| [`docs/06-Module-Dependency-and-Compatibility-Matrix.md`](06-Module-Dependency-and-Compatibility-Matrix.md) | Complete 8 shared engines + 26 domain modules + honest format support matrix |
| [`docs/07-Storage-and-Configuration-Architecture.md`](07-Storage-and-Configuration-Architecture.md) | AppData layout, NTFS user-ACL scratch, zero-history `.citflow`/`settings.json`, relocation |
| [`docs/08-Security-and-Privacy-Architecture.md`](08-Security-and-Privacy-Architecture.md) | STRIDE threat model, Win32 Job Objects, Ed25519, parser guardrails, Canary Forensics |
| [`docs/09-Windows-Compatibility-and-Integration-Specification.md`](09-Windows-Compatibility-and-Integration-Specification.md) | Win 10/11 matrix (`win-x64` Tier-1, `win-arm64` Tier-2, `win-x86` unsupported), Explorer, `jpackage` |
| [`docs/10-Testing-QA-and-Release-Strategy.md`](10-Testing-QA-and-Release-Strategy.md) | 14 testing disciplines, 6 CI/CD release gates, quantitative SLAs |
| [`docs/11-Antigravity-Agent-Instructions.md`](11-Antigravity-Agent-Instructions.md) | 8 specialized AI agent roles & ownership boundaries |
| [`docs/12-Implementation-Roadmap.md`](12-Implementation-Roadmap.md) | 10-phase engineering roadmap (`Impl-1` through `Impl-10`) |
| [`docs/13-Final-Consistency-Audit-and-Readiness-Report.md`](13-Final-Consistency-Audit-and-Readiness-Report.md) | 14-point audit sign-off and readiness report |

### 4.2 All 13 JPMS Subprojects & Key Entry Points

| # | Path | JPMS Module | Key Classes |
| :--- | :--- | :--- | :--- |
| 1 | `sdk/convertit-sdk-api` | `org.convertit.sdk.api` | `ConvertItModuleProvider`, `OperationHandler`, `ExecutionContext`, `InputSource`, `StagingOutputSink`, `TransientSecret`, `OptionDescriptor`, `OperationResult`, `ModuleManifest` |
| 2 | `sdk/convertit-module-sdk-test` | `org.convertit.sdk.test` | `ModuleContractTestHarness` (7-point contract verifier) |
| 3 | `core/convertit-core-security` | `org.convertit.core.security` | `Ed25519PackageVerifier`, `RevocationList` |
| 4 | `core/convertit-core-services` | `org.convertit.core.services` | `JobOrchestratorService`, `AdaptiveResourceGovernor`, `FormatDetectionService`, `StagingAndScratchService`, `GuardedStagingOutputSink`, `ReadOnlyFileInputSource`, `DecompressionBombPolicy`, `ZeroHistoryConfigurationService`, `StorageLocationsConfig`, `TransientCredentialService` |
| 5 | `core/convertit-worker-host` | `org.convertit.core.worker` | `LazyModuleLifecycleRegistry`, `Cit1IpcProtocol`, `IsolatedWorkerSupervisor` |
| 6 | `packaging/convertit-packaging-resolver` | `org.convertit.packaging.resolver` | `ModuleDependencyResolver`, `DiskSpaceAndCacheCalculator`, `AtomicPackageTransactionEngine`, `InAppModuleManagerService` |
| 7 | `packaging/convertit-installer-bootstrapper` | `org.convertit.packaging.installer` | `OfficialCatalogueSeeder` (34 packages), `FourProfileInstallerBootstrapper`, `WindowsExplorerIntegrationService`, `CleanUninstallerService` |
| 8 | `modules/convertit-modules-basic` | `org.convertit.modules.basic` | `BasicSharedEngines` (4 engines) + 6 `BASIC` providers (`PdfCore`, `OfficeWord`, `OfficeSheet`, `ArchiveExtractor`, `DataTabular`, `CryptoHash`) |
| 9 | `modules/convertit-modules-pro` | `org.convertit.modules.pro` | `ProSharedEngines` (3 engines) + 10 `PRO` providers (`PdfSecurity`, `OcrTesseract`, `OfficePresentEbook`, `DataStructured`, `ImageCore`, `MediaConverter`, `DiffDuplicate`, `CryptoVault`, `SearchMetadata`, `WorkflowEngine`) |
| 10 | `modules/convertit-modules-master-dev` | `org.convertit.modules.master.dev` | `StaticInspectionEngines` (1 engine) + 4 `MASTER` Part 1 providers (`BinaryInspect`, `DatabaseInspect`, `DevUtilities`, `DiskImage`) |
| 11 | `modules/convertit-modules-master-specialist` | `org.convertit.modules.master.specialist` | 4 `MASTER` Part 2 providers (`Cad3d`, `GisGeospatial`, `ScientificSpecialist`, `RecoveryCarver`) + `OptInBetaModules` (2 `BETA` providers: `image.raw.heic`, `office.legacy.ole`) |
| 12 | `ui/convertit-ui-shell` | `org.convertit.ui.shell` | `ConvertItDesktopWorkbenchFrame` (main desktop GUI), `ConvertItShellLauncher`, `OperationCatalogueService`, `EightStagePipelineController`, `DeclarativeOptionFormModel`, `MultiWindowWorkspaceManager`, `ThemeAndAccessibilityManager`, `ContextualOfflineHelpService`, `SanitizedDiagnosticsExporter` |
| 13 | `tests/convertit-release-verification` | `org.convertit.tests.release` | `ReleaseV1VerificationSuite` (Master 6-Gate Release Verifier) |

### 4.3 Root Build, Launcher & IDE Files
- [`run-convert-it.ps1`](../run-convert-it.ps1) — Primary PowerShell build/run/verify script (compiles all 13 JPMS modules to `build\runtime-modules` with JDK 24 `--release 21` and launches GUI or 6-Gate Verification Suite).
- [`Launch-Convert-It.bat`](../Launch-Convert-It.bat) — Double-clickable Windows Explorer launcher invoking `run-convert-it.ps1`.
- [`settings.gradle.kts`](../settings.gradle.kts), [`build.gradle.kts`](../build.gradle.kts), [`gradle.properties`](../gradle.properties), [`gradle/libs.versions.toml`](../gradle/libs.versions.toml) — Authored Gradle 8.x Kotlin DSL build definitions & version catalog (ready for Gradle Wrapper bootstrap).
- [`.vscode/settings.json`](../.vscode/settings.json), [`tasks.json`](../.vscode/tasks.json), [`launch.json`](../.vscode/launch.json), [`extensions.json`](../.vscode/extensions.json) — VS Code Java 21 / launcher configuration.

---

## 5. Local Windows Dev Environment & Critical Gotchas

Read this section carefully before running any shell commands on this Windows machine — it prevents 90% of wasted debugging cycles:

### 5.1 Installed Toolchain Quirks
1. **Default `java` on `PATH` is JDK 8 (`1.8.0_202`)!** Do **NOT** call bare `javac` or `java`. Always use JDK 24 with `--release 21`:
   - `C:\Program Files\Java\jdk-24\bin\javac.exe`
   - `C:\Program Files\Java\jdk-24\bin\java.exe`
2. **Stale Environment `CLASSPATH` Breaks `-Werror`:** The machine has a stale system `CLASSPATH` pointing to a missing `D:\JConnector\mysql-connector-j-9.6.0.jar`, which causes `javac -Werror` to fail on a `[path]` warning. **ALWAYS** run `$env:CLASSPATH = ""` before `javac` (already handled in `run-convert-it.ps1`).
3. **Gradle Is NOT Installed Globally Yet:** There is no `gradle` binary on `PATH` and no `gradle/wrapper/gradle-wrapper.jar` checked in yet. Local compilation and testing currently use direct JPMS `javac`/`java` via `run-convert-it.ps1` and the module `*SelfCheckRunner` classes.
4. **JavaFX 21 SDK Is NOT Installed Locally Yet:** `ui/convertit-ui-shell` uses `requires transitive java.desktop;` (pure Swing + custom Java2D Fluent rendering) so the desktop workbench runs out-of-the-box with zero external JAR downloads.

### 5.2 Everyday Commands (PowerShell)
```powershell
# 1. Run all 6 CI/CD Release Gates (fast verification after any code edit)
.\run-convert-it.ps1 --verify-release-gates

# 2. Launch the interactive Desktop Workbench GUI (use BypassSandbox: true in agent terminal)
.\run-convert-it.ps1

# 3. Smoke-test headless/automated UI boot without leaving a window open
.\run-convert-it.ps1 --verify-launch

# 4. FORCE FULL RECOMPILE after editing any .java file!
# IMPORTANT GOTCHA: run-convert-it.ps1 skips javac if ReleaseV1VerificationSuite.class already exists.
# Always delete build\runtime-modules first after editing source files:
Remove-Item -Recurse -Force build\runtime-modules -ErrorAction SilentlyContinue
.\run-convert-it.ps1 --verify-release-gates
```
> **Recommended quick improvement for next agent:** Add a `--rebuild` switch (or timestamp/mtime check) to [`run-convert-it.ps1`](../run-convert-it.ps1) so edits automatically trigger recompilation without manual folder deletion.

### 5.3 Windows Agent Sandbox & Compiler Gotchas
1. **`git add` / `git commit` / `git push` Inside Sandbox:** Windows sandbox denies `.git/index.lock` writes (`Permission denied`). Run read-only `git status`/`git log`/`git diff` sandboxed, and run `git add`, `git commit`, `git push` with `BypassSandbox: true`.
2. **Launching the GUI Window:** Run `.\run-convert-it.ps1` with `BypassSandbox: true` if the user wants to see and interact with the desktop window on their screen.
3. **Socket / Loopback Fallback in `IsolatedWorkerSupervisor`:** Windows sandbox blocks `AF_UNIX` bind and `java.nio.channels.Pipe.open()` (which uses TCP loopback on Windows). `IsolatedWorkerSupervisor` intentionally falls back to in-memory `PipedInputStream`/`PipedOutputStream` when sandboxed; do not remove this fallback if running `ReleaseV1VerificationSuite` inside a sandbox.
4. **50 GB Sparse Stress Test (`Gate 4`):** `ReleaseV1VerificationSuite` creates its 50 GiB test file using `Files.newByteChannel(..., CREATE_NEW, WRITE, SPARSE)` so NTFS allocates it instantaneously without zero-filling 50 GB of disk. Keep `SPARSE` intact or Gate 4 will blow past its `200 ms` SLA.
5. **Strict JPMS Compiler Flags (`-Xlint:all,-serial -Werror`):**
   - Every exported public class MUST declare an explicit constructor (`[missing-explicit-ctor]`).
   - Any `AutoCloseable` resource exposed in `try-with-resources` should narrow `close() throws IOException` (avoid `throws Exception`) and be referenced inside the block (`[try]`).
   - Any type appearing in a public exported method/class signature (e.g., `JFrame` from `java.desktop`, `StagingAndScratchService` from `org.convertit.core.services`) MUST be declared `requires transitive` in `module-info.java` (`[exports]`).
6. **Git Tag Note:** Annotated tag `v1.0.0` points to commit `9451165`; commit `716bab1` (`Launch-Convert-It.bat`) and this KT doc sit ahead of `v1.0.0` on `main`. Do not force-move `v1.0.0` unless the user explicitly asks; use `v1.0.1` or `v1.1.0` for future releases.

---

## 6. Honest Gap Analysis: What Is Built vs. What Remains (`v1.0.0` -> Production)

**Critical Rule:** Never claim a pure-JDK stub is a production third-party engine. Be transparent about the exact boundary:

| Subsystem | Current `v1.0.0` Baseline State (Verified Working) | Remaining Production Engineering (`v1.1+`) |
| :--- | :--- | :--- |
| **Build & Dependencies** | Authored Gradle Kotlin DSL + `libs.versions.toml`; direct `javac` JPMS build via `run-convert-it.ps1`. Zero external JARs required. | Bootstrap Gradle 8.x Wrapper (`gradlew.bat`), resolve Maven Central deps from `libs.versions.toml`, run JUnit 5 / AssertJ / jqwik / TestFX via Gradle. |
| **Core Services, Security & Packaging** | Real pure-JDK implementations: `Ed25519PackageVerifier`, `RevocationList`, `ZeroHistoryConfigurationService`, `StagingAndScratchService` (NTFS user ACLs), `GuardedStagingOutputSink` (Zip-Slip/bomb guards), `JobOrchestratorService` (Virtual Threads), `ModuleDependencyResolver` (DAG), `AtomicPackageTransactionEngine` (journal rollback), `FourProfileInstallerBootstrapper`. | Wire real `HKCU` Windows Registry writes in `WindowsExplorerIntegrationService` (currently models registry keys safely without mutating the host OS registry), add real offline/online HTTP mirror client strictly scoped to the Installer/Module Manager layer (never in processing modules). |
| **Worker Isolation (`core/convertit-worker-host`)** | Real `CIT1` binary IPC framing, 256-bit nonce handshake, `AF_UNIX` transport (with sandbox stream fallback), `ProcessHandle` tree kill. | Implement true Java 21 Foreign Function & Memory (FFM) bindings to `kernel32.dll` (`CreateJobObjectW`, `SetInformationJobObject` with `JOB_OBJECT_LIMIT_KILL_ON_JOB_CLOSE`, memory/CPU caps, `AssignProcessToJobObject`) + spawn real child JVM/native worker processes. |
| **UI Presentation (`ui/convertit-ui-shell`)** | Modern Windows 11 Fluent dark-card Swing workbench (`ConvertItDesktopWorkbenchFrame`) wired to all 26 modules / 33 operations, 8-stage stepper, drag-and-drop, 1-click demo fixtures, Module Manager, 4 themes. | Migrate/upgrade presentation layer to **JavaFX 21 + AtlantaFX + Ikonli** (`UDP-001`) once Gradle + JavaFX SDK are bootstrapped; add rich native previews (PDF page canvas, image zoom/pan, tabular virtualized grid, 50 GB virtualized Hex Viewer, visual `.citflow` node canvas) and TestFX UI automation. |
| **Shared Processing Engines (8 Engines)** | Self-contained pure-JDK lightweight baselines in `BasicSharedEngines`, `ProSharedEngines`, `StaticInspectionEngines` (real ZIP/GZIP/AES-256-GCM/SHA-2/SHA-3/ImageIO/PE/ELF/`.class`/SQLite header/STL/OBJ/DXF/GeoJSON/KML/GPX/DICOM header/signature carving). | Wire real production libraries & isolated native CLI adapters: **Apache PDFBox 3** (`engine.pdf`), **Apache POI 5** (`engine.office`), **BouncyCastle** Argon2id/BLAKE3/ChaCha20 (`engine.crypto`), **7-Zip / Apache Commons Compress** (`engine.archive.native`), **FFmpeg** (`engine.media.native`), **Tesseract OCR + tessdata** (`engine.ocr.native`), **SQLite-JDBC** read-only immutable URI (`engine.sqlite`), and **TwelveMonkeys / WebP / LibRaw** (`engine.image`). |
| **Specialist Formats (`Impl-8` & `Impl-9`)** | Read-only header/structure/metadata inspection & text/JSON/CSV/anonymized exports for PE/ELF/Class, SQLite header, ISO/VHD, STL/OBJ/DXF, GeoJSON/KML/GPX/WKT, DICOM/BibTeX, signature carver. | Expand deep binary parsers: full SQLite table/row export, DuckDB/Parquet/DBF/MDB, X.509 cert chain & regex playground, real ISO/CAB/MSI/WIM/VHDX payload extraction, glTF/GLB, Shapefile, FITS/NetCDF/HDF5, full DICOM PS3.15 tag scrubbing, legacy OLE2 POI (`mod.office.legacy.ole`). |
| **Native Windows Packaging** | Architecture & installer logic modeled in Java (`FourProfileInstallerBootstrapper`, `CleanUninstallerService`). | Build custom `jlink` minimal runtime + `jpackage` + **WiX Toolset v4** `ConvertItSetup.exe` (`UDP-003`) for `win-x64` (and `win-arm64`), Authenticode signing pipeline, and clean Windows uninstall testing. |

### Adopted Working Defaults (`UDP-001` through `UDP-006`)
These 6 technical proposals from [`docs/00-Requirements-Traceability-Matrix.md`](00-Requirements-Traceability-Matrix.md) were adopted as defaults in `v1.0.0` (confirm with the user before making irreversible vendor/license changes):
- `UDP-001`: JavaFX 21 + AtlantaFX + ControlsFX + Ikonli (Apache-2.0 / BSD).
- `UDP-002`: Java 21 native `AF_UNIX` Domain Sockets (`java.net.UnixDomainSocketAddress`) with `CIT1` binary frames.
- `UDP-003`: `jpackage` + WiX Toolset v4 native `ConvertItSetup.exe` sharing the Java DAG Resolver.
- `UDP-004`: Default 64 MB hybrid memory-to-disk streaming threshold per job (16 MB–512 MB configurable).
- `UDP-005`: OOXML (`DOCX`/`XLSX`/`PPTX`) in core engines; legacy 97–2003 OLE2 binary Office formats as `LIMITED` opt-in `mod.office.legacy.ole` (no 500 MB LibreOffice bundle).
- `UDP-006`: `.rar` is `FULL` for extraction/inspection and `UNSUPPORTED` for RAR creation (100% Apache-2.0 compliance).

---

## 7. Recommended Engineering Roadmap (`v1.1+`)

When the user asks to advance Convert It toward a production Windows release, propose executing in this phased order (waiting for user `"proceed"` between major phases):

1. **Phase `v1.1` — Gradle Wrapper & Pure-Java Production Libraries:**
   - Add Gradle 8.x Wrapper (`gradlew.bat`), fix any module-path Gradle compilation settings across all 13 subprojects, and wire `Apache PDFBox 3`, `Apache POI 5`, `Apache Commons Compress`, `BouncyCastle` (Argon2id/BLAKE3/ChaCha20-Poly1305), `Jackson`, and `SQLite-JDBC` into the shared engines.
   - Replace `run-convert-it.ps1` manual cache check with `--rebuild` or delegate to `gradlew`.
2. **Phase `v1.2` — Real OS Worker Isolation & Native Tool Adapters:**
   - Implement Java 21 FFM `kernel32.dll` Win32 Job Object bindings in `IsolatedWorkerSupervisor`.
   - Build isolated native worker adapters for `7-Zip` (7z/RAR/ISO/CAB/WIM), `FFmpeg` (audio/video transcoding/remuxing with progress piping), and `Tesseract` (offline OCR).
3. **Phase `v1.3` — JavaFX 21 + AtlantaFX Production UI:**
   - Upgrade `ui/convertit-ui-shell` to JavaFX 21 + AtlantaFX + Ikonli while keeping the 8-stage pipeline, Fluent dark/light/high-contrast themes, drag-and-drop, 1-click demo fixtures, virtualized previews (PDF/Image/Table/50 GB Hex), visual `.citflow` editor, and TestFX suite.
4. **Phase `v1.4` — Native Windows Installer (`jlink` + `jpackage` + WiX v4) & Explorer Integration:**
   - Produce real `ConvertItSetup.exe` (`win-x64` / `win-arm64`), wire `HKCU` Windows Explorer `"Open With"` / `"Send To"` / context-menu registration, and validate rollback/uninstall on clean Windows VMs.
5. **Phase `v1.5` — Specialist Module Depth & CI Automation:**
   - Expand `Impl-8`/`Impl-9` binary parsers (`DuckDB`, `Parquet`, `Shapefile`, `glTF`, `FITS`/`HDF5`/`NetCDF`, full `DICOM` PS3.15), add GitHub Actions Windows CI workflow running all 6 gates on every PR.

---

## 8. Standard Operating Procedures (SOPs) for Incoming Gemini Agents

### 8.1 How to Add or Upgrade a Domain Module
1. Check [`docs/06-Module-Dependency-and-Compatibility-Matrix.md`](06-Module-Dependency-and-Compatibility-Matrix.md) for the canonical module ID, profile (`BASIC`/`PRO`/`MASTER`/`BETA`), `SupportLevel`, and required shared engines.
2. Implement `ConvertItModuleProvider` + `OperationHandler`(s) in the appropriate `modules/convertit-modules-*` subproject using ONLY `org.convertit.sdk.api` and its declared shared engine (NEVER import `java.net.*`, `javax.print.*`, or `javafx.print.*`).
3. Register the package descriptor in `OfficialCatalogueSeeder` (`packaging/convertit-installer-bootstrapper`) if it is a new module.
4. Register the provider in `ConvertItDesktopWorkbenchFrame` (`ui/convertit-ui-shell`) and `ReleaseV1VerificationSuite` (`tests/convertit-release-verification`).
5. Validate every handler through the 7-point `ModuleContractTestHarness` (manifest, read-only input integrity, cancellation, pause/resume, zero-network, output staging safety, `SupportLevel` honesty).
6. Wipe `build\runtime-modules` and run `.\run-convert-it.ps1 --verify-release-gates` — all 6 gates MUST print `PASS`.

### 8.2 The 6 Mandatory Release Gates (`ReleaseV1VerificationSuite`)
| Gate | What It Proves |
| :--- | :--- |
| **Gate 1** | Static Forbidden API Scan across all 135 `.java` files (blocks `java.net.http`, `javax.print`, `javafx.print`, `Desktop.print`, etc.) |
| **Gate 2** | 34-Package Ed25519 Signing, Verification, 1-Byte Tamper Rejection & `RevocationList` Enforcement |
| **Gate 3** | 1,000-Iteration Parser/Archive Fuzzing (Zip-Slip, decompression bombs, corrupt headers, malformed UTF-8/CSV/JSON) |
| **Gate 4** | 50 GiB Sparse File Streaming & Hex/Hash Processing under `-Xmx1024m` (`< 200 ms` seek/open SLA, `< 800 MB` heap) |
| **Gate 5** | Canary Privacy Forensics Audit (runs live jobs with unique canary tokens and proves **0 byte leaks** across `settings.json`, `.citflow`, scratch, and diagnostics after exit) |
| **Gate 6** | End-to-End 26-Module / 33-Operation Contract & 4-Profile Installer/Rollback Verification |

### 8.3 Standing User Collaboration Preferences
- **Structured Phased Execution:** When tackling multi-phase work, break work into clear phases/sub-phases and wait for the user's `"proceed"` confirmation between phases when appropriate.
- **Commit & Push After Every Completed Phase/Deliverable:** Automatically write clean Conventional Commit messages (`feat(...)`, `fix(...)`, `docs(...)`, `chore(...)`), commit, and push to `origin/main` (using `BypassSandbox: true` on Windows for git writes).
- **Formatting & Communication:** Keep responses concise, use GitHub-flavored Markdown, and always provide clickable `file:///` links (with forward slashes on Windows) for every referenced file.
- **No Unfounded Claims:** Never invent capabilities, never hide stubs/limitations, and always verify changes by compiling and running `.\run-convert-it.ps1 --verify-release-gates`.

---

## 9. Ready-to-Use Handoff Prompt for a New Gemini AI Agent

You can copy-paste the following prompt to onboard any new Gemini AI agent session instantly:

> You are taking over engineering of **Convert It** (`d:\projects\Convert It`, remote `https://github.com/aniket296/Convert-It.git`, branch `main`).  
> Before taking any action, read [`docs/14-Gemini-AI-Agent-Knowledge-Transfer.md`](docs/14-Gemini-AI-Agent-Knowledge-Transfer.md) and [`README.md`](README.md) completely.  
> Strictly uphold all 10 non-negotiable offline-first, zero-history, file-safety, and privacy invariants. Use JDK 24 (`C:\Program Files\Java\jdk-24\bin\`) with `--release 21` and `$env:CLASSPATH = ""`, verify all changes with `.\run-convert-it.ps1 --verify-release-gates` (deleting `build\runtime-modules` after source edits), and commit & push to `origin/main` after completing each milestone.  
> First, confirm you have read the KT document and summarize your understanding, then let's begin with: **[INSERT YOUR NEXT TASK HERE]**.
