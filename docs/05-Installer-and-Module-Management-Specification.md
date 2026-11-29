# Document 5: Installer and Module Management Specification
**Project:** Convert It — Offline-First Windows Document Toolkit & Universal File Extractor  
**Document Version:** 1.0.0  
**Date:** 2026-11-28  
**Status:** Authoritative Installer & Package Lifecycle Specification  
**Related Documents:** [`00-Requirements-Traceability-Matrix.md`](00-Requirements-Traceability-Matrix.md), [`03-Complete-System-Architecture.md`](03-Complete-System-Architecture.md), [`06-Module-Dependency-and-Compatibility-Matrix.md`](06-Module-Dependency-and-Compatibility-Matrix.md), [`07-Storage-and-Configuration-Architecture.md`](07-Storage-and-Configuration-Architecture.md)

---

## 1. Purpose, Scope, and Governing Principles

### 1.1 Purpose & Scope
This document specifies the design, algorithms, state machines, and verification gates for the **Convert It Native Windows Installer (`ConvertItSetup.exe`)** and the **In-App Module Manager**. It defines the four installation profiles (`Basic`, `Pro`, `Master`, `Customized`), the Bootstrapper engine, deterministic dependency DAG resolution, cryptographic package verification, disk-space pre-flight computation, transactional installation with rollback recovery, profile transitions, and release channel governance (`Stable`, `Beta`, `Developer Preview`).

### 1.2 Governing Principles
1. **Four Profiles of ONE Unified Application (`REQ-INS-001`):** Basic, Pro, Master, and Customized are installation configurations of the exact same Core Application binary—never separate SKUs or code forks.
2. **Strict Separation of Responsibilities (Design Rule 7.F):** The Installer/Package Transaction Engine handles module downloading, signature verification, unpacking, and atomic rollback. The Main Application executes user document workflows and delegates package mutations to the Package Transaction Engine.
3. **Conservative Channel Defaults (`REQ-INS-002`):** `Master` selects all eligible `STABLE` modules compatible with the host Windows architecture. `BETA` and `DEV_PREVIEW` modules are **never** silently installed and require explicit opt-in inside the `Customized` view or In-App Module Manager.
4. **Preserve Manual User Choices (`REQ-INS-005`):** Every installed module tracks its installation origin (`PROFILE_AUTOMATIC`, `USER_MANUAL`, or `DEPENDENCY_AUTOMATIC`). Switching profiles later never silently uninstalls a module marked `USER_MANUAL`.

---

## 2. The Four Installation Profiles (`REQ-INS-001`)

The Installer Wizard and the In-App Profile Switcher present four clear choices:

| Profile ID | Display Name | Target User & Scope | Included Modules & Shared Engines | Channel Policy |
| :--- | :--- | :--- | :--- | :--- |
| **`BASIC`** | **Basic Installation** | Everyday users needing essential document, PDF, spreadsheet, data, and archive tools with a minimal disk footprint. | Core Shell + `engine-pdf`, `engine-office`, `engine-crypto`, `engine-archive-native` + `mod-pdf-core`, `mod-office-word`, `mod-office-sheet`, `mod-archive-extractor`, `mod-data-tabular`, `mod-crypto-hash`. | `STABLE` only |
| **`PRO`** | **Pro Installation** | Power users and office professionals needing everything in Basic plus advanced PDF security/redaction, presentations/eBooks, batch image/media conversion, classical OCR, file diffing, encryption, and visual workflows. | Everything in **`BASIC`** + `engine-image`, `engine-media-native`, `engine-ocr-native` + `mod-pdf-security`, `mod-office-present-ebook`, `mod-data-structured`, `mod-image-core`, `mod-ocr-tesseract`, `mod-media-converter`, `mod-diff-duplicate`, `mod-crypto-vault`, `mod-workflow-engine`, `mod-search-metadata`. | `STABLE` only |
| **`MASTER`** | **Master Installation** | Engineers, developers, researchers, and forensic analysts wanting the complete officially supported toolkit. | Everything in **`PRO`** + `engine-sqlite` + `mod-archive-diskimage`, `mod-dev-utilities`, `mod-binary-inspect`, `mod-db-inspect`, `mod-cad-3d`, `mod-gis-geospatial`, `mod-sci-medical-dicom`, `mod-sci-array-astro`, `mod-sci-bibliography`, `mod-recovery-carver`. | All eligible `STABLE` modules compatible with host architecture (`win-x64` / `win-arm64`) |
| **`CUSTOMIZED`** | **Customized Installation** | Users who want granular module-by-module selection starting from scratch or pre-seeded from Basic/Pro/Master. | Interactive searchable module tree grouped by category, showing descriptions, support levels, auto-selected required dependencies, optional dependencies, release channels (`STABLE`, `BETA`, `DEV_PREVIEW`), and live disk-space impact. | `STABLE` default; user may explicitly opt in to `BETA` / `DEV_PREVIEW` per module |

