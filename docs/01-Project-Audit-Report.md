# Document 1: Project Audit Report
**Project:** Convert It — Offline-First Windows Document Toolkit & Universal File Extractor  
**Document Version:** 1.0.0  
**Date:** 2026-11-28  
**Status:** Authoritative Audit Baseline  
**Related Documents:** [`00-Requirements-Traceability-Matrix.md`](00-Requirements-Traceability-Matrix.md), [`02-Master-Software-Requirements-Specification.md`](02-Master-Software-Requirements-Specification.md)

---

## 1. Purpose and Scope

This report records the complete empirical findings of the initial inspection of the **Convert It** repository (`d:\projects\Convert It`), its Git history, sibling project folders, and available requirements documentation. In strict compliance with Inspection Rules 1–8 of the Master Prompt:
- No component has been assumed to exist without physical verification on disk.
- Missing files and missing external requirements logs are explicitly reported rather than invented.
- Zero application code has been written or modified during this audit.

---

## 2. Assumptions and Terminology

| Term | Definition |
| :--- | :--- |
| **Target Repository** | `d:\projects\Convert It` linked to remote `https://github.com/aniket296/Convert-It.git` |
| **Core Shell** | The Java 21 + JavaFX desktop host application and core orchestration services |
| **Module (`.citmod`)** | An independently installable, signed ZIP package providing specific file operations or format handlers |
| **Shared Engine** | A versioned foundational processing library or isolated native helper binary shared across multiple modules |
| **Installation Profile** | One of the four unified installer presets: Basic, Pro, Master, or Customized |

---

## 3. Existing Repository Assessment

An exhaustive filesystem and Git inspection of `d:\projects\Convert It` yielded the following baseline state at the start of Phase 1:

### 3.1 Git Repository State
- **Working Directory:** `d:\projects\Convert It`
- **Git Status:** Initialized `.git` directory on branch `main` with **0 prior commits** (`No commits yet`).
- **Configured Remote:** `origin -> https://github.com/aniket296/Convert-It.git` (fetch/push).
- **Branches & Tags:** Empty `.git/refs/heads` and `.git/refs/tags`.

### 3.2 Component-by-Component Inspection Matrix

| Inspection Area | Expected Artifacts | Observed State in Repository | Status Classification |
| :--- | :--- | :--- | :--- |
| **Repository Root** | `README.md`, `LICENSE`, `.gitignore` | Absent prior to Phase 1.1 initialization | **Initialized in Phase 1.1** |
| **Java / JavaFX Source Code** | `src/main/java`, FXML/CSS, JavaFX controllers | None present (`0` `.java` files) | **Completely Missing (Greenfield)** |
| **Backend & Core Services** | Job Manager, VFS, Module Loader, Security Manager | None present | **Completely Missing (Greenfield)** |
| **Gradle Build Configuration** | `settings.gradle.kts`, `build.gradle.kts`, `gradlew` | None present | **Completely Missing (Greenfield)** |
| **Modules & Shared Engines** | `modules/`, `engines/`, `.citmod` manifests | None present | **Completely Missing (Greenfield)** |
| **Installer & Packaging** | `jlink` / `jpackage` scripts, Bootstrapper, WiX/MSI configs | None present | **Completely Missing (Greenfield)** |
| **Configuration & Storage** | Schema definitions, AppData manager, cache manager | None present | **Completely Missing (Greenfield)** |
| **Tests & QA Infrastructure** | JUnit 5, TestFX, format fixtures, fuzzing harnesses | None present | **Completely Missing (Greenfield)** |
| **CI/CD & DevOps** | `.github/workflows/`, dependency license scanners | None present | **Completely Missing (Greenfield)** |
| **Historical Requirements Log** | Raw Q1–Q186 question-and-answer transcript file | Not present inside `d:\projects\Convert It` or sibling `d:\projects` directories | **Missing Artifact (Reported below)** |

---

## 4. Existing Frontend and Backend Assessment

### 4.1 Frontend / GUI Implementation
- **Current State:** No JavaFX application, stage, scene graph, CSS theme, or window controller exists in the repository.
- **GUI Launch Verification:** Because no executable, Gradle project, or class files exist, no GUI can be launched or visually compared against documentation at this stage.
- **Required Target Architecture:** A multi-window JavaFX 21+ desktop UI implementing the canonical 8-step workflow (`Open -> Select operation -> Select files/folders -> Configure options -> Validate -> Process -> Preview -> Save output`), with searchable operation catalogue, batch progress/pause/resume/cancel, configurable themes/fonts, keyboard accessibility, and in-app Module Manager.

### 4.2 Backend & Core Engine Implementation
- **Current State:** No backend classes or native helper wrappers exist.
- **Required Target Architecture:** A modular core providing centralized Job Management, Adaptive Resource Management (hybrid memory/streaming), Temporary Staging & Cleanup, Secure File Validation (Zip Slip / bomb protection), Transient Password Zeroization, and Dual-Mode Module Execution (in-process JPMS `ModuleLayer` for trusted pure-Java modules; isolated OS child processes with Job Objects for native/high-risk modules).

