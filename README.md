# Convert It — Offline-First Windows Document Toolkit & Universal File Extractor

**Status:** Complete Architecture & Technical Specification Baseline (Pre-Implementation Ready)  
**License:** Apache License 2.0  
**Target Platform:** Windows 10 (22H2+) / Windows 11 (x64 Tier-1 Mandatory; ARM64 Tier-2 Supported; 32-bit x86 Formally Unsupported)  
**Technology Stack:** Java 21 LTS, JavaFX 21+, Gradle 8.x (Kotlin DSL), `jlink` / `jpackage` custom minimal runtime  

---

## 1. Product Vision

**Convert It** is an offline-first Windows desktop application combining:
- An iLovePDF-like document and PDF toolkit
- A universal file extractor and archive workbench
- A universal file converter with a realistic, testable 6-tier format support matrix (`FULL`, `LIMITED`, `READ_ONLY`, `PARTIAL_RECOVERY`, `EXPERIMENTAL`, `UNSUPPORTED`)
- Data extraction, structured transformation, and deterministic AI-ready output generation (`TXT`, `CSV`, `JSON`, `JSONL`, `Markdown`, `XML`, `YAML`, `HTML`)
- Image, audio, video, classical offline OCR, developer tools, static binary/executable inspection, database analysis, CAD/GIS/3D, scientific/medical (DICOM PHI anonymization), cryptographic, and visual DAG workflow automation tools

All extensible through independently installable, Ed25519-signed module packages (`.citmod` ZIP format) and shared core processing engines.

---

## 2. Non-Negotiable Architecture Pillars

1. **Offline-First & Strict Privacy (`REQ-PRV-001` – `REQ-PRV-007`):** All normal file processing runs 100% locally without an internet connection. Zero telemetry, zero analytics, zero external file uploads, and zero built-in or cloud AI models.
2. **Zero Persistent Operation History (`REQ-PRV-008` – `REQ-PRV-010`):** No MRU file lists, no operation logs of user filenames, no continuous folder monitoring, and zero background processes after application closure.
3. **File Safety by Default (`REQ-SAF-001` – `REQ-SAF-009`):** Original files are opened strictly `READ`-only and never overwritten automatically. Risky operations run on staged working copies with mandatory guardrails against Zip Slip, decompression bombs, XXE, and resource exhaustion.
4. **Transient Password Handling (`REQ-SAF-010`):** Passwords are held only in zeroizable memory (`TransientSecret` `char[]` / `byte[]`) for the duration of a single operation and wiped immediately in `finally` blocks.
5. **Four Unified Installation Profiles (`REQ-INS-001` – `REQ-INS-006`):** Basic, Pro, Master, and Customized profiles installing from a single unified architecture with an In-App Module Manager and crash-recoverable atomic rollback.

---

## 3. Authoritative Technical Specification Suite (`docs/`)

All 14 architectural, requirements, security, testing, and implementation governance documents are located in [`docs/`](docs/):

| Doc # | Document File | Description | Status |
| :--- | :--- | :--- | :--- |
| **Doc 0** | [`docs/00-Requirements-Traceability-Matrix.md`](docs/00-Requirements-Traceability-Matrix.md) | Authoritative Requirements Traceability Matrix (Q1–Q186 domains, contradiction resolutions, and `UDP-001`–`UDP-006` proposals) | **Complete** |
| **Doc 1** | [`docs/01-Project-Audit-Report.md`](docs/01-Project-Audit-Report.md) | Empirical repository, codebase, documentation, and missing-artifact audit report | **Complete** |
| **Doc 2** | [`docs/02-Master-Software-Requirements-Specification.md`](docs/02-Master-Software-Requirements-Specification.md) | Consolidated Master SRS (Functional, Non-Functional, Privacy, Security, UI, Installer, Modules) | **Complete** |
| **Doc 3** | [`docs/03-Complete-System-Architecture.md`](docs/03-Complete-System-Architecture.md) | 5-Layer system architecture, core services, dual-mode isolation, IPC, and application lifecycle | **Complete** |
| **Doc 4** | [`docs/04-Core-API-and-Module-SDK-Specification.md`](docs/04-Core-API-and-Module-SDK-Specification.md) | Java 21 SPI interfaces, `.citmod` manifest schema, declarative options, job/result models, and `ModuleContractTestHarness` | **Complete** |
| **Doc 5** | [`docs/05-Installer-and-Module-Management-Specification.md`](docs/05-Installer-and-Module-Management-Specification.md) | Four installation profiles, bootstrapper, dependency DAG resolver, disk-space gate, rollback journal, and Module Manager | **Complete** |
| **Doc 6** | [`docs/06-Module-Dependency-and-Compatibility-Matrix.md`](docs/06-Module-Dependency-and-Compatibility-Matrix.md) | Complete catalogue of 8 Shared Engines and 26 Domain Modules, dependencies, size tiers, and Format Support Matrix | **Complete** |
| **Doc 7** | [`docs/07-Storage-and-Configuration-Architecture.md`](docs/07-Storage-and-Configuration-Architecture.md) | AppData layout, verified package cache, NTFS user-ACL scratch staging, `.citflow` templates, relocation, and zero-history schemas | **Complete** |
| **Doc 8** | [`docs/08-Security-and-Privacy-Architecture.md`](docs/08-Security-and-Privacy-Architecture.md) | STRIDE threat model, Windows Win32 Job Object worker sandbox, Ed25519 signing/revocation, parser guardrails, and Canary Privacy Gate | **Complete** |
| **Doc 9** | [`docs/09-Windows-Compatibility-and-Integration-Specification.md`](docs/09-Windows-Compatibility-and-Integration-Specification.md) | Windows 10/11 matrix, x64/ARM64/32-bit evaluation, `jlink`/`jpackage` runtime, Per-User vs. System-Wide install, and Explorer integration | **Complete** |
| **Doc 10** | [`docs/10-Testing-QA-and-Release-Strategy.md`](docs/10-Testing-QA-and-Release-Strategy.md) | 14 testing disciplines, TestFX GUI, Jazzer fuzzing, 50 GB stress suite, format fixture corpus, and 6 CI/CD release gates | **Complete** |
| **Doc 11** | [`docs/11-Antigravity-Agent-Instructions.md`](docs/11-Antigravity-Agent-Instructions.md) | 8 specialized AI engineering agent roles, directory ownership matrix, veto authorities, and conflict resolution rules | **Complete** |
| **Doc 12** | [`docs/12-Implementation-Roadmap.md`](docs/12-Implementation-Roadmap.md) | 10-Phase incremental engineering roadmap (`Impl-1` through `Impl-10`) with prerequisites and measurable completion gates | **Complete** |
| **Doc 13** | [`docs/13-Final-Consistency-Audit-and-Readiness-Report.md`](docs/13-Final-Consistency-Audit-and-Readiness-Report.md) | 14-point cross-document consistency audit, requirements coverage verification, and implementation readiness sign-off report | **Complete** |
