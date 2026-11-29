# Document 7: Storage and Configuration Architecture
**Project:** Convert It — Offline-First Windows Document Toolkit & Universal File Extractor  
**Document Version:** 1.0.0  
**Date:** 2026-11-28  
**Status:** Authoritative Storage & Configuration Specification  
**Related Documents:** [`00-Requirements-Traceability-Matrix.md`](00-Requirements-Traceability-Matrix.md), [`03-Complete-System-Architecture.md`](03-Complete-System-Architecture.md), [`05-Installer-and-Module-Management-Specification.md`](05-Installer-and-Module-Management-Specification.md), [`08-Security-and-Privacy-Architecture.md`](08-Security-and-Privacy-Architecture.md)

---

## 1. Purpose, Scope, and Zero-History Storage Mandate

### 1.1 Purpose & Scope
This document defines the complete filesystem layout, configuration schemas, verified package cache, temporary scratch and staging lifecycle, reusable workflow template storage (`.citflow`), transactional installation recovery journal, user-configurable directory relocation, schema migration, and uninstallation data preservation rules for **Convert It**.

### 1.2 The Zero-History Storage Mandate (`REQ-PRV-008`)
The storage subsystem is governed by a strict negative invariant:
> **Under no circumstance may any configuration file, database, cache, registry key, workflow template, or log file persist the names, paths, hashes, timestamps, or contents of user files processed by the application.**

To enforce this mechanically:
1. All persisted JSON configuration and workflow files are serialized through strict Jackson/JSON-Schema allowlists (`failOnUnknownProperties = true`).
2. No field capable of holding a user file path or MRU list exists in any persisted schema.
3. All temporary processing artifacts exist exclusively inside an ephemeral, per-session scratch directory that is deterministically wiped at job end, session shutdown, and crash-recovery startup.

---

## 2. Default Windows Directory Topology & Relocation Pointer

By default, Convert It separates immutable binaries, roaming user preferences/workflows, and local high-I/O cache/scratch data across standard Windows directories (`REQ-OPS-002`):

```text
1. Application Binaries Root (<install_root>)
   ├── Per-User Default:    %LOCALAPPDATA%\Programs\ConvertIt\
   └── System-Wide Option:  C:\Program Files\ConvertIt\
       ├── ConvertIt.exe                 # jpackage Native Launcher
       ├── runtime\                      # Custom jlink Java 21 + JavaFX Minimal Runtime
       ├── app\                          # Core Host JARs & Public Release Signing Keys
       └── unins000.exe                  # Native Uninstaller

2. Roaming User Configuration & Workflows Root (<config_root>)
   └── Default: %APPDATA%\ConvertIt\
       ├── storage-locations.json        # Root pointer file for relocated data/cache/scratch paths
       ├── settings.json                 # Global UI, theme, accessibility & resource governor preferences
       ├── module-settings\              # Per-module default option overrides (zero file paths)
       │   └── org.convertit.mod.pdf.core.json
       ├── workflows\                    # User-saved reusable DAG templates (*.citflow)
       │   └── pdf-archive-pipeline.citflow
       └── backups\                      # Pre-upgrade settings/workflow schema backups

3. Local Package Store & Verified Cache Root (<data_root>) [Relocatable to any local drive]
   └── Default: %LOCALAPPDATA%\ConvertIt\
       ├── state\
       │   ├── installed-modules.json    # Authoritative registry of installed modules & installOrigin
       │   ├── installed-modules.sig     # Local integrity HMAC/digest
       │   └── install-transaction.journal
       ├── modules\                      # Unpacked active modules (<moduleId>-<version>\)
       ├── engines\                      # Unpacked shared engines (<engineId>-<version>\)
       └── cache\
           ├── catalogue-index.json      # Cached signed official module catalogue
           ├── catalogue-index.sig
           ├── packages\                 # Verified .citmod archives (<id>-<ver>.citmod)
           └── downloads\                # Quarantine partial downloads (*.part)

4. Ephemeral Session Scratch & Staging Root (<scratch_root>) [Relocatable to fast NVMe/SSD drive]
   └── Default: %LOCALAPPDATA%\ConvertIt\Scratch\
       └── session-<session_uuid>\       # Created on app launch with current-user-only NTFS ACL
           ├── ipc\                      # AF_UNIX sockets for isolated helper processes
           └── jobs\
               └── job-<job_uuid>\
                   ├── tmp\              # Intermediate streaming chunk buffers
                   └── staged-output\    # Stage 6 output awaiting Stage 7 Preview & Stage 8 Save
```