---

## 3. Bootstrapper & Installation Engine Architecture

```mermaid
flowchart TB
    subgraph Setup["ConvertItSetup.exe (Native Windows Bootstrapper)"]
        BOOT_ENV["1. OS, Architecture (x64/ARM64) & Privilege Detector"]
        BOOT_UI["2. 4-Profile Wizard & Custom Module Picker UI"]
        BOOT_DAG["3. Shared Dependency DAG & Conflict Resolver"]
        BOOT_DISK["4. Disk Space & Local Cache Evaluator"]
        BOOT_FETCH["5. Resumable Package Fetcher / Offline Bundle Reader"]
        BOOT_VER["6. Ed25519 Signature & SHA-256 Verifier"]
        BOOT_TX["7. Atomic Transaction & Rollback Journal Engine"]
    end

    BOOT_ENV --> BOOT_UI
    BOOT_UI --> BOOT_DAG
    BOOT_DAG --> BOOT_DISK
    BOOT_DISK -->|"Space OK"| BOOT_FETCH
    BOOT_DISK -->|"Insufficient Space"| BOOT_UI
    BOOT_FETCH --> BOOT_VER
    BOOT_VER -->|"Verified"| BOOT_TX
    BOOT_VER -->|"Tampered / Invalid"| BOOT_UI
```

### 3.1 Online vs. Offline Bundle Support
The installer supports two packaging distributions using the exact same installation engine:
1. **Standard Bootstrapper (`ConvertItSetup-x64.exe`):** Bundles the custom `jlink` Java 21 runtime, Core Application, and `BASIC` profile packages inside the installer executable, and fetches any additional `PRO`/`MASTER` modules from the official signed repository (or reuses them if already present in the Verified Local Package Cache).
2. **Full Offline Bundle (`ConvertItSetup-Master-Offline-x64.exe` / `.iso`):** Bundles the Core Application plus 100% of official `STABLE` `.citmod` packages and shared engines for completely air-gapped installation (`REQ-PRV-001`).

### 3.2 Bootstrapper Pre-Flight Environment Checks
Upon launch, `BOOT_ENV` verifies:
1. **OS Version Gate:** Windows 10 Build 19045 (22H2) or Windows 11 Build 22000+. Older builds (Windows 7/8/early Win 10) display an explicit incompatibility dialog and exit cleanly.
2. **Architecture Gate (`REQ-FND-007`):** Detects native CPU architecture (`PROCESSOR_ARCHITECTURE` / `IsWow64Process2`). Blocks 32-bit x86 OS installations immediately; on Windows 11 ARM64, selects `win-arm64` native packages and filters/badges any `win-x64`-only native helper modules.
3. **Installation Scope Selection:** Lets the user choose between:
   - **Per-User Installation (No UAC / Standard User):** Installs to `%LOCALAPPDATA%\Programs\ConvertIt`.
   - **System-Wide Installation (Requires UAC Admin Elevation):** Installs Core to `C:\Program Files\ConvertIt`.

---

## 4. Dependency Resolution & Deduplication Algorithm (`REQ-INS-003`)

Both `ConvertItSetup.exe` and the In-App Module Manager share the exact same deterministic `ModuleDependencyResolver` library (`convertit.core.packaging.resolver`).