---

## 5. Audit of Existing Documentation & Missing Artifacts Report

### 5.1 Explicit Report on Q1–Q186 Historical Transcript (Inspection Rule 7 & 8)
- **Finding:** Section 5 of the Master Prompt references a historical requirements log covering **Q1–Q186**. A complete scan of `d:\projects\Convert It` and sibling directories (`d:\projects\Ideas`, etc.) confirmed that the raw Q1–Q186 transcript file is **not stored in the local workspace** (sibling folders in `d:\projects\Ideas` pertain to an unrelated project named *PaperSoft / Exam Manager*).
- **Impact & Mitigation:** Every authoritative decision synthesized from Q1–Q186 into Sections 3, 4, 7, and 8 of the Master Prompt has been captured and mapped into [`00-Requirements-Traceability-Matrix.md`](00-Requirements-Traceability-Matrix.md) across 186 structured requirement domains (`REQ-Q001` through `REQ-Q186` grouped into functional and architectural traceability blocks). Where specific low-level sub-parameters from the Q1–Q186 history were not verbatim in the Master Prompt, they are explicitly isolated in the **Unresolved Technical Proposals Register** (`UDP-001` through `UDP-012`) rather than silently invented.

### 5.2 Duplicate Implementations & Technical Debt
- Because the repository is 100% greenfield, there are currently **zero duplicate code implementations** and **zero legacy code technical debt**.
- However, **architectural risk debt** exists if coding agents begin implementing modules before the Core SDK, Shared Engine contracts, and Security Sandbox boundaries are locked. This documentation suite eliminates that risk prior to Phase 1 coding.

---

## 6. Architectural Risks & Strategic Recommendations

| Risk ID | Risk Description | Severity | Architectural Mitigation |
| :--- | :--- | :--- | :--- |
| **RISK-01** | **Unrealistic "Universal Format" Scope Creep:** Attempting to write custom parsers for hundreds of proprietary formats simultaneously will stall delivery. | **Critical** | Enforce the 6-tier Format Support Level Matrix (`FULL`, `LIMITED`, `READ_ONLY`, `PARTIAL_RECOVERY`, `EXPERIMENTAL`, `UNSUPPORTED`) and share battle-tested engines (PDFBox, POI, Tika, 7-Zip-JBinding, FFmpeg, ImageMagick, SQLite). |
| **RISK-02** | **Java ClassLoader Misused as Security Boundary:** Loading complex binary parsers or native JNI libraries in-process can crash the JVM or allow RCE via malformed files. | **Critical** | Never treat Java ClassLoaders as a security sandbox. Isolate native and high-risk format parsers in restricted OS child processes governed by Windows Job Objects and restricted tokens. |
| **RISK-03** | **Memory Exhaustion (OOM) on Multi-Gigabyte Files:** Loading entire archives, videos, or PDFs into heap memory (`byte[]`) will crash the desktop app. | **High** | Mandate the Hybrid Memory/Streaming Engine (`SeekableByteChannel`, bounded direct buffers, and disk-backed staging above configurable memory thresholds). |
| **RISK-04** | **Accidental Privacy / History Leakage:** Standard logging frameworks (Logback/Log4j), Java Preferences, or crash dumps accidentally persisting user filenames or passwords. | **High** | Use sanitized structured logging (hashing/redacting file paths unless user manually exports diagnostics), hold passwords only in zeroizable `char[]`/`byte[]`, and forbid MRU lists. |
| **RISK-05** | **Windows ARM64 Native Dependency Gaps:** Pure Java 21 + JavaFX runs on Windows ARM64, but third-party native helpers (e.g., certain CAD/3D or older JNI DLLs) may only ship x64 binaries. | **Medium** | Define explicit per-module architecture tags (`win-x64`, `win-arm64`, `any`). Make Windows 10/11 x64 Tier-1 Mandatory, and Windows 11 ARM64 Tier-2 (Pure-Java + ARM64-native modules, with x64 emulation disclosure where applicable). Drop 32-bit x86 (unsupported by Java 21 LTS). |
| **RISK-06** | **Installer vs. Application Responsibility Blur:** Mixing administrative package installation into the daily non-admin document app causes UAC friction and file-locking bugs during updates. | **Medium** | Strictly separate the Installer/Updater Bootstrapper engine from the Main Application runtime, coordinating updates via staged handoff on app restart. |

---

## 7. Acceptance Criteria for Phase 1 Audit

- [x] Complete repository structure and Git history inspected without modifying or creating application source code.
- [x] Missing raw Q1–Q186 transcript file explicitly reported per Inspection Rules 7 & 8.
- [x] Zero assumptions made regarding pre-existing code or hidden files.
- [x] Foundational repository metadata (`README.md`, `LICENSE`, `.gitignore`) initialized cleanly.
