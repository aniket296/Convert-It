# Document 11: Antigravity Agent Instructions
**Project:** Convert It — Offline-First Windows Document Toolkit & Universal File Extractor  
**Document Version:** 1.0.0  
**Date:** 2026-11-28  
**Status:** Authoritative Multi-Agent Engineering Governance Specification  
**Related Documents:** [`00-Requirements-Traceability-Matrix.md`](00-Requirements-Traceability-Matrix.md), [`03-Complete-System-Architecture.md`](03-Complete-System-Architecture.md), [`04-Core-API-and-Module-SDK-Specification.md`](04-Core-API-and-Module-SDK-Specification.md), [`10-Testing-QA-and-Release-Strategy.md`](04-Core-API-and-Module-SDK-Specification.md), [`12-Implementation-Roadmap.md`](12-Implementation-Roadmap.md)

---

## 1. Purpose, Scope, and Multi-Agent Operating Model

### 1.1 Purpose & Scope
Per Section 4.1 (`"Development: Multiple specialized AI agents coordinated by one primary implementation agent"`) and Section 6.11 of the Master Prompt, this document defines the exact roles, directory/package ownership boundaries, integration protocols, mandatory review gates, conflict resolution hierarchy, and testing/reporting obligations for the **8 Specialized Antigravity Engineering Agents** that will implement **Convert It** during future implementation phases.

### 1.2 Golden Rules for All Coding Agents
1. **Specification Supremacy:** No agent may deviate from `Documents 00–12` or silently implement an unapproved proposal (`UDP-001` – `UDP-006`) without explicit user sign-off recorded by the Architecture Agent.
2. **Non-Negotiable Privacy & Safety Invariants:** Every agent is bound by the project's hard constraints: **100% offline processing**, **zero telemetry**, **zero AI models**, **zero persistent operation history**, **zero automatic file overwrite**, **zero printing code**, **zero password storage**, and **zero lingering processes after exit**.
3. **Phased User-Approved Execution:** The Primary Implementation Agent must execute work strictly phase-by-phase according to `Document 12: Implementation Roadmap`, pausing for user review and an explicit **"proceed"** command between phases.

---

## 2. Multi-Agent Topology & Coordination Flow

```mermaid
flowchart TB
    USER(("Project Owner / User"))
    AGT_PRI["1. Primary Implementation Agent<br/>(Lead Coordinator, Integrator & Release Gatekeeper)"]

    subgraph AdvisoryAndGovernance["Architecture, Security & Quality Gatekeepers"]
        AGT_ARC["2. Architecture Agent<br/>(Core SPI Contracts, JPMS Boundaries & ADR Owner)"]
        AGT_SEC["7. Security Review Agent<br/>(Win32 Job Objects, Ed25519, Parser Guardrails & Zero-History Audit)"]
        AGT_TST["6. Testing & QA Agent<br/>(Contract Harness, Fixtures, TestFX, Fuzzing & CI Gates)"]
        AGT_DOC["8. Documentation Agent<br/>(Offline Help, Javadocs, Support Matrix & Release Notes)"]
    end

    subgraph ExecutionBuilders["Domain Implementation Agents"]
        AGT_BAK["3. Backend, Core Services & Modules Agent<br/>(Layer 2 Services, Shared Engines & Domain Modules)"]
        AGT_FRN["4. Frontend & JavaFX UI Agent<br/>(Layer 1 Multi-Window Shell, 8-Stage Pipeline & Module Manager UI)"]
        AGT_INS["5. Installer & Windows Integration Agent<br/>(jlink/jpackage, 4-Profile Bootstrapper, DAG Resolver & Explorer Hooks)"]
    end

    USER <-->|"Phased Approval ('proceed')"| AGT_PRI
    AGT_PRI --> AGT_ARC
    AGT_PRI --> AGT_BAK
    AGT_PRI --> AGT_FRN
    AGT_PRI --> AGT_INS
    AGT_BAK --> AGT_TST
    AGT_FRN --> AGT_TST
    AGT_INS --> AGT_TST
    AGT_TST --> AGT_SEC
    AGT_SEC --> AGT_DOC
    AGT_DOC --> AGT_PRI
```