### 4.1 Resolution Rules
Given a set of user-requested target modules $M_{\text{req}}$ and currently installed modules $M_{\text{inst}}$:
1. **Architecture & Core API Filtering:** For each $m \in M_{\text{req}}$, verify `m.supportedArchitectures` contains the host architecture and `m.coreApiVersionRange` matches `CoreVersion`.
2. **Transitive Required Closure:** Construct a directed acyclic graph (DAG) expanding all `requiredModules` and `requiredEngines`. Every required module or shared engine not yet selected is automatically added with origin tag `DEPENDENCY_AUTOMATIC`, and the UI displays a clear tooltip: *"Automatically selected because it is required by [Module X]"*.
3. **Shared Engine Deduplication:** When multiple modules require the same shared engine (e.g., `org.convertit.engine.pdf` with ranges `[1.0.0, 2.0.0)` and `[1.2.0, 2.0.0)`), the resolver computes the range intersection `[1.2.0, 2.0.0)` and selects the **single highest compatible version** from the verified catalogue so the engine is installed **once**.
4. **Optional Dependencies:** Declared `optionalModules` (e.g., `mod-ocr-tesseract` as an optional enhancer for `mod-pdf-core`) are surfaced in the UI as unchecked recommendations that the user may freely toggle on or off.
5. **Conflict Detection:** If any two modules $m_a, m_b$ in the resolved closure declare each other in `conflictingModules`, or require disjoint major versions of the same singleton engine that cannot coexist, resolution halts with a structured `DependencyConflictReport` before a single byte is downloaded or written.

---

## 5. Package Verification & Verified Cache Reuse (`REQ-INS-004`, `REQ-MOD-002`)

Before any package is unpacked, it must pass the **Four-Stage Cryptographic Verification Pipeline**:

```mermaid
flowchart LR
    P1["1. Check Verified Local Cache (<cache_dir>/packages/)"] --> P2{"Valid Match in Cache?"}
    P2 -->|"Yes (SHA-256 + Ed25519 Valid)"| P5["5. Reuse Cached .citmod Without Download"]
    P2 -->|"No / Missing"| P3["3. Download / Read .citmod to Quarantine Temp"]
    P3 --> P4["4. Verify Detached Ed25519 Signature & Per-Entry SHA-256"]
    P4 -->|"Pass"| P6["Promote to Verified Local Cache"] --> P5
    P4 -->|"Fail"| P7["Delete Quarantine File & Abort Transaction"]
```

1. **Catalogue Index Verification:** The module catalogue (`catalogue-index.json`) is signed with an offline Ed25519 Catalogue Signing Key (`catalogue-index.sig`) and includes a monotonically increasing `catalogueSequenceNumber` and `publishedTimestamp` to prevent freeze/replay/downgrade attacks.
2. **Cache Reuse Guarantee:** If `<cache_dir>\packages\<moduleId>-<version>.citmod` already exists on disk (e.g., from a previous download, interrupted install, or offline drop-in), the installer re-verifies its SHA-256 digest and Ed25519 signature against the catalogue index. If valid, it reuses the local file with zero network traffic.

---

## 6. Disk-Space Pre-Flight Calculation (`REQ-INS-004`)

Installation is **strictly blocked** if the target drive(s) lack sufficient space. Because Core binaries, the Verified Package Cache, and Module Store can reside on the same drive or user-relocated drives (`REQ-OPS-002`), disk space is computed **per target volume** $V$:

$$\text{RequiredBytes}(V) = \left( \sum_{p \in \text{NewPackages}(V)} \text{CompressedSize}(p) \quad + \sum_{p \in \text{ToUnpack}(V)} \text{UnpackedSize}(p) \quad + \quad \max_{p \in \text{ToUnpack}(V)} \text{StagingPeak}(p) \right) \times 1.15 \quad + \quad 100\text{ MB}_{\text{OS Reserve}}$$

- **`CompressedSize(p)`**: Included only for packages not yet present in the Verified Local Cache on volume $V$.
- **`UnpackedSize(p)`**: Exact unpacked byte count declared in `module-manifest.json` (and enforced during extraction so a package cannot exceed its declared size).
- **`StagingPeak(p)`**: Temporary extraction space required during atomic staging before atomic directory rename.
- **`1.15` Multiplier + `100 MB` Floor**: 15% safety margin plus a 100 MB minimum free space buffer so Windows swap/NTFS metadata operations are never starved.
- **UI Behavior:** If `AvailableFreeBytes(V) < RequiredBytes(V)`, the *"Install / Apply Changes"* button is disabled, the deficit is highlighted in red (`"Need 420 MB on Drive C:; only 310 MB available"`), and the user can either deselect modules or relocate the package cache/module store to another drive.

