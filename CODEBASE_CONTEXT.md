# Convert It — Comprehensive Codebase Context (`CODEBASE_CONTEXT.md`)

**Repository:** `d:\projects\Convert It` (Remote: `https://github.com/aniket296/Convert-It.git`, Branch: `main`)  
**Version:** `1.0.0` (Apache License 2.0)  
**Architecture:** 100% Offline-First, Zero-History, Modular Windows Desktop Application (Java 21 LTS JPMS)  
**Source Footprint:** 13 JPMS Subprojects · 135 `.java` Source Files · 15 Governance/Specification Docs (`docs/00`–`docs/14`) · 34 Official Catalogue Packages (8 Shared Engines + 26 Domain Modules) · 30 Live Executable Operations (+ 3 Seeded UI Catalogue Metadata Entries)

---

## 1. Project Overview & Tech Stack

### 1.1 Application Purpose
**Convert It** is an offline-first Windows desktop document toolkit and universal file extractor combining:
- **PDF & Office Processing:** Merge, split, watermark, true content redaction, XMP/JS sanitization, DOCX/XLSX/PPTX/ODT/ODS/ODP/EPUB to PDF/Markdown/HTML/JSON/CSV conversion.
- **Universal File Extraction & Archives:** ZIP/GZIP/7Z/TAR/XZ/ZSTD/RAR (extract-only) and ISO/CAB/WIM/VHD inspection with strict Zip-Slip and decompression-bomb guardrails.
- **Data, Media & Offline OCR:** CSV/TSV/JSON/JSONL/Markdown/YAML/XML transforms, deterministic AI-ready corpus export, batch image conversion & EXIF stripping, audio/video container remuxing, and offline classical OCR.
- **Security, Analysis & Workflows:** Cryptographic checksum manifests (`SHA-256`, `SHA-512`, `SHA3-256`, `CRC32`), authenticated `AES-256-GCM` `.citvault` encryption, cryptographic duplicate detection, ephemeral in-session search/metadata inspection, and zero-history `.citflow` DAG workflow templates.
- **Developer & Specialist Inspection:** Strictly read-only static inspection of PE/ELF/Java `.class` binaries, 50 GB+ seekable Hex Viewer, read-only SQLite binary inspection, JWT/Base64/Hex codecs, 3D mesh (`STL`/`OBJ`) & 2D `DXF`, GIS (`GeoJSON`/`KML`/`GPX`/`WKT`), medical `DICOM` PS3.15 PHI anonymization, signature file carving, and opt-in `BETA` codecs (`RAW/HEIC`, legacy OLE2).

### 1.2 Tech Stack & Key Dependencies