---

## 3. Agent Role Specifications & Responsibility Boundaries

### 3.1 Agent 1: Primary Implementation Agent (`AGT-PRIMARY`)
- **Mission:** Orchestrates the end-to-end engineering lifecycle across all implementation phases (`Doc 12`), delegates work packages to specialist agents, owns the root Gradle multi-project configuration (`settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`), merges verified branches/subtasks, and communicates phase status to the User.
- **Exclusive Ownership:**
  - Root build scripts, `.vscode/` workspace configs, CI/CD workflow definitions (`.github/workflows/`), and cross-module integration wiring.
- **Hard Prohibitions:** Must never bypass a failed gate from `AGT-TESTING` or a security veto from `AGT-SECURITY`, and must never advance to Phase $N+1$ without the User's explicit `"proceed"`.

### 3.2 Agent 2: Architecture Agent (`AGT-ARCH`)
- **Mission:** Custodianship of `convertit-sdk-api` (`Doc 4`), JPMS `module-info.java` dependency graphs, `module-manifest.json` JSON schemas, and the Requirements Traceability Matrix (`Doc 0`).
- **Exclusive Ownership:**
  - `sdk/convertit-sdk-api/**` (all public SPI interfaces, records, and sealed classes).
  - Architectural Decision Records (`docs/adr/`) and contract compatibility checks.
- **Hard Prohibitions:** No other agent (`AGT-BACKEND`, `AGT-FRONTEND`, `AGT-INSTALLER`) is permitted to modify public interfaces inside `org.convertit.sdk.api.*` without an approved change request from `AGT-ARCH`.

### 3.3 Agent 3: Backend, Core Services & Modules Agent (`AGT-BACKEND`)
- **Mission:** Implements Layer 2 Core Services (`JobOrchestratorService`, `AdaptiveResourceGovernor`, `SafeFileAccessService`, `StagingAndScratchService`, `FormatDetectionService`), Layer 3 Execution Substrate (`ModuleLayer` loader & `IsolatedWorkerSupervisor` IPC), Layer 4 Shared Processing Engines (`org.convertit.engine.*`), and the 26 Official Domain Modules (`org.convertit.mod.*`).
- **Exclusive Ownership:**
  - `core/convertit-core-services/**`
  - `core/convertit-worker-host/**`
  - `engines/engine-*/**`
  - `modules/mod-*/**`
- **Hard Prohibitions:**
  - Must **never** import `javafx.*` inside `core-services`, `engines`, or `modules`.
  - Must **never** open input files with write permissions or write output files outside `StagingOutputSink`.
  - Must **never** load native libraries (`JNI`/FFM) inside an `IN_PROCESS_JVM` module.

### 3.4 Agent 4: Frontend & JavaFX UI Agent (`AGT-FRONTEND`)
- **Mission:** Implements the Layer 1 JavaFX 21+ desktop presentation shell, including the Multi-Window Workspace Manager, Searchable Operation Catalogue, 8-Stage Operation Pipeline UI, Declarative Option Renderer (auto-generating controls from `OptionDescriptor<T>`), Read-Only Staging Preview Pane, Visual Workflow DAG Designer UI, In-App Module Manager UI, Theme/Font/Accessibility switcher, and Skippable Onboarding.
- **Exclusive Ownership:**
  - `ui/convertit-ui-shell/**`
  - `ui/convertit-ui-components/**`
  - `ui/convertit-ui-themes/**`
- **Hard Prohibitions:**
  - Must **never** perform file I/O, archive extraction, format parsing, or cryptographic hashing on the JavaFX Application Thread (`NFR-PERF-01`).
  - Must **never** extract a password from a JavaFX control as a `java.lang.String` (must read `char[]` directly into `TransientSecret` and clear the UI field, `REQ-SAF-010`).
  - Must **never** create a "Recent Files" list or persist last-used input/output paths (`REQ-PRV-008`).
  - Must **never** add any printing buttons or `javafx.print` references (`REQ-GUI-010`).