---

## 7. Transactional Installation, Upgrade & Rollback Lifecycle (`REQ-INS-006`)

All installations, profile switches, module additions, and upgrades execute as **crash-recoverable atomic transactions** backed by an append-only journal (`<data_root>\state\install-transaction.journal`).

```mermaid
stateDiagram-v2
    [*] --> TX_PREPARE: Write Intent Journal (Target Modules & Prior State Snapshot)
    TX_PREPARE --> TX_FETCH_VERIFY: Acquire & Ed25519-Verify Missing .citmod Packages
    TX_FETCH_VERIFY --> TX_STAGE_UNPACK: Unpack Packages into Isolated Staging (<store>/.staging-<txid>/)
    TX_STAGE_UNPACK --> TX_BACKUP_PRIOR: Move Replaced Module Versions to <store>/.rollback-<txid>/
    TX_BACKUP_PRIOR --> TX_ATOMIC_COMMIT: Atomic NTFS Directory Rename (<store>/.staging-<txid>/<mod> -> <store>/modules/<mod>)
    TX_ATOMIC_COMMIT --> TX_UPDATE_REGISTRY: Write Signed installed-modules.json & Cleanup .rollback-<txid>
    TX_UPDATE_REGISTRY --> [*]: Transaction Committed

    TX_FETCH_VERIFY --> TX_ROLLBACK: User Cancel / Checksum Error / Disk Full
    TX_STAGE_UNPACK --> TX_ROLLBACK: User Cancel / Unpack Error / Crash Recovery
    TX_BACKUP_PRIOR --> TX_ROLLBACK: Rename Failure / Crash Recovery
    TX_ROLLBACK --> [*]: Restore .rollback-<txid> -> Delete .staging-<txid> -> Previous Working State Intact
```