| Layer | Active Local Runtime (`v1.0.0` Baseline) | Planned / Authored Gradle Catalog (`gradle/libs.versions.toml`) |
| :--- | :--- | :--- |
| **Language & Runtime** | Java 21 LTS (`--release 21`, JPMS Modules, Records, Sealed Interfaces, Virtual Threads) compiled via local JDK 24 (`C:\Program Files\Java\jdk-24\bin\`) | Java 21 LTS toolchain (`convertit.java.version=21`) |
| **Desktop Frontend / UI** | **Python 3.10+ / PySide6 (`ui-python/`)** plain flat Windows desktop UI (4-Profile setup, Home tool grid + search, focused single-tool Workbench with drag-and-drop & immediate Save As; Light/Dark theme; zero Swing, zero preview pane, zero history) | PySide6 `>=6.7.0` communicating strictly via air-gapped NDJSON over `stdin`/`stdout` (`subprocess.Popen` with `CREATE_NO_WINDOW`) |
| **Backend / Core Runtime** | Pure JDK 21 Standard Library (`java.nio.file`, `java.security` Ed25519/SHA-2/SHA-3/AES-GCM, `java.net.UnixDomainSocketAddress`, `Executors.newVirtualThreadPerTaskExecutor()`, `java.util.zip`, `javax.imageio`) | Jackson `2.18.1` (`jackson-databind`, `jackson-datatype-jsr310`), BouncyCastle `1.79` (`bcprov-jdk18on`), Apache PDFBox `3.0.3`, Apache POI `5.3.0`, Apache Commons Compress `1.27.1`, SQLite JDBC `3.47.0.0` |
| **Database System** | **None.** Convert It is an air-gapped, zero-history desktop app with **no SQL/NoSQL server, no ORM, and no user/clinical/transactional database**. Local state uses atomic flat JSON/journal files (see Section 3). | Read-only external SQLite file analysis via `org.xerial:sqlite-jdbc:3.47.0.0` (`?immutable=1&mode=ro`) |
| **Build System** | Direct JPMS `javac` / `java` orchestration via [`run-convert-it.ps1`](run-convert-it.ps1) (Gradle CLI & wrapper JAR are not installed locally yet) | Gradle 8.x Kotlin DSL (`settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml`) |
| **Testing & Verification** | Built-in `ReleaseV1VerificationSuite` (6 CI/CD gates) + per-module `*SelfCheckRunner` suites + JUnit 5 test classes | JUnit Jupiter `5.11.3`, AssertJ `3.26.3`, jqwik `1.9.1`, TestFX `4.0.18` |
| **Target Platform** | Windows 10 (22H2+) / Windows 11 (`win-x64` Tier-1, `win-arm64` Tier-2; `win-x86` formally rejected) | Custom `jlink` + `jpackage` + WiX Toolset v4 (`ConvertItSetup.exe`) |

### 1.3 Exact Local Build, Verification & Launch Commands

> **No external package installation or database migration step is required** in the `v1.0.0` pure-JDK baseline (`gradle` is not installed locally; `run-convert-it.ps1` compiles all 13 JPMS modules directly using JDK 24 with `--release 21 -Xlint:all,-serial -Werror`).

```powershell
# 1. Launch the PySide6 Desktop Frontend (auto-compiles Java 21 backend, creates .venv, installs PySide6)
.\run-convert-it.ps1
# Or double-click Launch-Convert-It.bat from Windows Explorer

# 2. Run headless Java backend smoke check (30 live operations across 26 modules, zero Swing)
.\run-convert-it.ps1 --verify-launch

# 3. Run all 6 mandatory CI/CD Release Verification Gates under -Xmx1024m
.\run-convert-it.ps1 --rebuild --verify-release-gates

# 4. Run Python <-> Java NDJSON End-to-End integration tests
.\run-convert-it.ps1 --verify-e2e
```

If invoking `javac`/`java` manually on this Windows workstation:
```powershell
$env:CLASSPATH = ""  # REQUIRED: clears stale system CLASSPATH that triggers -Werror failure
& "C:\Program Files\Java\jdk-24\bin\javac.exe" --release 21 -Xlint:all,-serial -Werror ...
```

---

## 2. Directory & Module Structure

### 2.1 Clean Repository File Tree
*(Excludes `.git/`, `build/`, and `.gradle/` cache outputs.)*

```text
d:\projects\Convert It\
├── .gitignore
├── Launch-Convert-It.bat                     # Double-clickable Windows launcher invoking run-convert-it.ps1
├── LICENSE                                   # Apache License 2.0
├── NOTICE                                    # Attribution & third-party license notice
├── README.md                                 # Project overview, module table, and specification index
├── build.gradle.kts                          # Root Gradle Kotlin DSL config + verifyForbiddenApis task
├── gradle.properties                         # JVM args, group/version coordinates (org.convertit:1.0.0)
├── run-convert-it.ps1                        # Active 13-module JPMS compiler, GUI launcher & 6-gate runner
├── settings.gradle.kts                       # Declares all 13 Gradle subprojects
├── .vscode/
│   ├── extensions.json                       # Recommended VS Code Java/Gradle extensions
│   ├── launch.json                           # Debug configs for Desktop Workbench & Release Suite
│   ├── settings.json                         # UTF-8, LF, auto null-analysis, format-on-save
│   └── tasks.json                            # Build/Test tasks wired to run-convert-it.ps1
├── gradle/
│   └── libs.versions.toml                    # Version catalog (JavaFX 21, AtlantaFX, PDFBox 3, POI 5, etc.)
├── docs/                                     # Complete 15-document authoritative spec & KT suite
│   ├── 00-Requirements-Traceability-Matrix.md
│   ├── 01-Project-Audit-Report.md
│   ├── 02-Master-Software-Requirements-Specification.md
│   ├── 03-Complete-System-Architecture.md
│   ├── 04-Core-API-and-Module-SDK-Specification.md
│   ├── 05-Installer-and-Module-Management-Specification.md
│   ├── 06-Module-Dependency-and-Compatibility-Matrix.md
│   ├── 07-Storage-and-Configuration-Architecture.md
│   ├── 08-Security-and-Privacy-Architecture.md
│   ├── 09-Windows-Compatibility-and-Integration-Specification.md
│   ├── 10-Testing-QA-and-Release-Strategy.md
│   ├── 11-Antigravity-Agent-Instructions.md
│   ├── 12-Implementation-Roadmap.md
│   ├── 13-Final-Consistency-Audit-and-Readiness-Report.md
│   └── 14-Gemini-AI-Agent-Knowledge-Transfer.md
├── sdk/
│   ├── convertit-sdk-api/                    # [JPMS: org.convertit.sdk.api] Public Module SPI & Contracts
│   │   ├── build.gradle.kts
│   │   └── src/{main,test}/java/org/convertit/sdk/api/
│   │       ├── ConvertItModuleProvider.java, ModuleContext.java, ModuleInitializationException.java
│   │       ├── execution/                    # ExecutionContext, ValidationContext, ProgressTracker, Exceptions
│   │       ├── format/                       # FormatDescriptor, MagicSignature, SupportLevel
│   │       ├── io/                           # InputSource, StagedArtifact, StagingOutputSink
│   │       ├── manifest/                     # ModuleManifest, ExecutionMode, InstallationProfile, InstallOrigin, ModuleCapabilities, ReleaseChannel
│   │       ├── operation/                    # OperationHandler, OperationDescriptor, FormatSupportEntry, InputMultiplicity
│   │       ├── options/                      # Sealed OptionDescriptor<T> + 6 option types, OptionValues, OptionVisibility
│   │       ├── result/                       # Sealed OperationResult, ValidationReport, ItemDiagnostic, ErrorCategory
│   │       └── security/                     # TransientSecret, SecurityGuardrailException
│   └── convertit-module-sdk-test/            # [JPMS: org.convertit.sdk.test] Automated Module Contract Harness
│       ├── build.gradle.kts
│       └── src/main/java/org/convertit/sdk/test/harness/ModuleContractTestHarness.java
├── core/
│   ├── convertit-core-security/              # [JPMS: org.convertit.core.security] Ed25519 Signing & Revocation
│   │   ├── build.gradle.kts
│   │   └── src/main/java/org/convertit/core/security/signing/
│   │       ├── Ed25519PackageVerifier.java
│   │       └── RevocationList.java
│   ├── convertit-core-services/              # [JPMS: org.convertit.core.services] Orchestration, VFS, Storage, Guardrails
│   │   ├── build.gradle.kts
│   │   └── src/{main,test}/java/org/convertit/core/services/
│   │       ├── detection/FormatDetectionService.java
│   │       ├── orchestrator/{AdaptiveResourceGovernor,JobOrchestratorService}.java
│   │       ├── security/TransientCredentialService.java
│   │       ├── storage/{StorageLocationsConfig,ZeroHistoryConfigurationService}.java
│   │       └── vfs/{DecompressionBombPolicy,GuardedStagingOutputSink,ReadOnlyFileInputSource,StagingAndScratchService}.java
│   └── convertit-worker-host/                # [JPMS: org.convertit.core.worker] Dual-Mode Isolation & CIT1 IPC
│       ├── build.gradle.kts
│       └── src/{main,test}/java/org/convertit/core/worker/
│           ├── ipc/Cit1IpcProtocol.java
│           ├── registry/{LazyModuleLifecycleRegistry,ModuleLifecycleState}.java
│           └── sandbox/IsolatedWorkerSupervisor.java
├── packaging/
│   ├── convertit-packaging-resolver/         # [JPMS: org.convertit.packaging.resolver] DAG, Disk Gate, Transactions, Manager
│   │   ├── build.gradle.kts
│   │   └── src/main/java/org/convertit/packaging/resolver/
│   │       ├── dag/ModuleDependencyResolver.java
│   │       ├── disk/DiskSpaceAndCacheCalculator.java
│   │       ├── manager/InAppModuleManagerService.java
│   │       └── transaction/AtomicPackageTransactionEngine.java
│   └── convertit-installer-bootstrapper/     # [JPMS: org.convertit.packaging.installer] 4-Profile Installer, Explorer, Uninstaller
│       ├── build.gradle.kts
│       └── src/{main,test}/java/org/convertit/packaging/installer/
│           ├── bootstrapper/{FourProfileInstallerBootstrapper,OfficialCatalogueSeeder}.java
│           ├── explorer/WindowsExplorerIntegrationService.java
│           └── uninstall/CleanUninstallerService.java
├── modules/
│   ├── convertit-modules-basic/              # [JPMS: org.convertit.modules.basic] 4 Basic Engines + 6 BASIC Modules
│   │   └── src/{main,test}/java/org/convertit/modules/basic/
│   │       ├── engines/BasicSharedEngines.java
│   │       ├── archive/ArchiveExtractorModuleProvider.java
│   │       ├── crypto/CryptoHashModuleProvider.java
│   │       ├── data/DataTabularModuleProvider.java
│   │       ├── office/{OfficeSheetModuleProvider,OfficeWordModuleProvider}.java
│   │       └── pdf/PdfCoreModuleProvider.java
│   ├── convertit-modules-pro/                # [JPMS: org.convertit.modules.pro] 3 Pro Engines + 10 PRO Modules
│   │   └── src/{main,test}/java/org/convertit/modules/pro/
│   │       ├── engines/ProSharedEngines.java
│   │       ├── analysis/{CryptoVault,DiffDuplicate,SearchMetadata,WorkflowEngine}ModuleProvider.java
│   │       ├── media/{ImageCore,MediaConverter}ModuleProvider.java
│   │       ├── office/{DataStructured,OfficePresentEbook}ModuleProvider.java
│   │       └── pdf/{OcrTesseract,PdfSecurity}ModuleProvider.java
│   ├── convertit-modules-master-dev/         # [JPMS: org.convertit.modules.master.dev] Static Engine + 4 MASTER Part 1 Modules
│   │   └── src/{main,test}/java/org/convertit/modules/master/dev/
│   │       ├── engines/StaticInspectionEngines.java
│   │       ├── support/{AbstractReportModuleProvider,ReportOperationHandler}.java
│   │       ├── binary/BinaryInspectModuleProvider.java
│   │       ├── database/DatabaseInspectModuleProvider.java
│   │       ├── devtools/DevUtilitiesModuleProvider.java
│   │       └── diskimage/DiskImageModuleProvider.java
│   └── convertit-modules-master-specialist/  # [JPMS: org.convertit.modules.master.specialist] 4 MASTER Part 2 + 2 Opt-In BETA Modules
│       └── src/{main,test}/java/org/convertit/modules/master/specialist/
│           ├── beta/OptInBetaModules.java
│           ├── cad/Cad3dModuleProvider.java
│           ├── gis/GisGeospatialModuleProvider.java
│           ├── recovery/RecoveryCarverModuleProvider.java
│           └── scientific/ScientificSpecialistModuleProvider.java
├── ui/
│   └── convertit-ui-shell/                   # [JPMS: org.convertit.ui.shell] Desktop Workbench & Shell Controllers
│       ├── build.gradle.kts
│       └── src/{main,test}/java/org/convertit/ui/shell/
│           ├── ConvertItShellLauncher.java
│           ├── catalogue/{CatalogueOperationItem,ModuleAvailabilityStatus,OperationCatalogueService}.java
│           ├── diagnostics/SanitizedDiagnosticsExporter.java
│           ├── help/ContextualOfflineHelpService.java
│           ├── options/DeclarativeOptionFormModel.java
│           ├── pipeline/{EightStagePipelineController,OutputCollisionChoice,PipelineStage,StagedPreviewSummary}.java
│           ├── theme/{AppTheme,ThemeAndAccessibilityManager}.java
│           └── window/{ConvertItDesktopWorkbenchFrame,MultiWindowWorkspaceManager}.java
└── tests/
    └── convertit-release-verification/       # [JPMS: org.convertit.tests.release] Master 6-Gate Release Suite
        ├── build.gradle.kts
        └── src/main/java/org/convertit/tests/release/ReleaseV1VerificationSuite.java
```

### 2.2 Module Layer Responsibilities
1. **`sdk/` (Layer 4 — Public Contracts & Test Harness):** Defines zero-dependency immutable records, sealed hierarchies, SPI interfaces (`ConvertItModuleProvider`, `OperationHandler`), zeroizable `TransientSecret`, and the 7-point `ModuleContractTestHarness`.
2. **`core/` (Layer 2 & 3 — Orchestration, Security & Isolation):** Implements Virtual-Thread job execution (`JobOrchestratorService`), adaptive memory/disk governance (`AdaptiveResourceGovernor`), read-only VFS + guarded staging (`GuardedStagingOutputSink`, `StagingAndScratchService`), magic-byte detection (`FormatDetectionService`), zero-history config (`ZeroHistoryConfigurationService`), Ed25519 `.citmod` verification (`Ed25519PackageVerifier`), lazy lifecycle state machine (`LazyModuleLifecycleRegistry`), and `CIT1` binary IPC worker supervision (`IsolatedWorkerSupervisor`).
3. **`packaging/` (Installer & Dependency Governance):** Shared DAG resolver (`ModuleDependencyResolver`), per-volume disk-space gate (`DiskSpaceAndCacheCalculator`), crash-recoverable journaled transaction engine (`AtomicPackageTransactionEngine`), post-install manager (`InAppModuleManagerService`), 34-package catalogue seeder (`OfficialCatalogueSeeder`), 4-profile installer (`FourProfileInstallerBootstrapper`), Explorer CLI/registry service (`WindowsExplorerIntegrationService`), and user-data-preserving uninstaller (`CleanUninstallerService`).
4. **`modules/` (Layer 5 — Shared Engines & 26 Domain Modules):** Implements 8 shared engine contracts and 26 domain module providers grouped by installation profile tier (`BASIC`, `PRO`, `MASTER`, opt-in `BETA`).
5. **`ui/` (Layer 1 — Presentation Shell):** Coordinates multi-window workspaces, searchable operation catalogue, canonical 8-stage workflow controller, declarative option form state, theme/accessibility manager, offline help, sanitized diagnostics, and the interactive `ConvertItDesktopWorkbenchFrame` Swing Fluent desktop app.
6. **`tests/` (Release Gate Verification):** Executes all 6 CI/CD release gates end-to-end (`ReleaseV1VerificationSuite`).

---

## 3. Database Schema & Models

> **Important Architectural Clarification:** Convert It does **not** use a relational database server, ORM, SQL migrations, or multi-user authentication tables (there are **no** `users`, `roles`, `doctors`, `patients`, `appointments`, or `patient_queues` tables in this workspace). By design (`REQ-PRV-001`, `REQ-PRV-002`, `REQ-PRV-008`), the application is **100% offline, single-user local desktop software with a strict Zero-History Storage Mandate**.
>
> Below are the **actual persistent storage schemas, file formats, cryptographic package layouts, and core immutable domain models** defined and enforced in the codebase.

### 3.1 Local Filesystem Storage Layout (`StorageLocationsConfig` & `ZeroHistoryConfigurationService`)
Managed under `%APPDATA%\ConvertIt` (roaming config) and `%LOCALAPPDATA%\ConvertIt` (local data & scratch):

```text
<configRootPath>  (default: %APPDATA%\ConvertIt)
├── storage-locations.json            # Relocation pointer (schemaVersion, configRoot, relocated)
├── settings.json                     # Global UI/resource prefs (NEVER stores MRU, file paths, or passwords)
├── backups/settings.v1.bak           # Pre-write atomic backup of settings.json
├── module-settings/<moduleId>.json   # Per-module default option overrides (zero paths/secrets)
└── workflows/<workflowId>.citflow    # Reusable DAG templates (nodes + abstract options only; zero paths)

<dataRootPath>    (default: %LOCALAPPDATA%\ConvertIt)
├── state/install-transaction.journal # Active crash-recovery journal during package install/upgrade
├── modules/<moduleId>/               # Active unpacked installed domain modules
├── engines/<engineId>/               # Deduplicated shared processing engines
├── cache/packages/                   # Ed25519-verified .citmod local package cache
├── .staging-<txId>/                  # Ephemeral transaction staging (deleted on commit/rollback)
└── .rollback-<txId>/                 # Prior module version backup (restored on crash/rollback)

<scratchRootPath> (default: %LOCALAPPDATA%\ConvertIt\Scratch or %TEMP%\ConvertItScratch in GUI)
└── session-<id>/
    ├── job-<uuid>/
    │   ├── staged/                   # Guarded staged output artifacts awaiting Stage 7 Preview / Stage 8 Commit
    │   └── tmp/                      # Spillover disk scratch files (> 64 MB threshold; DELETE_ON_CLOSE)
    └── ipc/w-<uuid>.sock             # User-ACL AF_UNIX worker socket (deleted on worker teardown)
```

### 3.2 Zero-History Enforcement & Persisted JSON Schemas

Every persisted JSON payload (`settings.json`, `module-settings/*.json`, `workflows/*.citflow`) is mechanically gated before disk write via atomic temp-file + `StandardCopyOption.ATOMIC_MOVE`:

```java
// core/convertit-core-services/.../storage/ZeroHistoryConfigurationService.java
private static final Pattern FORBIDDEN_PATH_OR_HISTORY_KEY = Pattern.compile(
        "(?i)(\"recentFiles\"|\"operationHistory\"|\"lastInputPath\"|\"lastOutputPath\"|\"mruList\""
                + "|\"password\"|\"pdfPassword\"|\"archivePassword\"|[a-z]:\\\\\\\\|\\\\\\\\[a-z0-9_.-]+\\\\\\\\|file:///)"
);
```

- **`module-settings/<moduleId>.json` schema:**
  ```json
  {
    "schemaVersion": 1,
    "moduleId": "org.convertit.mod.pdf.core",
    "options": {
      "preserveBookmarks": true
    }
  }
  ```
- **`storage-locations.json` pointer schema:**
  ```json
  {
    "schemaVersion": 1,
    "configRoot": "ConvertIt",
    "relocated": true
  }
  ```
- **`state/install-transaction.journal` format (`AtomicPackageTransactionEngine`):** Key-value text journal recording `txId`, `moduleId`, and `TransactionPhase` (`TX_PREPARE` → `TX_FETCH_VERIFY` → `TX_STAGE_UNPACK` → `TX_BACKUP_PRIOR` → `TX_ATOMIC_COMMIT` → `TX_COMMITTED` | `TX_ROLLED_BACK`).

### 3.3 Signed `.citmod` Package Archive Schema (`Ed25519PackageVerifier`)
Every official installable module or shared engine is a deterministic ZIP archive containing:
- `META-INF/module-manifest.json` — Canonical manifest matching `ModuleManifest`
- `META-INF/contents.sha256` — Sorted `<sha256-hex> *<relative-entry-path>\n` lines for 100% of payload entries
- `META-INF/module.sig` — `keyId=<signingKeyId>\nsignature=<base64-ed25519-sig>\n` signed over `keyId + "\n" + manifestJson + "\n" + contentsSha256Text`
- Payload entries (e.g., `lib/<module>.jar`, `docs/help-en.md`)

### 3.4 Core Immutable Domain Records & Sealed Models (`org.convertit.sdk.api`)

#### `ModuleManifest` (Enforces naming, SemVer, architecture, channel, and isolation invariants in compact constructor)
```java
// sdk/convertit-sdk-api/.../manifest/ModuleManifest.java
public record ModuleManifest(
        String moduleId,                              // ^org\.convertit\.(mod|engine)\.[a-z0-9]+(\.[a-z0-9]+)*$
        ModuleKind kind,                              // DOMAIN_MODULE | SHARED_ENGINE
        String displayName,
        String description,
        String version,                               // SemVer 2.0
        ReleaseChannel channel,                       // STABLE | BETA | DEV_PREVIEW
        String license,
        String vendor,
        String coreApiVersionRange,                   // e.g. "[1.0.0, 2.0.0)"
        Set<String> supportedArchitectures,           // "win-x64", "win-arm64" ("win-x86" throws IllegalArgumentException)
        Set<InstallationProfile> profiles,            // BASIC | PRO | MASTER | CUSTOMIZED (non-STABLE rejected from default profiles)
        ExecutionMode executionMode,                  // IN_PROCESS_JVM | ISOLATED_PROCESS
        String entryPointClass,
        List<DependencyRef> requiredEngines,
        List<DependencyRef> requiredModules,
        List<DependencyRef> optionalModules,
        Set<String> conflictingModules,
        ModuleCapabilities capabilities,              // native/helper capability requires ExecutionMode.ISOLATED_PROCESS
        long installSizeBytes
) {}
```

#### `OperationDescriptor` & `FormatSupportEntry`
```java
// sdk/convertit-sdk-api/.../operation/OperationDescriptor.java
public record OperationDescriptor(
        String operationId,                           // ^op\.[a-z0-9]+(\.[a-z0-9_]+)+$
        String moduleId,                              // ^org\.convertit\.mod\.[a-z0-9]+(\.[a-z0-9]+)*$
        String title,
        String shortSummary,
        String categoryId,
        String subcategoryId,
        List<String> searchKeywords,
        InputMultiplicity multiplicity,               // SINGLE_FILE | MULTI_FILE_BATCH | MULTI_FILE_AGGREGATE | FOLDER_RECURSIVE
        boolean supportsStreaming,
        boolean supportsPauseResume,
        boolean requiresConfirmation,                 // true for irreversible redaction (REQ-SAF-004)
        List<FormatSupportEntry> supportedFormats,    // (inputFormatId, outputFormatId, SupportLevel, limitationNote)
        List<OptionDescriptor<?>> options
) {}
```
**6-Tier `SupportLevel` Enum:** `FULL`, `LIMITED`, `READ_ONLY`, `PARTIAL_RECOVERY`, `EXPERIMENTAL`, `UNSUPPORTED`.

#### Sealed Declarative Option Schema (`OptionDescriptor<T>`)
```java
public sealed interface OptionDescriptor<T>
        permits BooleanOption, IntRangeOption, DoubleRangeOption,
                EnumChoiceOption, StringPatternOption, TransientPasswordOption {
    String key();
    String label();
    String helpText();
    T defaultValue();
    OptionVisibility visibility();           // ESSENTIAL | ADVANCED
    Optional<String> enabledWhenExpression();
}
```

#### Sealed Operation Result Hierarchy (`OperationResult`)
```java
public sealed interface OperationResult
        permits OperationResult.Success, OperationResult.PartialSuccess, OperationResult.Failure {
    record Success(int processedItemCount, long totalBytesProduced, Duration elapsed, Map<String, String> summaryMetrics) implements OperationResult {}
    record PartialSuccess(int succeededItemCount, int failedOrSkippedItemCount, long totalBytesProduced, Duration elapsed, List<ItemDiagnostic> itemDiagnostics, Map<String, String> summaryMetrics) implements OperationResult {}
    record Failure(ErrorCategory primaryCategory, String errorCode, String userMessage, String remediationHint, List<ItemDiagnostic> details) implements OperationResult {}
}
```

#### Installed Module & Policy Records
- `InAppModuleManagerService.InstalledModuleEntry(moduleId, version, channel, installOrigin, enabled)` where `InstallOrigin` is `PROFILE_AUTOMATIC | USER_MANUAL | DEPENDENCY_AUTOMATIC`.
- `DecompressionBombPolicy(maxExpansionRatio=100, maxSingleArtifactBytes=10GB, maxTotalJobBytes=50GB, maxArtifactsPerJob=100_000, inMemoryScratchCutoffBytes=64MB)`.
- `RevocationList(sequenceNumber, revokedKeyIds, revokedModuleVersions)` — rejects replay downgrades (`sequenceNumber < active`).
- **Read-Only External SQLite Inspection (`StaticInspectionEngines`):** Parses the 100-byte binary SQLite header (`"SQLite format 3\0"`, page size, format versions, encoding, page count, freelist count, user_version) and scans `sqlite_schema` text statically via `SeekableByteChannel` without opening a writable database connection or executing SQL/triggers.

---

## 4. API Endpoints & Backend Logic

> **Important Architectural Clarification:** Because Convert It enforces an air-gapped offline execution invariant (`REQ-PRV-001` + `build.gradle.kts` `verifyForbiddenApis` + Gate 1 banning `java.net.http.HttpClient` and `java.net.Socket` in SDK/modules), there are **zero HTTP/REST routes** and **zero user/Admin/Doctor/Patient authentication or appointment/queue endpoints**.
>
> Instead, Convert It exposes:
> 1. The **Public Java 21 Module SPI** (`ConvertItModuleProvider` / `OperationHandler`)
> 2. **30 Live Executable Operations** (`op.*`) registered across 26 domain modules (plus 3 legacy seeded catalogue descriptors)
> 3. The **`CIT1` Length-Prefixed Binary IPC Wire Protocol** over Windows `AF_UNIX` domain sockets
> 4. **Core Backend Services** (cryptographic trust, transient secrets, virtual-thread job scheduling, DAG conflict resolution, atomic transactions, and VFS guardrails).

### 4.1 Complete Registry of Live Module Operations (30 Executable Handlers Across 26 Modules)

| Profile / Tier | Module ID | Execution Mode | Operation ID (`op.*`) | Title / Capability |
| :--- | :--- | :--- | :--- | :--- |
| **BASIC** | `org.convertit.mod.pdf.core` | `IN_PROCESS_JVM` | `op.pdf.merge` | Merge & Watermark PDF Documents |
| **BASIC** | `org.convertit.mod.pdf.core` | `IN_PROCESS_JVM` | `op.pdf.split` | Split PDF into Individual Pages |
| **BASIC** | `org.convertit.mod.pdf.core` | `IN_PROCESS_JVM` | `op.pdf.to_markdown` | Convert PDF to AI-Ready Markdown / Text / HTML |
| **BASIC** | `org.convertit.mod.office.word` | `IN_PROCESS_JVM` | `op.office.word_convert` | Convert Word (`DOCX`/`ODT`/`RTF`) to PDF / Markdown / HTML / TXT |
| **BASIC** | `org.convertit.mod.office.sheet` | `IN_PROCESS_JVM` | `op.office.sheet_convert` | Convert Spreadsheet (`XLSX`/`ODS`) to JSON / Markdown / CSV |
| **BASIC** | `org.convertit.mod.archive.extractor` | `ISOLATED_PROCESS` | `op.archive.extract` | Extract Archive (`ZIP`/`7Z`/`TAR`/`GZ`/`ZSTD`/`RAR`) |
| **BASIC** | `org.convertit.mod.archive.extractor` | `ISOLATED_PROCESS` | `op.archive.create_zip` | Create ZIP Archive |
| **BASIC** | `org.convertit.mod.data.tabular` | `IN_PROCESS_JVM` | `op.data.tabular_transform` | Transform Tabular Data (`CSV`/`TSV` ↔ `JSON`/`JSONL`/Markdown) |
| **BASIC** | `org.convertit.mod.crypto.hash` | `IN_PROCESS_JVM` | `op.crypto.hash_manifest` | Generate Cryptographic Checksums (`SHA-256`/`SHA-512`/`SHA3-256`/`CRC32`) |
| **PRO** | `org.convertit.mod.pdf.security` | `IN_PROCESS_JVM` | `op.pdf.true_redact_sanitize` | True PDF Content Redaction & XMP/JS Sanitizer *(requires confirmation)* |
| **PRO** | `org.convertit.mod.ocr.tesseract` | `ISOLATED_PROCESS` | `op.ocr.recognize_text` | Offline Classical OCR (Scanned Image/PDF to Markdown / Text) |
| **PRO** | `org.convertit.mod.office.present.ebook` | `IN_PROCESS_JVM` | `op.office.present_ebook_to_markdown` | Extract Presentation (`PPTX`/`ODP`) & eBook (`EPUB`) to Markdown |
| **PRO** | `org.convertit.mod.data.structured` | `IN_PROCESS_JVM` | `op.data.ai_ready_corpus_export` | Generate Deterministic AI-Ready Corpus (`JSONL`/Markdown/`YAML`/`XML`) |
| **PRO** | `org.convertit.mod.image.core` | `IN_PROCESS_JVM` | `op.image.convert_sanitize` | Batch Convert, Resize & Strip EXIF Metadata (`PNG`/`JPEG`/`BMP`/`GIF`/`SVG`) |
| **PRO** | `org.convertit.mod.media.converter` | `ISOLATED_PROCESS` | `op.media.remux_extract` | Remux Audio/Video Container & Extract Audio or Subtitles (`MP4`/`MKV`/`FLAC`/`WAV`/`SRT`) |
| **PRO** | `org.convertit.mod.diff.duplicate` | `IN_PROCESS_JVM` | `op.analysis.diff_and_duplicates` | Compare Files & Detect Exact Cryptographic Duplicates |
| **PRO** | `org.convertit.mod.crypto.vault` | `IN_PROCESS_JVM` | `op.crypto.vault_encrypt` | Encrypt File with Authenticated `AES-256-GCM` (`.citvault`) |
| **PRO** | `org.convertit.mod.search.metadata` | `IN_PROCESS_JVM` | `op.analysis.ephemeral_search_metadata` | Ephemeral Session Content Search & Metadata Analyzer |
| **PRO** | `org.convertit.mod.workflow.engine` | `IN_PROCESS_JVM` | `op.workflow.validate_and_export_template` | Validate & Sanitize Visual Workflow Template (`.citflow`) |
| **MASTER** | `org.convertit.mod.binary.inspect` | `ISOLATED_PROCESS` | `op.binary.inspect_static` | Inspect Executable (`PE`/`ELF`/Java `.class`) — Static Read-Only |
| **MASTER** | `org.convertit.mod.binary.inspect` | `ISOLATED_PROCESS` | `op.binary.hex_view` | Hex View (Seekable, 50 GB+ Large-File Safe) |
| **MASTER** | `org.convertit.mod.db.inspect` | `ISOLATED_PROCESS` | `op.db.inspect_sqlite` | Inspect SQLite Database (Read-Only Header & Schema) |
| **MASTER** | `org.convertit.mod.dev.utilities` | `IN_PROCESS_JVM` | `op.dev.text_codec_inspect` | Developer Text Tools (JWT Decode / Base64 / Hex) |
| **MASTER** | `org.convertit.mod.archive.diskimage` | `ISOLATED_PROCESS` | `op.archive.inspect_disk_image` | Inspect Disk Image (`ISO`/`CAB`/`WIM`/`VHD`) |
| **MASTER** | `org.convertit.mod.cad.3d` | `ISOLATED_PROCESS` | `op.cad.mesh_and_dxf_convert` | Inspect & Convert 3D Mesh (`STL` ↔ `OBJ`) and 2D `DXF` Entities |
| **MASTER** | `org.convertit.mod.gis.geospatial` | `IN_PROCESS_JVM` | `op.gis.convert_features` | Convert Geospatial Features (`GeoJSON` ↔ `KML`/`GPX`/`WKT CSV`) |
| **MASTER** | `org.convertit.mod.sci.specialist` | `ISOLATED_PROCESS` | `op.sci.dicom_anonymize_and_inspect` | `DICOM` Medical Tag Inspector & Patient PHI Anonymizer (`PS3.15`) |
| **MASTER** | `org.convertit.mod.recovery.carver` | `ISOLATED_PROCESS` | `op.recovery.carve_and_salvage` | Salvage & Carve Streams from Damaged Containers (`PDF`/`ZIP`/Text) |
| **BETA** *(opt-in)* | `org.convertit.mod.image.raw.heic` | `ISOLATED_PROCESS` | `op.image.raw_heic_inspect` | Inspect Camera RAW / HEIC / AVIF Headers *(Beta)* |
| **BETA** *(opt-in)* | `org.convertit.mod.office.legacy.ole` | `ISOLATED_PROCESS` | `op.office.legacy_ole_extract` | Extract Text from Legacy OLE2 Office Binaries (`.doc`/`.xls`/`.ppt`) *(Beta)* |

*(Note: 8 Shared Processing Engines also exist in the official catalogue: `engine.pdf`, `engine.office`, `engine.crypto`, `engine.archive.native`, `engine.image`, `engine.media.native`, `engine.ocr.native`, `engine.sqlite`.)*

### 4.2 `CIT1` Binary IPC Wire Protocol (`Cit1IpcProtocol` & `IsolatedWorkerSupervisor`)
Used for isolated OS worker processes over user-ACL Windows `AF_UNIX` domain sockets (with automatic `PipedInputStream`/`PipedOutputStream` fallback inside OS sandboxes that restrict sockets):

```text
Wire Frame Format (4 MB max payload ceiling):
[ 4 bytes: Magic 0x43495431 ("CIT1") ] [ 1 byte: FrameType ] [ 4 bytes: Big-Endian PayloadLen ] [ PayloadLen bytes ]
```
- **Frame Types:** `0x01 INIT_HANDSHAKE` (256-bit hex nonce verified in constant time via `MessageDigest.isEqual`), `0x02 EXECUTE_JOB`, `0x03 PROGRESS_EVENT`, `0x04 PAUSE_SIGNAL`, `0x05 RESUME_SIGNAL`, `0x06 CANCEL_SIGNAL`, `0x07 HEARTBEAT_PING`, `0x08 HEARTBEAT_PONG`, `0x09 JOB_RESULT`.
- **Fault Containment:** Any worker crash or protocol violation destroys the worker process tree and returns `OperationResult.Failure` with `ErrorCategory.WORKER_PROCESS_FAULT` or `SECURITY_GUARDRAIL_TRIPPED` without crashing the UI shell.

### 4.3 Core Backend Business Logic

#### A. Cryptographic Authenticity & Transient Credential Handling
- **4-Stage Package Verification (`Ed25519PackageVerifier`):** (1) Checks `RevocationList` for revoked key IDs or `moduleId@version`; (2) Reads `META-INF/module-manifest.json`, `contents.sha256`, `module.sig`; (3) Verifies RFC 8032 Ed25519 signature over canonical bundle against pinned public key(s); (4) Recomputes live SHA-256 of every archive entry and enforces exact 1:1 parity (zero missing/extra/tampered entries).
- **Zeroizable Passwords (`TransientSecret` & `TransientCredentialService`):**
  ```java
  public TransientSecret(char[] source) {
      this.secretChars = Arrays.copyOf(source, source.length);
      Arrays.fill(source, '\0'); // immediately wipes caller buffer
      this.destroyed = false;
  }
  @Override public void close() {
      Arrays.fill(secretChars, '\0');
      destroyed = true;
  }
  ```
  `JobOrchestratorService` wipes all job-scoped `TransientSecret` buffers inside its `finally` block on completion, failure, or cancellation.

#### B. Virtual-Thread Job Scheduling, Pause/Resume & Cancellation (`JobOrchestratorService` & `AdaptiveResourceGovernor`)
- **Concurrency & Heap Governance:** `AdaptiveResourceGovernor.withDefaults()` caps concurrent heavy jobs to `Math.max(2, Math.min(4, cores / 2))` via a fair `Semaphore` and dynamically halves its 64 MB in-memory cutoff (down to 4 MB floor) if free JVM heap drops below 30%.
- **Job Lifecycle States:** `CREATED` → `VALIDATING` → `RUNNING` ↔ `PAUSED` → `STAGED_READY` | `CANCELLED` | `FAILED`.
- **Execution:** Submitted onto `Executors.newVirtualThreadPerTaskExecutor()`. Inside processing loops, handlers call `context.progress().checkCancelledAndPausePoint()` for `<= 500 ms` cancellation and clean pause/resume. Failed/cancelled jobs automatically delete their `job-<uuid>` staging directory.

#### C. Module Dependency DAG Resolution, Conflict Detection & Profile Switching (`ModuleDependencyResolver` & `InAppModuleManagerService`)
- **Preset Profile Channel Guard (`REQ-INS-002`):** `resolveForPresetProfile(BASIC|PRO|MASTER, arch)` ONLY selects `ReleaseChannel.STABLE` modules matching `hostArchitecture` (`win-x64` or `win-arm64`). `BETA` and `DEV_PREVIEW` require explicit `allowNonStableChannels = true`.
- **Transitive Closure & Shared Engine Deduplication:** BFS expands `requiredModules` and `requiredEngines`, deduplicates shared engines so each is installed once, tags auto-dependencies as `InstallOrigin.DEPENDENCY_AUTOMATIC`, surfaces `optionalModules` without auto-selecting them, and blocks installation on any mutual `conflictingModules` violation.
- **Safe Profile Downgrades & Reverse-Dependency Blocking:** Switching `MASTER → PRO/BASIC` preserves all `InstallOrigin.USER_MANUAL` modules. Uninstalling any module/engine is blocked if active dependents remain.
- **Transactional Rollback (`AtomicPackageTransactionEngine`):** Executes `TX_PREPARE → TX_FETCH_VERIFY → TX_STAGE_UNPACK → TX_BACKUP_PRIOR → TX_ATOMIC_COMMIT` and inspects `state/install-transaction.journal` on startup to automatically restore `.rollback-<txId>` and purge `.staging-<txId>` after crashes.

#### D. VFS Guardrails & Format Detection (`GuardedStagingOutputSink` & `FormatDetectionService`)
- **Zip-Slip & Windows Safety:** Rejects `..`, leading `/` or `\`, colons (drive letters & NTFS ADS), null bytes, symlinks, and Windows reserved device names (`CON`, `PRN`, `AUX`, `NUL`, `COM1–9`, `LPT1–9`).
- **Decompression Bomb Enforcement:** Real-time byte & entry-count monitoring against `DecompressionBombPolicy` (`100:1` ratio, 10 GB single file, 50 GB job total, 100,000 entries).
- **Magic-Byte Detection:** `FormatDetectionService` reads up to 64 header bytes strictly `StandardOpenOption.READ`, checks registered `MagicSignature`s first, disambiguates ZIP containers (`docx`/`xlsx`/`pptx`/`odt`/`ods`/`odp`/`epub`/`jar`/`citmod`/`kmz`), and only falls back to extensions for plain-text formats.

---

## 5. Frontend Architecture & Key Views

Convert It uses a **two-process air-gapped desktop architecture**:
- **Java 21 Headless Backend (`ui/convertit-ui-shell`):** `ConvertItShellLauncher` (`--headless-bridge` / `--verify-launch`) + `HeadlessJsonBridge` (pure-JDK NDJSON RPC over `stdin`/`stdout`, zero `java.desktop`/Swing, zero network sockets). Supports `ping`, `get_profiles`, `set_profile`, `list_operations`, `run_job` (async virtual-thread execution streaming `progress`, `completed`, `failed`), `cancel_job`, `commit_output`, `discard_job`, and `shutdown`.
- **Plain PySide6 Desktop Frontend (`ui-python/`):**
  - `ui-python/bridge/java_bridge.py` — Spawns the headless Java backend via `subprocess.Popen` (`CREATE_NO_WINDOW` on Windows) and reads NDJSON on a `QThread`.
  - `ui-python/views/profile_setup_view.py` — First-run & Settings 4-profile selector (`BASIC`, `PRO`, `MASTER`, `CUSTOMIZED` with module checkboxes & optional Beta opt-in + Light/Dark theme switch).
  - `ui-python/views/home_view.py` — Plain Home Page with search bar, Profile button, responsive grid of tool cards (Title + 1-line summary), and `100% Offline · Zero History` footer.
  - `ui-python/views/workbench_view.py` — Focused single-tool Workbench with native drag-and-drop zone, dynamic options (`ESSENTIAL` visible, `ADVANCED` collapsed, masked zeroizable password fields, required confirmation checkbox), progress bar + Cancel, and immediate native Save As (`QFileDialog`) -> `commit_output` / `discard_job` (no preview pane, no history).
  - `ui-python/tests/test_e2e_bridge.py` — Automated End-to-End Python ↔ Java bridge test suite (`.\run-convert-it.ps1 --verify-e2e`).

---

## 6. Configuration & Environment Variables

Convert It requires **no API keys, cloud tokens, database credentials, or `.env` files**.

### 6.1 Environment Variables & JVM System Properties Observed in Codebase

| Name | Type | Location | Purpose |
| :--- | :--- | :--- | :--- |
| `CLASSPATH` | OS Env Var | [`run-convert-it.ps1`](run-convert-it.ps1#L3) | Explicitly cleared (`$env:CLASSPATH = ""`) before `javac` because stale host `CLASSPATH` entries trigger `-Werror` `[path]` failures. |
| `java.io.tmpdir` | JVM Property | [`ConvertItDesktopWorkbenchFrame.java`](ui/convertit-ui-shell/src/main/java/org/convertit/ui/shell/window/ConvertItDesktopWorkbenchFrame.java#L211) | Base path for interactive workbench scratch workspace (`<java.io.tmpdir>\ConvertItScratch`). |
| `awt.useSystemAAFontSettings`, `swing.aatext` | JVM Property | [`ConvertItDesktopWorkbenchFrame.java`](ui/convertit-ui-shell/src/main/java/org/convertit/ui/shell/window/ConvertItDesktopWorkbenchFrame.java#L191-L192) | Set to `"on"` / `"true"` on startup for crisp anti-aliased Fluent typography. |
| `java.version`, `os.name`, `os.arch` | JVM Property | [`SanitizedDiagnosticsExporter.java`](ui/convertit-ui-shell/src/main/java/org/convertit/ui/shell/diagnostics/SanitizedDiagnosticsExporter.java#L91-L93) | Included in manual sanitized diagnostic reports (no PII/paths). |
| `file.encoding` | JVM Arg | [`build.gradle.kts`](build.gradle.kts#L29), [`gradle.properties`](gradle.properties#L2), [`.vscode/launch.json`](.vscode/launch.json#L10) | Forced to `UTF-8` across compilation, tests, and runtime. |
| `-Xmx1024m` | JVM Arg | [`run-convert-it.ps1`](run-convert-it.ps1#L33), [`build.gradle.kts`](build.gradle.kts#L29) | Enforces the mandatory 1 GB heap ceiling (`NFR-PERF-02`), validated against 50 GB sparse streaming in Gate 4. |

### 6.2 Build & IDE Configuration Files
- [`gradle.properties`](gradle.properties): `org.gradle.jvmargs=-Xmx2048m -XX:+UseParallelGC -Dfile.encoding=UTF-8`, `org.gradle.parallel=true`, `org.gradle.caching=true`, `convertit.group=org.convertit`, `convertit.version=1.0.0`, `convertit.java.version=21`.
- [`.vscode/settings.json`](.vscode/settings.json): UTF-8, LF line endings, automatic Java null-analysis and build configuration updates.
- **Logical Windows Storage Roots (`StorageLocationsConfig`):** Designed to bind to `%APPDATA%\ConvertIt` (roaming config) and `%LOCALAPPDATA%\ConvertIt` (local data/cache/scratch), configurable via atomic relocation (`relocateDataRootAtomically`).

---

## 7. Current Limitations & TODOs

### 7.1 Explicit `TODO` / `FIXME` Comment Scan
- A full regex scan (`TODO|FIXME|HACK|XXX`) across all `.java`, `.kts`, `.ps1`, `.bat`, `.toml`, `.properties`, and `.json` files in the repository found **0 `TODO`/`FIXME`/`HACK`/`XXX` comments**.

### 7.2 Concrete Bugs, Discrepancies & Hardcoded Values Found in Source
1. **Hardcoded Absolute Repository Path in Gate Verification Suite:**
   - [`ReleaseV1VerificationSuite.java:99`](tests/convertit-release-verification/src/main/java/org/convertit/tests/release/ReleaseV1VerificationSuite.java#L99) hardcodes `Path projectRoot = Path.of("d:\\projects\\Convert It")`. Running the suite from any other checkout path or CI runner will fail Gate 1 until replaced with `Path.of("").toAbsolutePath().normalize()` or a CLI/system property override.
2. **Hardcoded JDK 24 Path & Stale Build Cache Check in Launcher:**
   - [`run-convert-it.ps1:6-7`](run-convert-it.ps1#L6-L7) hardcodes `C:\Program Files\Java\jdk-24\bin\javac.exe` and `java.exe` (necessary locally because default `PATH` has JDK 8).
   - [`run-convert-it.ps1:9`](run-convert-it.ps1#L9) skips recompilation whenever `build\runtime-modules\rel\...\ReleaseV1VerificationSuite.class` exists; editing `.java` files requires manually deleting `build\runtime-modules` until a `--rebuild` flag or timestamp check is added.
3. **3 Un-Overridden Legacy Impl-2 Seeded Catalogue Entries (33 Displayed vs. 30 Live Handlers):**
   - `ConvertItShellLauncher` invokes `OperationCatalogueService.seedDefaultCatalogueMetadata()` before `ConvertItDesktopWorkbenchFrame.registerAll26ModulesIntoCatalogue()` registers live handlers.
   - Two seeded IDs (`op.pdf.merge`, `op.archive.extract`) are overwritten by live handlers, but **three legacy IDs remain un-overridden** because the live modules use newer IDs:
     - `op.pdf.redact` *(seeded stub)* vs. `op.pdf.true_redact_sanitize` *(live)*
     - `op.office.docx_to_pdf` *(seeded stub)* vs. `op.office.word_convert` *(live)*
     - `op.sci.dicom_anonymize` *(seeded stub)* vs. `op.sci.dicom_anonymize_and_inspect` *(live)*
   - Result: `catalogueService().listAll().size()` reports **33 items**, of which **30** have live entries in `LIVE_HANDLERS_BY_ID`.
4. **Swing Scratch Directory Default:**
   - `ConvertItDesktopWorkbenchFrame.java:211` uses `System.getProperty("java.io.tmpdir")/ConvertItScratch` rather than reading `StorageLocationsConfig` (`%LOCALAPPDATA%\ConvertIt\Scratch`).

### 7.3 Architectural & Production Gaps (`v1.0.0` Pure-JDK Baseline vs. Production `v1.1+`)
1. **Lightweight Pure-JDK Baseline Engines vs. Real Third-Party Libraries:**
   - Because Gradle CLI and Maven Central downloads are not yet bootstrapped locally, `BasicSharedEngines`, `ProSharedEngines`, and `StaticInspectionEngines` implement self-contained pure-JDK baselines (e.g., regex/literal PDF text extraction & minimal PDF writer, lightweight XML/ZIP Office parsing, basic `ImageIO` raster conversion, container/header remux stubs, basic OCR/SQLite header inspection).
   - Production shipping requires bootstrapping Gradle Wrapper (`gradlew.bat`) and wiring the cataloged dependencies (`Apache PDFBox 3`, `Apache POI 5`, `Apache Commons Compress`, `BouncyCastle` Argon2id/BLAKE3/ChaCha20-Poly1305, `SQLite-JDBC`, `Jackson`) plus isolated native CLI adapters for **`7-Zip`**, **`FFmpeg`**, and **`Tesseract OCR`**.
2. **Win32 Job Objects & Real Child Worker Spawning (`IsolatedWorkerSupervisor`):**
   - `IsolatedWorkerSupervisor` enforces `CIT1` framing, 256-bit nonce handshake, `AF_UNIX` transport (with `PipedInputStream` fallback when Windows sandboxes block sockets), and `ProcessHandle` tree termination, but **does not yet bind real Java 21 FFM calls to `kernel32.dll`** (`CreateJobObjectW`, `SetInformationJobObject` with `JOB_OBJECT_LIMIT_KILL_ON_JOB_CLOSE`, `AssignProcessToJobObject`).
3. **UI Presentation Layer (`JavaFX 21 + AtlantaFX` Pending):**
   - Currently implemented in Swing (`ConvertItDesktopWorkbenchFrame`) due to absence of local JavaFX 21 SDK; planned migration (`UDP-001`) targets JavaFX 21 + AtlantaFX + Ikonli with virtualized PDF/table/50 GB Hex canvases and visual `.citflow` node editing.
4. **Native Windows Installer & Live Registry Integration:**
   - `FourProfileInstallerBootstrapper` and `WindowsExplorerIntegrationService` model installation plans and `HKCU\Software\Classes\...` key maps cleanly in Java, but do not yet execute real Windows Registry writes or compile a `jlink` + `jpackage` + WiX v4 `ConvertItSetup.exe` (`UDP-003`).
5. **Unresolved Technical Proposals (`UDP-001`–`UDP-006`):**
   - Documented in [`docs/00-Requirements-Traceability-Matrix.md`](docs/00-Requirements-Traceability-Matrix.md) and [`docs/13-Final-Consistency-Audit-and-Readiness-Report.md`](docs/13-Final-Consistency-Audit-and-Readiness-Report.md); adopted as working defaults in `v1.0.0` pending formal user sign-off before vendor/packaging lock-in.