---

## 3. Configuration Schemas & Strict Non-History Validation

### 3.1 Storage Relocation Pointer (`%APPDATA%\ConvertIt\storage-locations.json`)
This bootstrap pointer file is the **only** file always read from `%APPDATA%\ConvertIt\storage-locations.json` (or adjacent `portable-locations.json` if running in Portable Mode). It directs the Core Host to the active `<data_root>` and `<scratch_root>`:

```json
{
  "schemaVersion": 1,
  "configRootPath": "%APPDATA%\\ConvertIt",
  "dataRootPath": "D:\\ConvertItData\\LocalStore",
  "scratchRootPath": "E:\\NVMeScratch\\ConvertItTemp",
  "lastVerifiedEpochSecond": 1795900000
}
```

### 3.2 User Settings Schema (`<config_root>\settings.json`)
Stores only application appearance, accessibility, resource ceilings, and default behavior preferences:

```json
{
  "schemaVersion": 1,
  "ui": {
    "theme": "DARK_PRIMER",
    "fontScalePercent": 100,
    "highContrast": false,
    "locale": "en-US",
    "onboardingCompleted": true,
    "showInstalledModulesOnlyInCatalogue": false,
    "confirmBeforeClosingActiveJobs": true
  },
  "resources": {
    "maxConcurrentJobs": 3,
    "inMemoryThresholdMb": 64,
    "maxWorkerMemoryMb": 1024,
    "cpuThreadCapPercent": 75
  },
  "safety": {
    "defaultConflictPolicy": "PROMPT_USER",
    "maxArchiveExpansionRatio": 100,
    "maxExtractedEntrySizeGb": 10,
    "maxNestedArchiveDepth": 5,
    "strictMagicByteValidation": true
  },
  "updates": {
    "autoCheckCatalogueOnModuleManagerOpen": false,
    "showBetaChannel": false,
    "showDeveloperPreviewChannel": false
  }
}
```

### 3.3 Module Configuration Schema (`<config_root>\module-settings\<moduleId>.json`)
Allows users to save preferred default parameter presets for an operation (e.g., default PDF compression DPI = `150` instead of `300`).
- **Validation Guardrail:** `ModuleSettingsValidator` rejects any key belonging to `TransientPasswordOption` (`REQ-SAF-010`) or any filesystem path value (`REQ-PRV-008`).

### 3.4 Installed Modules Registry (`<data_root>\state\installed-modules.json`)
Tracks installed modules, shared engines, active versions, and installation origins (`PROFILE_AUTOMATIC`, `USER_MANUAL`, `DEPENDENCY_AUTOMATIC`) as specified in Document 5:

```json
{
  "schemaVersion": 1,
  "activeProfile": "PRO",
  "coreVersion": "1.0.0",
  "installedEngines": [
    {
      "engineId": "org.convertit.engine.pdf",
      "version": "1.0.0",
      "installOrigin": "DEPENDENCY_AUTOMATIC",
      "manifestSha256": "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
    }
  ],
  "installedModules": [
    {
      "moduleId": "org.convertit.mod.pdf.core",
      "version": "1.0.0",
      "channel": "STABLE",
      "installOrigin": "PROFILE_AUTOMATIC",
      "enabled": true,
      "manifestSha256": "8f434346648f6b96df89dda901c5176b10a6d83961dd3c1ac88b59b2dc327aa4"
    }
  ]
}
```

---

## 4. Reusable Workflows & Templates Schema (`.citflow`) (`REQ-DOM-010`)

