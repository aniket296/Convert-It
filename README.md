# Convert It — Offline-First Windows Document Toolkit & Universal File Extractor (v1.0.0)

**Status:** Release v1.0.0 Baseline Implemented & Verified (`Docs 00–13` + `Phases Impl-1 through Impl-10` Complete)  
**License:** Apache License 2.0 ([`LICENSE`](LICENSE), [`NOTICE`](NOTICE))  
**Target Platform:** Windows 10 (22H2+) / Windows 11 (`win-x64` Tier-1 Mandatory; `win-arm64` Tier-2 Supported; 32-bit `win-x86` Formally Unsupported)  
**Technology Stack:** Java 21 LTS Headless Backend (13 JPMS Modules, Virtual Threads, Records, Sealed Hierarchies, NDJSON stdin/stdout RPC Bridge) + Python 3.10+ / **PySide6** Plain Desktop Frontend, Gradle 8.x (Kotlin DSL)  

---

## 1. Product Overview

**Convert It** is an offline-first Windows desktop application combining:
- An iLovePDF-like document and PDF toolkit (Merge, Split, Watermark, True Content Redaction, XMP/JS Sanitizer, Markdown/HTML/Text Export)
- A universal file extractor and archive workbench (`ZIP`, `7Z`, `TAR`, `GZ`, `XZ`, `ZSTD`, `RAR` extract-only, `ISO` 9660, `CAB`, `WIM`, `VHD`)
- A universal file converter governed by a strict 6-tier `SupportLevel` standard (`FULL`, `LIMITED`, `READ_ONLY`, `PARTIAL_RECOVERY`, `EXPERIMENTAL`, `UNSUPPORTED`)
- Data extraction, structured transformation, and deterministic AI-ready corpus generation (`TXT`, `CSV`, `TSV`, `JSON`, `JSONL`, `Markdown`, `XML`, `YAML`, `TOML`, `HTML`)
- Image conversion/EXIF sanitization, audio/video container remuxing, offline classical Tesseract OCR, static executable inspection (`PE`/`ELF`/`.class`), 50 GB+ seekable Hex Viewer, read-only `SQLite` database inspection, 3D mesh (`STL`/`OBJ`) & 2D `DXF`, `GeoJSON`/`KML`/`GPX`/`WKT`, `DICOM` PS3.15 Patient PHI Anonymizer, signature file carver, `SHA-256`/`SHA-512`/`SHA3-256`/`CRC32` manifests, `AES-256-GCM` `.citvault` encryption, and `.citflow` visual DAG workflows.

---

## 2. Repository Modules (`Impl-1` through `Impl-10`)

| Subproject Path | JPMS Module Name | Phase | Description |
| :--- | :--- | :--- | :--- |
| [`sdk/convertit-sdk-api`](sdk/convertit-sdk-api) | `org.convertit.sdk.api` | `Impl-1` | Core SPI contracts (`ConvertItModuleProvider`, `SupportLevel`, `OptionDescriptor<T>`, `InputSource`, `StagingOutputSink`, `TransientSecret`, `OperationResult`) |
| [`ui/convertit-ui-shell`](ui/convertit-ui-shell) | `org.convertit.ui.shell` | `Impl-2` | Headless NDJSON stdin/stdout Bridge (`HeadlessJsonBridge`), `ConvertItShellLauncher`, Operation Catalogue, 8-Stage Pipeline Controller, Declarative Option Model, Offline Help & Sanitized Diagnostics (zero Swing) |
| [`ui-python`](ui-python) | *Python / PySide6* | `Frontend` | Plain, flat Windows desktop frontend (`main.py`, `bridge/java_bridge.py`, `views/{profile_setup_view,home_view,workbench_view}.py`) + E2E bridge tests (`tests/test_e2e_bridge.py`) |
| [`core/convertit-core-services`](core/convertit-core-services) | `org.convertit.core.services` | `Impl-3` | Zero-History Storage, Atomic Relocation, Read-Only VFS, NTFS User-ACL Scratch, Zip-Slip/Bomb `GuardedStagingOutputSink`, Magic-Byte Detector & Virtual-Thread `JobOrchestratorService` |
| [`core/convertit-core-security`](core/convertit-core-security) | `org.convertit.core.security` | `Impl-4` | 4-Stage **Ed25519** `.citmod` Package & Catalogue Verifier, SHA-256 Per-Entry Validator, Key Rotation & `RevocationList` |
| [`core/convertit-worker-host`](core/convertit-worker-host) | `org.convertit.core.worker` | `Impl-4` | Lazy Module Lifecycle State Machine, `CIT1` Length-Prefixed Binary IPC over `AF_UNIX`, and `IsolatedWorkerSupervisor` Crash Containment |
| [`sdk/convertit-module-sdk-test`](sdk/convertit-module-sdk-test) | `org.convertit.sdk.test` | `Impl-4` | 7-Point Automated `ModuleContractTestHarness` required for all official modules |
| [`packaging/convertit-packaging-resolver`](packaging/convertit-packaging-resolver) | `org.convertit.packaging.resolver` | `Impl-5` | Shared Dependency DAG Resolver, Per-Volume Disk-Space Gate, Journaled Atomic Rollback Transaction Engine & In-App Module Manager |
| [`packaging/convertit-installer-bootstrapper`](packaging/convertit-installer-bootstrapper) | `org.convertit.packaging.installer` | `Impl-5` | 4-Profile Native Installer Bootstrapper (`BASIC`, `PRO`, `MASTER`, `CUSTOMIZED`), Official 34-Package Catalogue Seeder, Explorer Hooks & Clean Uninstaller |
| [`modules/convertit-modules-basic`](modules/convertit-modules-basic) | `org.convertit.modules.basic` | `Impl-6` | 4 Basic Shared Engines (`pdf`, `office`, `crypto`, `archive.native`) + 6 `BASIC` Profile Domain Modules |
| [`modules/convertit-modules-pro`](modules/convertit-modules-pro) | `org.convertit.modules.pro` | `Impl-7` | 3 Pro Shared Engines (`image`, `media.native`, `ocr.native`) + 10 `PRO` Profile Domain Modules |
| [`modules/convertit-modules-master-dev`](modules/convertit-modules-master-dev) | `org.convertit.modules.master.dev` | `Impl-8` | 4 `MASTER` Part 1 Modules (`mod.binary.inspect`, `mod.db.inspect`, `mod.dev.utilities`, `mod.archive.diskimage`) |
| [`modules/convertit-modules-master-specialist`](modules/convertit-modules-master-specialist) | `org.convertit.modules.master.specialist` | `Impl-9` | 4 `MASTER` Part 2 Specialist Modules (`mod.cad.3d`, `mod.gis.geospatial`, `mod.sci.specialist`, `mod.recovery.carver`) + 2 Opt-In `BETA` Modules |
| [`tests/convertit-release-verification`](tests/convertit-release-verification) | `org.convertit.tests.release` | `Impl-10` | Master Release v1.0.0 Verification Suite executing all 6 CI/CD Gates (Forbidden API Scan, 34-Package Ed25519 Signing, 1,000-Iteration Fuzzing, 50 GB Sparse Streaming under 1 GB Heap, and Canary Privacy Forensics Audit) |

