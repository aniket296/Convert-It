# Document 3: Complete System Architecture
**Project:** Convert It — Offline-First Windows Document Toolkit & Universal File Extractor  
**Document Version:** 1.0.0  
**Date:** 2026-11-28  
**Status:** Authoritative Architecture Specification  
**Related Documents:** [`00-Requirements-Traceability-Matrix.md`](00-Requirements-Traceability-Matrix.md), [`02-Master-Software-Requirements-Specification.md`](02-Master-Software-Requirements-Specification.md), [`04-Core-API-and-Module-SDK-Specification.md`](04-Core-API-and-Module-SDK-Specification.md), [`08-Security-and-Privacy-Architecture.md`](08-Security-and-Privacy-Architecture.md)

---

## 1. Purpose, Scope, and Architectural Principles

### 1.1 Purpose & Scope
This document defines the macro and micro system architecture for **Convert It**. It specifies the layered topology, core orchestration services, dual-mode module execution engine, shared processing engine architecture, strict separation between the Installer and Main Application, inter-process communication (IPC) boundaries, data flows, failure recovery, and deterministic application lifecycle.

### 1.2 Governing Architectural Principles
1. **Strict Separation of Installer vs. Main Application (Rule 7.F):** The Native Installer / Bootstrapper (`ConvertItSetup.exe`) handles initial deployment, system-level upgrades, and elevated privileges. The Main Application (`ConvertIt.exe`) executes at standard user privilege for daily document processing and delegates package installation/updates to the isolated Package Manager service.
2. **Centralized Core Responsibilities (Rule 7.B):** Modules never manage threads, raw file paths, output collisions, temporary directories, password persistence, or UI dialogs directly. All cross-cutting infrastructure is owned by the Core Host.
3. **ClassLoaders Are Not Security Sandboxes (Doc 8 Mandate):** In-process JPMS `ModuleLayer` isolation provides dependency decoupling for trusted pure-Java modules, while OS-level process isolation (Windows Job Objects + Restricted Tokens) enforces true containment for native binaries, JNI libraries, and high-risk format parsers.
4. **Stateless File Processing & Zero History (`REQ-PRV-008`):** The architecture has no persistent database table or log stream for processed user filenames, file hashes, or operation execution logs.
5. **Hybrid Memory & Streaming Architecture (Rule 7.C):** All data pipelines operate over bounded direct memory buffers or seekable file channels (`SeekableByteChannel`), spilling to encrypted/scoped temporary staging when payloads exceed the in-memory threshold.

---

## 2. High-Level Layered System Topology

Convert It is structured into five strictly decoupled architectural layers:

```mermaid
flowchart TB
    subgraph L1["Layer 1: Presentation & UI Shell (JavaFX 21+)"]
        UI_WM["Multi-Window Workspace Manager"]
        UI_CAT["Searchable Operation Catalogue & Filter Engine"]
        UI_PIPE["8-Stage Pipeline Controller (Select -> Configure -> Preview -> Save)"]
        UI_MOD["In-App Module Manager View"]
        UI_WFL["Visual Workflow DAG Designer"]
    end

    subgraph L2["Layer 2: Application Orchestration & Core Services (Java 21 Core)"]
        SVC_JOB["Job & DAG Scheduler (Virtual Threads + Bounded Pools)"]
        SVC_RES["Adaptive Resource Governor (Heap, Disk & CPU Guard)"]
        SVC_VFS["Safe File Access, Staging & Collision Service"]
        SVC_SEC["Transient Credential Vault (Zeroizable char[]/byte[])"]
        SVC_TMP["Scoped Ephemeral Scratch & Cleanup Service"]
        SVC_REG["Module, Format & Capability Registry"]
    end

    subgraph L3["Layer 3: Dual-Mode Module Execution Substrate"]
        SUB_INPROC["In-Process JPMS ModuleLayer Host (Trusted Pure-Java Modules)"]
        SUB_IPC["Isolated Worker Supervisor & IPC Host (AF_UNIX / Named Pipes)"]
    end

    subgraph L4["Layer 4: Shared Processing Engines & Domain Modules"]
        ENG_JAVA["In-Process Shared Engines (engine-pdf, engine-office, engine-crypto, engine-sqlite)"]
        MOD_JAVA["Pure-Java Domain Modules (mod-pdf-*, mod-office-*, mod-data-*, mod-diff)"]
        WORKER_PROC["Isolated OS Worker Processes (Windows Job Object Sandboxed)"]
        ENG_NAT["Native/Heavy Engines (engine-archive/7z, engine-media/ffmpeg, engine-image, engine-ocr)"]
    end

    subgraph L5["Layer 5: Windows OS & Ephemeral/Config Storage Substrate"]
        OS_FS["NTFS/ReFS Filesystem (Read-Only Source / Staged Output)"]
        OS_JOB["Windows Win32 Job Objects & Restricted Process Tokens"]
        OS_CFG["Sanitized Configuration, Verified Package Cache & .citflow Templates"]
    end

    L1 <-->|"Reactive EventBus & Immutable ViewModels"| L2
    L2 --> SUB_INPROC
    L2 --> SUB_IPC
    SUB_INPROC --> ENG_JAVA
    SUB_INPROC --> MOD_JAVA
    MOD_JAVA --> ENG_JAVA
    SUB_IPC <-->|"Length-Prefixed Binary IPC"| WORKER_PROC
    WORKER_PROC --> ENG_NAT
    L2 --> OS_FS
    L2 --> OS_CFG
    SUB_IPC --> OS_JOB
```