Users can design multi-step processing pipelines in the Visual Workflow Designer and save them as `.citflow` files inside `<config_root>\workflows\` (or export/share them with colleagues).

### 4.1 `.citflow` JSON Contract (Zero File History Allowed)
```json
{
  "$schema": "https://convertit.local/schemas/workflow-v1.json",
  "schemaVersion": 1,
  "workflowId": "wf-extract-convert-watermark",
  "displayName": "Extract Archive Docs to Watermarked PDF",
  "description": "Extracts DOCX files from an archive, converts them to PDF, and applies a CONFIDENTIAL watermark.",
  "nodes": [
    {
      "nodeId": "step-1",
      "operationId": "op.archive.extract",
      "moduleId": "org.convertit.mod.archive.extractor",
      "options": {
        "includeFilterGlob": "*.docx",
        "flattenDirectories": false
      }
    },
    {
      "nodeId": "step-2",
      "operationId": "op.office.word.to.pdf",
      "moduleId": "org.convertit.mod.office.word",
      "options": {
        "pdfACompliance": "PDF_A_2B"
      }
    },
    {
      "nodeId": "step-3",
      "operationId": "op.pdf.watermark",
      "moduleId": "org.convertit.mod.pdf.core",
      "options": {
        "watermarkText": "CONFIDENTIAL",
        "opacityPercent": 25,
        "rotationDegrees": 45
      }
    }
  ],
  "edges": [
    { "fromNodeId": "step-1", "toNodeId": "step-2" },
    { "fromNodeId": "step-2", "toNodeId": "step-3" }
  ]
}
```

### 4.2 Mechanical Prevention of History in Workflows
When saving a `.citflow` file, `WorkflowSerializer` enforces:
1. Only `workflowId`, `displayName`, `description`, `nodes` (`nodeId`, `operationId`, `moduleId`, `options`), and `edges` are serialized.
2. Any `TransientPasswordOption` values are excluded from `options` (the user is prompted for transient passwords at workflow execution time).
3. Neither input file selections, output target directories, execution timestamps, nor previous run results can be represented in the `.citflow` schema.

---

## 5. Temporary Files, Output Staging & Deterministic Cleanup (`REQ-SAF-002`, `REQ-SAF-005`)

```mermaid
stateDiagram-v2
    [*] --> SESSION_INIT: App Launch -> Create session-<uuid> with DACL (Current User Only)
    SESSION_INIT --> ORPHAN_SWEEP: Scan <scratch_root> for stale session-* with dead PID locks & wipe
    ORPHAN_SWEEP --> JOB_ALLOC: Job Starts -> Allocate jobs/job-<uuid>/{tmp, staged-output}
    JOB_ALLOC --> PROCESSING: Module streams chunks via tmp/ & writes results to staged-output/
    PROCESSING --> PREVIEW_STAGE: Job Succeeds -> UI reads preview from staged-output/ (Read-Only)
    PREVIEW_STAGE --> COMMIT_SAVE: User clicks Save -> Collision Check -> Atomic Move/Copy to Target Path
    COMMIT_SAVE --> JOB_WIPE: Delete jobs/job-<uuid>/ recursively
    PROCESSING --> JOB_WIPE: User Cancels or Error Occurs
    PREVIEW_STAGE --> JOB_WIPE: User Discards Output or Closes Tab
    JOB_WIPE --> SESSION_END: App Closes -> Delete entire session-<uuid>/ directory
    SESSION_END --> [*]