---

## 3. Running & Verifying Locally (Windows PowerShell)

```powershell
# Launch desktop app (auto-compiles Java 21 backend, sets up .venv + PySide6, starts PySide6 frontend)
.\run-convert-it.ps1

# Clean rebuild + all 6 CI/CD Release Gates
.\run-convert-it.ps1 --rebuild --verify-release-gates

# Headless Java backend launch smoke check (30 live operations across 26 modules, zero Swing)
.\run-convert-it.ps1 --verify-launch

# End-to-End Python <-> Java NDJSON bridge integration tests
.\run-convert-it.ps1 --verify-e2e
```

---

## 4. Authoritative Technical Specification Suite (`docs/`)

All 14 architectural, requirements, security, testing, and implementation governance documents — plus the Gemini AI Agent Knowledge Transfer guide — are located in [`docs/`](docs/):
- [`docs/00-Requirements-Traceability-Matrix.md`](docs/00-Requirements-Traceability-Matrix.md)
- [`docs/01-Project-Audit-Report.md`](docs/01-Project-Audit-Report.md)
- [`docs/02-Master-Software-Requirements-Specification.md`](docs/02-Master-Software-Requirements-Specification.md)
- [`docs/03-Complete-System-Architecture.md`](docs/03-Complete-System-Architecture.md)
- [`docs/04-Core-API-and-Module-SDK-Specification.md`](docs/04-Core-API-and-Module-SDK-Specification.md)
- [`docs/05-Installer-and-Module-Management-Specification.md`](docs/05-Installer-and-Module-Management-Specification.md)
- [`docs/06-Module-Dependency-and-Compatibility-Matrix.md`](docs/06-Module-Dependency-and-Compatibility-Matrix.md)
- [`docs/07-Storage-and-Configuration-Architecture.md`](docs/07-Storage-and-Configuration-Architecture.md)
- [`docs/08-Security-and-Privacy-Architecture.md`](docs/08-Security-and-Privacy-Architecture.md)
- [`docs/09-Windows-Compatibility-and-Integration-Specification.md`](docs/09-Windows-Compatibility-and-Integration-Specification.md)
- [`docs/10-Testing-QA-and-Release-Strategy.md`](docs/10-Testing-QA-and-Release-Strategy.md)
- [`docs/11-Antigravity-Agent-Instructions.md`](docs/11-Antigravity-Agent-Instructions.md)
- [`docs/12-Implementation-Roadmap.md`](docs/12-Implementation-Roadmap.md)
- [`docs/13-Final-Consistency-Audit-and-Readiness-Report.md`](docs/13-Final-Consistency-Audit-and-Readiness-Report.md)
- [`docs/14-Gemini-AI-Agent-Knowledge-Transfer.md`](docs/14-Gemini-AI-Agent-Knowledge-Transfer.md) *(AI Agent Onboarding & Handoff Guide)*