### 3.5 Agent 5: Installer & Windows Integration Agent (`AGT-INSTALLER`)
- **Mission:** Implements the custom `jlink` runtime generator, `jpackage` launcher configuration (`ConvertIt.exe`), the 4-Profile Native Installer Bootstrapper (`ConvertItSetup.exe` supporting Basic, Pro, Master, Customized), the shared `ModuleDependencyResolver`, transactional package installer & rollback recovery engine, Windows Explorer context menu / `Send To` / `Open With` / `.citflow` shell integrations, and the clean Uninstaller.
- **Exclusive Ownership:**
  - `packaging/convertit-packaging-resolver/**`
  - `packaging/convertit-installer-bootstrapper/**`
  - `packaging/convertit-windows-shell/**`
  - `gradle/plugins/module-packaging-plugin/**`
- **Hard Prohibitions:**
  - Must **never** allow `Master` profile to silently select `BETA` or `DEV_PREVIEW` modules (`REQ-INS-002`).
  - Must **never** allow profile transitions to silently delete modules with `installOrigin == "USER_MANUAL"` (`REQ-INS-005`).
  - Must **never** require UAC administrator elevation for daily launches of `ConvertIt.exe` or for Per-User installations (`Doc 9 Section 4`).

### 3.6 Agent 6: Testing & QA Agent (`AGT-TESTING`)
- **Mission:** Builds and maintains `convertit-module-sdk-test` (`ModuleContractTestHarness`), the 4-category Format Fixture Corpus (`valid`, `edge-cases`, `corrupted`, `hostile`), TestFX GUI automation tests, Jazzer fuzzing harnesses, Large-File 1 GB-heap streaming benchmarks, and Windows VM installer/rollback test scripts.
- **Exclusive Ownership:**
  - `sdk/convertit-module-sdk-test/**`
  - `test-fixtures/**`
  - `tests/convertit-e2e-tests/**`
  - `tests/convertit-gui-tests/**`
  - `tests/convertit-stress-tests/**`
- **Authority:** Holds an automatic **Build Veto** if any module fails `ModuleContractTestHarness`, if core test coverage drops below $85\%$, or if any format operation lacks its required 3 test fixtures (valid, edge-case, corrupted).

### 3.7 Agent 7: Security Review Agent (`AGT-SECURITY`)
- **Mission:** Implements and audits the Ed25519 package & catalogue signature verifier (`PackageVerifier`), key rotation/revocation checks, Windows Win32 Job Object FFM sandbox bindings, `AF_UNIX` IPC nonce authentication, `StagingOutputSink` Zip-Slip/decompression-bomb guardrails, Forbidden API bytecode scanner, Apache 2.0 third-party dependency license scanner, and the Canary Privacy Forensics Gate.
- **Exclusive Ownership:**
  - `core/convertit-core-security/**`
  - `tests/convertit-security-forensics/**`
- **Authority:** Holds an absolute **Security & Privacy Veto** over any code merge or release package. Any violation of `REQ-PRV-001` through `REQ-PRV-010` or `REQ-SAF-001` through `REQ-SAF-010` blocks phase completion immediately.

### 3.8 Agent 8: Documentation Agent (`AGT-DOCS`)
- **Mission:** Authors and verifies offline contextual operation help files (`resources/docs/help-en.md` inside every `.citmod`), Module SDK developer guides, Javadoc completeness on `convertit-sdk-api`, UI support-level limitation disclosures (`Doc 6 Section 6`), and kept-up-to-date traceability in `Doc 0`.
- **Exclusive Ownership:**
  - `docs/**`
  - `modules/*/src/main/resources/docs/**`

---

## 4. Directory & Package Ownership Matrix