```

### 5.1 NTFS ACL Hardening on Scratch Directories
When `StagingAndScratchService` creates `<scratch_root>\session-<uuid>`, it applies an explicit Windows `AclFileAttributeView` restricting access exclusively to the current Windows user SID (`SID_CURRENT_USER: FullControl`, removing `Users` or `Everyone` inherited read access on shared multi-user workstations).

### 5.2 Output Commit & Collision Prevention (`REQ-SAF-003`)
When committing files from `staged-output\` to the user's chosen destination directory $D$ in Stage 8 (`Save Output`):
1. Before writing any file $f$, `SafeFileAccessService` checks `Files.exists(D.resolve(f))` using atomic file creation flags (`StandardOpenOption.CREATE_NEW`).
2. If a collision is detected, the core never overwrites automatically. It presents the user with three deterministic choices:
   - **Auto-Rename (Default Recommended):** Writes `filename (1).ext`, `filename (2).ext` using `CREATE_NEW`.
   - **Choose Alternate Destination:** Opens the folder picker to select a new folder.
   - **Confirm Explicit Overwrite:** Requires an explicit confirmation checkbox (`"I understand this will permanently replace the existing file(s)"`), stages the replacement via an atomic sibling temp file `filename.ext.citcommit`, and performs `Files.move(..., ATOMIC_MOVE, REPLACE_EXISTING)` only after all bytes are flushed (`fsync`).

---

## 6. Data Directory Relocation, Schema Migration & Uninstallation

### 6.1 Live Data Directory Relocation (`REQ-OPS-002`)
Users can relocate `<data_root>` (modules & package cache) or `<scratch_root>` (temp & staging) from `Settings -> Storage Locations` (e.g., moving a 400 MB Master module store from `C:` to `D:\ConvertItStore`):
1. **Pre-Flight Check:** Verifies target path is on a local fixed NTFS/ReFS volume (not a read-only drive or non-ACL network share), verifies write permissions, and checks `AvailableFreeBytes >= CurrentDirectoryBytes * 1.15`.
2. **Active Job Barrier:** Requires zero active running jobs.
3. **Transactional Copy-Verify-Switch:**
   - Copies `<data_root>` contents to the new directory.
   - Verifies SHA-256 checksums of all copied `.citmod` packages and manifests.
   - Atomically updates `%APPDATA%\ConvertIt\storage-locations.json` to point to the new path.
   - Deletes the old `<data_root>` files only after the new pointer is verified. If interrupted at any point before pointer commit, the old directory remains 100% intact.

### 6.2 Forward Schema Migration & Rollback Backup
Every JSON file includes an integer `"schemaVersion"`. When a newer version of Convert It upgrades a schema from version $v$ to $v+1$:
1. Copies the current file to `<config_root>\backups\<filename>.v<v>.bak` before modifying it.
2. Applies deterministic pure-Java migration transformers ($v \to v+1$) and validates against the new JSON Schema.
3. If validation fails, restores the `.bak` file and falls back to safe in-memory defaults with a user notification.

### 6.3 Uninstall Preservation Behavior (`Section 4.8`)
When the user runs the Convert It Uninstaller:
1. **Always Removed Immediately:** `<install_root>` (application binaries and `jlink` runtime), `<scratch_root>` (any temporary files), and Windows Explorer shortcuts/context menu hooks.
2. **Preserved by Default (`REQ-INS-006`):** `<config_root>` (`settings.json`, `module-settings\`, and user-authored `workflows\*.citflow`) is **preserved by default** so reinstalling or upgrading never loses user preferences or custom workflow templates.
3. **Optional Clean Wipe Checkbox:** The uninstaller UI provides an explicit unchecked-by-default option: `[ ] Also remove my saved preferences, module cache, and custom workflow templates`.

---

## 7. Storage & Configuration Acceptance Criteria
- [x] Defines exact directory trees and JSON schemas for configuration, module metadata, package cache, workflows, and scratch staging.
- [x] Enforces the Zero-History Mandate (`REQ-PRV-008`) mechanically—zero MRU lists, zero file path history in `settings.json`, `.citflow`, or logs.
- [x] Specifies NTFS user-only ACL hardening and deterministic crash/startup/shutdown cleanup for `<scratch_root>` (`REQ-SAF-005`).
- [x] Defines safe output collision handling defaulting to non-destructive rename (`CREATE_NEW`) (`REQ-SAF-003`).
- [x] Specifies atomic copy-verify-switch directory relocation (`REQ-OPS-002`), schema backup/migration, and default preservation of user settings/workflows on uninstall (`REQ-INS-006`).