### 7.1 Interrupted Installation & Cancellation Recovery
- **During `TX_FETCH_VERIFY`:** Partially downloaded `.part` files in `<cache_dir>\downloads\` are preserved with HTTP Range / SHA-256 chunk checkpoints so resuming the installer later continues from the last verified 4 MB chunk. Active modules remain untouched.
- **During `TX_STAGE_UNPACK` or `TX_BACKUP_PRIOR`:** If the user clicks Cancel or the machine loses power, the transaction journal records the incomplete `txid`. Either immediately (on Cancel) or on the next launch of `ConvertIt.exe` / `ConvertItSetup.exe`, the Recovery Engine restores any moved directories from `.rollback-<txid>`, deletes `.staging-<txid>`, and restores `installed-modules.json` to its exact pre-transaction snapshot.
- **Upgrade Data Preservation (`REQ-INS-006`):** Core and module upgrades replace only binaries under `<install_root>` and `<module_store>/modules/`. User configuration (`settings.json`), module preferences, and saved workflow templates (`workflows/*.citflow`) are never deleted or overwritten during upgrades; schema version bumps run non-destructive forward migrations with an automatic pre-migration backup (`settings.v1.bak`).

---

## 8. In-App Module Manager, Profile Changes & Module Removal (`REQ-INS-005`)

### 8.1 In-App Module Manager Capabilities
Accessible from the main navigation bar (`Ctrl+M`) or directly from any uninstalled operation badge in the Operation Catalogue, the In-App Module Manager allows users to:
1. Browse all official modules and shared engines with instant search, category filters, release channel filters (`Stable`, `Beta`, `Developer Preview`), and disk-space indicators.
2. **Install** new modules (from local Verified Package Cache, an offline `.citmod` file imported from disk, or the official online repository).
3. **Enable / Disable** installed modules without deleting their files on disk (disabled modules do not load into memory and their operations are marked `Disabled` in the catalogue).
4. **Update** individual modules or the Core application with granular per-item checkboxes (`REQ-OPS-003`).
5. **Remove (Uninstall)** optional modules and automatically garbage-collect any `DEPENDENCY_AUTOMATIC` shared engines that have zero remaining dependent modules.

### 8.2 Profile Change Rules (Preserving Manual Selections)
Every entry in `installed-modules.json` records:
```json
{
  "moduleId": "org.convertit.mod.sci.medical.dicom",
  "version": "1.0.0",
  "channel": "STABLE",
  "installOrigin": "USER_MANUAL",
  "enabled": true
}
```
When a user switches profiles (for example, changing from `BASIC` to `PRO`, or from `MASTER` down to `PRO`):
- **Upgrading Profile (`BASIC -> PRO` or `PRO -> MASTER`):** All missing `STABLE` modules belonging to the higher profile are queued for installation with `installOrigin = "PROFILE_AUTOMATIC"`. Already installed modules marked `USER_MANUAL` keep their `USER_MANUAL` flag.
- **Downgrading Profile (`MASTER -> PRO` or `PRO -> BASIC`):**
  1. Any module outside the target profile whose `installOrigin == "USER_MANUAL"` is **automatically preserved** and never queued for removal (`REQ-INS-005`).
  2. For modules outside the target profile whose `installOrigin == "PROFILE_AUTOMATIC"`, the Module Manager presents an explicit review checklist allowing the user to confirm removing them or keeping specific ones (which promotes kept modules to `USER_MANUAL`).

### 8.3 Safe Module Removal & Reverse-Dependency Check
When a user requests removal of module $m$:
1. **Reverse Dependency Check:** The resolver checks all currently installed modules $M_{\text{inst}}$ to see if any active module $m' \in M_{\text{inst}}$ lists $m$ in `requiredModules`.
   - If active dependents exist, removal is blocked with an explicit dialog listing the dependent modules and offering either: *(a) Cancel removal*, or *(b) Remove $m$ together with its listed dependents*.
2. **Active Job Drain Check:** If module $m$ currently has a running or paused job in `JobOrchestratorService`, the Module Manager prompts the user to wait for or cancel the job before transitioning $m$ to `DRAINING -> UNINSTALLED`.
3. **Orphaned Shared Engine Cleanup:** After $m$ is removed, if any shared engine $e$ has `installOrigin == "DEPENDENCY_AUTOMATIC"` and zero remaining installed modules require $e$, the Module Manager offers to reclaim disk space by removing the unused engine $e$.

---

## 9. Release Channels Governance (`REQ-INS-002`, `REQ-MOD-001`)

| Channel | Eligibility & Quality Gate | Default Visibility & Installer Behavior |
| :--- | :--- | :--- |
| **`STABLE`** | Passed 100% of `ModuleContractTestHarness`, unit/integration/fuzz tests, license scan, and manual PR code review; supports `FULL`, `LIMITED`, `READ_ONLY`, or `PARTIAL_RECOVERY` operations. | Eligible for `BASIC`, `PRO`, and `MASTER` profiles by default. |
| **`BETA`** | Feature-complete module undergoing wider format-fixture testing; passes all security and zero-history contract tests. | **Never installed by default** in Basic, Pro, or Master. Must be explicitly selected by the user in `Customized` install or In-App Module Manager after acknowledging a Beta notice. |
| **`DEV_PREVIEW`** | Early-stage or `EXPERIMENTAL` format handlers for specialist/emerging formats; still passes mandatory security sandbox and zero-history gates (`ISOLATED_PROCESS` enforced). | Hidden by default; visible only when user enables *"Show Developer Preview Modules"* in Module Manager settings and explicitly opts in per module. |

---

## 10. Installer & Module Management Acceptance Criteria
- [x] Defines all four unified installation profiles (`Basic`, `Pro`, `Master`, `Customized`) of a single application (`REQ-INS-001`).
- [x] Guarantees `Master` installs only eligible `STABLE` modules by default and never silently installs `BETA` or `DEV_PREVIEW` modules (`REQ-INS-002`).
- [x] Specifies deterministic dependency DAG resolution, shared engine deduplication, and optional dependency selection (`REQ-INS-003`).
- [x] Defines the per-volume disk-space formula blocking installation when space is insufficient and reusing Ed25519-verified cached packages (`REQ-INS-004`).
- [x] Specifies `installOrigin` tracking (`PROFILE_AUTOMATIC`, `USER_MANUAL`, `DEPENDENCY_AUTOMATIC`) so profile transitions never silently delete manually installed modules (`REQ-INS-005`).
- [x] Defines the journaled atomic transaction and rollback state machine preserving user settings and workflow templates across upgrades and cancellations (`REQ-INS-006`).