| Repository Path | Owner Agent | Allowed Reviewers / Collaborators | Access Rule for Other Agents |
| :--- | :--- | :--- | :--- |
| `settings.gradle.kts`, `build.gradle.kts`, `gradle/**` | `AGT-PRIMARY` | `AGT-ARCH`, `AGT-INSTALLER`, `AGT-SECURITY` | Read-Only (Request dependency additions via `AGT-PRIMARY` + `AGT-SECURITY` license check) |
| `sdk/convertit-sdk-api/**` | `AGT-ARCH` | `AGT-PRIMARY`, `AGT-SECURITY` | Read-Only (Immutable SPI contract during phase execution) |
| `sdk/convertit-module-sdk-test/**` | `AGT-TESTING` | `AGT-ARCH`, `AGT-SECURITY` | Read-Only (Extended by all `modules/mod-*` test suites) |
| `core/convertit-core-security/**` | `AGT-SECURITY` | `AGT-ARCH`, `AGT-BACKEND` | Read-Only |
| `core/convertit-core-services/**`, `core/convertit-worker-host/**` | `AGT-BACKEND` | `AGT-ARCH`, `AGT-SECURITY`, `AGT-TESTING` | Read-Only |
| `engines/engine-*/**`, `modules/mod-*/**` | `AGT-BACKEND` | `AGT-TESTING`, `AGT-SECURITY`, `AGT-DOCS` | Read-Only |
| `ui/convertit-ui-*/**` | `AGT-FRONTEND` | `AGT-ARCH`, `AGT-TESTING` | Read-Only |
| `packaging/**` | `AGT-INSTALLER` | `AGT-PRIMARY`, `AGT-SECURITY`, `AGT-TESTING` | Read-Only |
| `tests/**`, `test-fixtures/**` | `AGT-TESTING` | `AGT-SECURITY` | Append fixtures only via `AGT-TESTING` review |
| `docs/**` | `AGT-DOCS` | `AGT-ARCH`, `AGT-PRIMARY` | Read-Only |

---

## 5. Inter-Agent Handoff, Review & Conflict Resolution Protocol

### 5.1 Mandatory 5-Step Subtask Completion Protocol
Before any implementation sub-phase can be marked complete by `AGT-PRIMARY`:
1. **Contract Check (`AGT-ARCH`):** Verifies zero unauthorized changes to `convertit-sdk-api` and 100% JPMS module encapsulation.
2. **Implementation Build (`AGT-BACKEND` / `AGT-FRONTEND` / `AGT-INSTALLER`):** Compiles cleanly under Java 21 LTS (`--release 21 -Werror`) with zero compiler warnings.
3. **Automated QA Verification (`AGT-TESTING`):** Executes unit, integration, TestFX GUI, and `ModuleContractTestHarness` suites with 100% pass rate.
4. **Security & Privacy Sign-Off (`AGT-SECURITY`):** Runs Forbidden API bytecode check, license compliance check, hostile-input guardrail test, and Canary Zero-History scan.
5. **Documentation & Traceability Sync (`AGT-DOCS`):** Updates offline operation help, limitation badges, and marks the corresponding `REQ-*` status in `00-Requirements-Traceability-Matrix.md`.

### 5.2 Conflict Resolution Hierarchy
If two agents disagree on an implementation detail:
1. **Level 1 (Requirements & Privacy/Security Conflict):** `Document 00 (RTM)`, `Document 02 (SRS)`, and `Document 08 (Security & Privacy)` always win. `AGT-SECURITY` has final authority on any privacy, history, or sandbox boundary question.
2. **Level 2 (API & Boundary Conflict):** `Document 03 (Architecture)` and `Document 04 (Core API & SDK)` govern. `AGT-ARCH` arbitrates interface design disputes between `AGT-BACKEND`, `AGT-FRONTEND`, and `AGT-INSTALLER`.
3. **Level 3 (Unresolved Product / UX Ambiguity):** If a conflict touches an unresolved decision or requires a trade-off not covered by the specifications, `AGT-PRIMARY` halts on that item, records it in the Unresolved Proposals Register, and escalates a concise question to the **User** rather than guessing.

---

## 6. Agent Instructions Acceptance Criteria
- [x] Defines all 8 specialized agent roles (`Primary`, `Architecture`, `Backend`, `Frontend`, `Installer`, `Testing`, `Security Review`, `Documentation`).
- [x] Establishes strict directory and package ownership boundaries so parallel agents never clobber each other's files.
- [x] Codifies veto powers for `AGT-SECURITY` (privacy/zero-history/sandboxing) and `AGT-TESTING` (contract harness/coverage).
- [x] Defines a deterministic 5-step verification handoff and 3-tier conflict resolution protocol.