### 2.1 Layer Communication Rules
- **Unidirectional Dependency Rule:** Layer $N$ may only invoke public contracts of Layer $N+1$. Layer 4 (Modules and Shared Engines) has **zero compile-time or runtime visibility** into Layer 1 (JavaFX UI classes, stages, or controllers) and can only interact with Layer 2 through the `convertit.sdk.api` interfaces defined in Document 4.
- **UI Thread Isolation (`NFR-PERF-01`):** Every call from Layer 1 into Layer 2 returns immediately (either a synchronous read of cached registry metadata or an asynchronous `JobHandle` / `CompletableFuture`). No disk I/O or format parsing ever runs on the JavaFX Application Thread.

---

## 3. Core Services Architecture (Layer 2)

The Core Host (`convertit-core`) provides eight mandatory singleton services managed via constructor dependency injection:

| Service Name | Primary Responsibilities | Key Enforced Invariants |
| :--- | :--- | :--- |
| **1. `ModuleRegistryService`** | Discovers installed `.citmod` packages, verifies Ed25519 signatures via `PackageVerifier`, parses `module-manifest.json`, validates dependency DAGs, and registers `OperationDescriptor` and `FormatHandler` metadata. | Lazy classloading: manifests are indexed at startup ($\le 1.8\text{ s}$ cold start); actual JAR/process loading occurs only when an operation is selected. |
| **2. `JobOrchestratorService`** | Manages the lifecycle of single jobs, batch jobs, and multi-node workflow DAGs (`CREATED -> VALIDATING -> RUNNING -> PAUSED -> STAGED_PREVIEW -> COMMITTING -> COMPLETED / CANCELLED / FAILED`). | Enforces cooperative and preemptive cancellation within $\le 500\text{ ms}$; supports item-boundary and chunk-boundary pause/resume. |
| **3. `AdaptiveResourceGovernor`** | Monitors JVM heap usage (`MemoryMXBean`), direct buffer allocations, available scratch disk space, and active CPU cores. | Determines whether a payload is processed in-memory ($\le 64\text{ MB}$ default, `UDP-004`) or via disk-backed streaming; throttles concurrent jobs if free heap drops below 25%. |
| **4. `SafeFileAccessService`** | Mediates all reads of user source files and all writes to output destinations. | Input channels are strictly opened with `StandardOpenOption.READ` (`REQ-SAF-001`). Final outputs never overwrite existing files without an explicit `ConflictResolutionPolicy` confirmed by the user (`REQ-SAF-003`). |
| **5. `StagingAndScratchService`** | Allocates per-job isolated staging directories (`<scratch_root>\session-<uuid>\job-<uuid>\`) with restricted NTFS ACLs (current user only). | Guarantees deterministic recursive wipe on job cancellation, job completion, normal shutdown, and crash-recovery startup (`REQ-SAF-005`). |
| **6. `TransientCredentialService`** | Holds user-supplied operation passwords in pinned, non-serializable `char[]` / `byte[]` wrappers (`TransientSecret`). | Zeroizes memory (`Arrays.fill(buf, (byte) 0)`) immediately inside `JobOrchestratorService` `finally` blocks; never caches across jobs (`REQ-SAF-010`). |
| **7. `FormatDetectionService`** | Identifies file types using deterministic magic-byte signatures, container headers (ZIP/OLE2/PDF/EBML/RIFF/SQLite), and MIME hierarchy before trusting file extensions. | Prevents extension-spoofing attacks and powers pre-flight validation (`FR-COR-05`). |
| **8. `SanitizedDiagnosticsService`** | Collects in-memory ring-buffer operational health metrics (JVM memory, module versions, error codes) with automatic path/filename redaction. | Never writes user filenames to disk logs; exports a diagnostic ZIP only when manually triggered by the user via Save dialog (`REQ-PRV-007`). |

---

## 4. Module & Shared Engine Architecture (Layers 3 & 4)

### 4.1 Why Shared Engines Exist
Without shared engines, 20 document and data modules would each bundle conflicting versions of Apache PDFBox, Apache POI, BouncyCastle, or 7-Zip binaries—bloating the installation by hundreds of megabytes and causing `LinkageError` conflicts. Convert It separates **Shared Processing Engines** from **Domain Modules**:

```mermaid
flowchart LR
    subgraph Modules["Installable Domain Modules (.citmod)"]
        M1["mod-pdf-core"]
        M2["mod-pdf-security"]
        M3["mod-office-word"]
        M4["mod-office-sheet"]
        M5["mod-archive-extractor"]
        M6["mod-media-converter"]
    end

    subgraph Engines["Shared Processing Engines (Installed Once per Compatible Major Version)"]
        E_PDF["engine-pdf v1.x (PDFBox 3.x / FontBox / Preflight)"]
        E_OFF["engine-office v1.x (Apache POI 5.x / Commons Compress)"]
        E_CRY["engine-crypto v1.x (BouncyCastle / Argon2id / BLAKE3)"]
        E_ARC["engine-archive-native v1.x (7-Zip / LibArchive Worker)"]
        E_MED["engine-media-native v1.x (FFmpeg Isolated Worker)"]
    end

    M1 --> E_PDF
    M2 --> E_PDF
    M2 --> E_CRY
    M3 --> E_OFF
    M3 --> E_PDF
    M4 --> E_OFF
    M5 --> E_ARC
    M5 --> E_CRY
    M6 --> E_MED
```

### 4.2 Dual-Mode Module Isolation Architecture (`REQ-MOD-004`)

Every module manifest declares an explicit `executionMode` validated against its capability policy:

#### Mode A: Controlled In-Process JPMS Isolation (`IN_PROCESS_JVM`)
- **Eligible Modules:** Official, 100% pure-Java modules with zero JNI/native libraries (`allowNativeLibraries: false`).
- **Mechanism:** Loaded into a dedicated child `java.lang.ModuleLayer` backed by an isolated `ModuleClassLoader` whose parent links only to:
  1. `java.base`, `java.xml`, `java.sql`, `java.logging` (whitelisted JDK platform modules).
  2. `convertit.sdk.api` (the Core SDK contract module).
  3. The specific `SharedEngine` layers declared in the module's `requiredEngines` manifest array.
- **Visibility Enforcement:** A module cannot access `javafx.*`, `java.net.http`, internal `convertit.core.*` packages, or classes belonging to sibling modules.

#### Mode B: Isolated OS Helper Process Sandbox (`ISOLATED_PROCESS`)
- **Mandatory For:**
  1. Any module or shared engine using native binaries, CLI tools, or JNI/FFM libraries (`7-Zip`, `FFmpeg`, `ImageMagick`, `Tesseract`, native CAD/GIS/scientific parsers).
  2. High-risk binary/container/recovery parsers (`mod-binary-inspect`, `mod-recovery`, complex malformed archive carvers).
- **OS Containment Enforcement (Windows 10/11):**
  1. **Windows Job Object (`CreateJobObjectW`):** The Core Host assigns every spawned worker process to a restricted Windows Job Object configured with:
     - `JOB_OBJECT_LIMIT_KILL_ON_JOB_CLOSE`: Guarantees that if `ConvertIt.exe` exits or crashes, the Windows kernel immediately terminates all child workers (`REQ-PRV-010`).
     - `JOB_OBJECT_LIMIT_JOB_MEMORY`: Hard memory ceiling per worker (e.g., 512 MB – 2 GB based on `AdaptiveResourceGovernor`).
     - `JOB_OBJECT_LIMIT_ACTIVE_PROCESS`: Prevents fork bombs or unauthorized child process spawning unless explicitly allowed for a single native tool execution.
     - `JOB_OBJECT_UILIMIT_HANDLES` & `JOB_OBJECT_UILIMIT_GLOBALATOMS`: Prevents UI/clipboard snooping.
  2. **Scoped Filesystem Access:** The worker process is passed only read-only file descriptors or paths to the specific input files and write access only to its assigned `job-<uuid>` staging sub-directory.
  3. **Zero Network Access:** Workers operate without network capabilities; outbound network handles are blocked.

---

## 5. Separation of Installer vs. Main Application (Design Rule 7.F)

```mermaid
sequenceDiagram
    autonumber
    actor User
    participant Setup as "ConvertItSetup.exe (Installer / Bootstrapper)"
    participant Cache as "Verified Package Cache & Module Store"
    participant App as "ConvertIt.exe (Main Desktop Application)"
    participant ModMgr as "In-App Module Manager UI"

    Note over User,Setup: Phase A: Initial Installation or Profile Upgrade
    User->>Setup: Launch Installer & Select Profile (Basic / Pro / Master / Customized)
    Setup->>Setup: Compute Dependency DAG & Check Free Disk Space
    Setup->>Cache: Verify Ed25519 Signatures & Unpack Core + Selected .citmod Packages
    Setup-->>User: Installation Complete

    Note over User,App: Phase B: Normal Offline Document Processing
    User->>App: Open ConvertIt.exe
    App->>Cache: Read Installed Module Manifests (Read-Only Verify)
    User->>App: Execute Document Operations (100% Offline, Standard User Privilege)

    Note over User,ModMgr: Phase C: Post-Install Module Addition / Removal
    User->>ModMgr: Request Install/Remove of Optional Module
    ModMgr->>Cache: Verify Package Signature & Stage Transaction
    alt In-Process Hot-Loadable Pure-Java Module
        Cache->>App: Activate New ModuleLayer Immediately
    else Core Update or Locked Shared Engine Update
        Cache->>App: Write Pending Transaction Journal & Prompt App Restart
    end
```

| Responsibility | Installer / Bootstrapper (`ConvertItSetup.exe`) | Main Application (`ConvertIt.exe`) |
| :--- | :--- | :--- |
| **Primary Purpose** | Deploy custom `jlink` runtime, core binaries, Windows shortcuts/Explorer hooks, and initial profile modules. | Execute document, extraction, conversion, inspection, and workflow operations. |
| **Privilege Level** | Elevates via UAC only if System-Wide (`C:\Program Files`) install is chosen; runs unprivileged for Per-User install. | **Always runs as Standard User (never requires UAC to process files).** |
| **Network Policy** | Downloads missing `.citmod` packages during online install; works 100% offline from bundled/cached payload. | **Zero network calls during file operations.** Only the In-App Module Manager / Updater tab may fetch the signed catalogue upon explicit user request. |

---

## 6. End-to-End Data Flow: The 8-Stage Execution Pipeline

The sequence below illustrates the exact runtime data flow and security boundaries during a user operation (e.g., extracting and converting an encrypted archive or PDF):

```mermaid
sequenceDiagram
    autonumber
    actor User
    participant UI as "JavaFX Pipeline UI (Layer 1)"
    participant Orch as "JobOrchestrator & VFS (Layer 2)"
    participant Sec as "TransientCredentialService (Layer 2)"
    participant Scratch as "StagingAndScratchService (Layer 2)"
    participant Mod as "Module Worker (Layer 3/4)"
    participant Disk as "User Filesystem (Layer 5)"

    User->>UI: 1-4. Select Operation, Input File(s), Options & Transient Password
    UI->>Sec: Store char[] Password in TransientSecret (Token ID)
    UI->>Orch: 5. Submit JobRequest (InputPaths, Options, SecretToken)
    Orch->>Disk: Open Input File(s) strictly READ-ONLY & Verify Magic Bytes
    Orch->>Scratch: Allocate Isolated Staging Dir (session-id/job-id)
    Orch->>Mod: 6. Execute Operation (ReadOnlyChannel, StagingOutputSink, ProgressCallback)
    loop Streaming / Chunked Processing
        Mod->>Disk: Stream Read Chunks (Guardrail: Ratio & Bomb Check)
        Mod->>Scratch: Write Transformed Output to Staging
        Mod-->>UI: Throttled ProgressUpdate (%, items, throughput, ETA)
    end
    Mod-->>Orch: Return OperationResult (SUCCESS / PARTIAL_SUCCESS + Metrics)
    Orch->>Sec: Zeroize TransientSecret char[]/byte[] Immediately (finally block)
    Orch-->>UI: 7. Transition to STAGED_PREVIEW (Render Read-Only Preview from Staging)
    User->>UI: 8. Inspect Preview & Click "Save Output" (Select Target Path)
    UI->>Orch: Commit Output (Target Path)
    Orch->>Disk: Check Target Collision -> Prompt if Exists -> Atomic Move/Copy from Staging
    Orch->>Scratch: Wipe Job Staging Directory Deterministically
    Orch-->>UI: Job Completed (Zero Operation History Retained)
```

---

## 7. Failure Handling, Crash Recovery & Application Lifecycle

### 7.1 Structured Failure Classification & Partial Results
Operations never throw unhandled exceptions to the UI. Failures are categorized into:
1. **Pre-Flight Validation Failures (`VALIDATION_ERROR`):** Caught before job execution starts (e.g., wrong password, unsupported format variant, insufficient staging disk space).
2. **Recoverable Item-Level Failures (`PARTIAL_SUCCESS`):** In a batch of 500 files or an archive with 1,000 entries, if 3 entries are corrupted, the engine completes the 497 valid items (unless user chose *"Fail-Fast on First Error"*), stages the valid outputs, and generates a detailed item-level diagnostic table (`REQ-SAF-009`).
3. **Guardrail & Security Abortions (`SECURITY_GUARDRAIL_TRIPPED`):** Immediate job termination and staging wipe when Zip Slip, decompression bomb ratio limits, or memory ceilings are exceeded (`REQ-SAF-006`).
4. **Worker Crash / Timeout (`WORKER_ISOLATION_FAULT`):** If an isolated helper process crashes (non-zero exit code / segfault) or hangs past its heartbeat timeout, `IsolatedWorkerSupervisor` kills the Windows Job Object, cleans up the job's staging directory, and surfaces a clean recovery dialog while the main JavaFX app remains 100% stable.

### 7.2 Deterministic Application Startup & Shutdown Lifecycle

| Lifecycle Phase | Mandatory Sequence of Actions |
| :--- | :--- |
| **1. Cold Startup** | 1. Acquire single-instance user lock (or multi-window IPC handoff if launched from Explorer context menu).<br>2. Sweep `<scratch_root>` for any leftover `session-*` directories from a prior abnormal power loss and delete them immediately (`REQ-SAF-005`).<br>3. Check `install-transaction.journal` for any staged module updates or interrupted upgrades and complete/rollback atomically (`REQ-INS-006`).<br>4. Load verified module manifests from `modules-index.cache` (verifying Ed25519 signature) and render JavaFX main stage in $\le 1.8\text{ s}$. |
| **2. Active Session** | 1. Run concurrent jobs across virtual threads / bounded worker pools governed by `AdaptiveResourceGovernor`.<br>2. Maintain ephemeral in-memory session state only while workspace tabs are open. |
| **3. Normal Shutdown** | 1. If jobs are running, prompt user: *"Active operations are in progress. Cancel operations and exit?"*<br>2. Trigger cooperative cancellation on all active `JobHandle` instances.<br>3. Close all active Windows Job Object handles (immediately terminating any native helper processes, `REQ-PRV-010`).<br>4. Zeroize all remaining `TransientSecret` buffers in memory (`REQ-SAF-010`).<br>5. Recursively delete the current `session-<uuid>` scratch directory and verify deletion.<br>6. Exit JVM cleanly (`Platform.exit()`) with zero lingering processes or history logs. |

---

## 8. Unresolved Architecture Decisions Cross-Reference
- **`UDP-001` (JavaFX UI Theme Library):** AtlantaFX + ControlsFX + Ikonli recommended for Layer 1.
- **`UDP-002` (Worker IPC Transport):** Java 21 native `UnixDomainSocketAddress` (`AF_UNIX` on Windows 10/11) with length-prefixed binary frames recommended for Layer 3 worker communication.
- **`UDP-004` (Hybrid Memory/Streaming Threshold):** 64 MB default in-memory cutoff recommended for `AdaptiveResourceGovernor`.

---

## 9. Architecture Acceptance Criteria
- [x] Defines all 5 layers and enforces strict unidirectional dependencies (Modules have zero visibility into JavaFX UI or raw OS processes).
- [x] Centralizes job scheduling, file access, temp staging, output collision naming, resource governance, and transient credentials in Core Services (Rule 7.B).
- [x] Specifies both in-process JPMS `ModuleLayer` loading for pure-Java modules and OS-level Windows Job Object sandboxing for native/high-risk modules (Rule 7.D).
- [x] Strictly separates Installer responsibilities from Main Application responsibilities (Rule 7.F).
- [x] Guarantees zero persistent operation history and zero lingering background processes on application closure (`REQ-PRV-008`, `REQ-PRV-010`).
