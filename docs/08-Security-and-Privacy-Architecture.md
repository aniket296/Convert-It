# Document 8: Security and Privacy Architecture
**Project:** Convert It — Offline-First Windows Document Toolkit & Universal File Extractor  
**Document Version:** 1.0.0  
**Date:** 2026-11-28  
**Status:** Authoritative Security & Privacy Specification  
**Related Documents:** [`00-Requirements-Traceability-Matrix.md`](00-Requirements-Traceability-Matrix.md), [`03-Complete-System-Architecture.md`](03-Complete-System-Architecture.md), [`04-Core-API-and-Module-SDK-Specification.md`](04-Core-API-and-Module-SDK-Specification.md), [`07-Storage-and-Configuration-Architecture.md`](07-Storage-and-Configuration-Architecture.md)

---

## 1. Purpose, Scope, and Foundational Security Mandates

### 1.1 Purpose & Scope
This document defines the defensive security architecture, STRIDE threat model, trust boundaries, OS-level process sandboxing, cryptographic package and catalogue verification, key rotation/revocation protocol, hostile-input parser guardrails, transient credential handling, sanitized diagnostic export, and forensic privacy verification for **Convert It**.

### 1.2 Core Security Mandates (Prompt Sections 4.2–4.4, 6.8, Rule 7.D)
1. **A Java ClassLoader Is NEVER a Security Sandbox:** Following the deprecation and removal of `java.lang.SecurityManager` in modern Java (JEP 411 / Java 21), in-process JPMS `ModuleLayer` separation is strictly an **architectural modularity and dependency boundary**, never a hostile-code containment boundary.
2. **Real OS-Level Containment:** Any module processing complex untrusted binary structures via native libraries (`7-Zip`, `FFmpeg`, `Tesseract`, `ImageMagick`, `SQLite`/`DuckDB`) or high-risk forensic/recovery parsers (`mod-binary-inspect`, `mod-recovery-carver`) executes in an **Isolated OS Child Process** constrained by a **Windows Win32 Job Object**, restricted access tokens, and scoped filesystem handles.
3. **Never Execute Inspected User Files (`REQ-SAF-007`):** Inspecting an `.exe`, `.dll`, `.msi`, `.jar`, `.docm`, `.ps1`, or `.pdf` with embedded JavaScript/actions is 100% static byte parsing. The application never invokes `CreateProcess`, `ShellExecute`, `Runtime.exec`, or `System.load` on any user input file or extracted payload.
4. **Honest Non-Antivirus Positioning (`REQ-SAF-008`):** Convert It contains zero antivirus signatures, zero Microsoft Defender (AMSI) integrations, and explicitly informs users that structural file verification is not a malware scan.

---

## 2. Threat Model & Trust Boundaries

### 2.1 Trust Boundary Diagram

```mermaid
flowchart TB
    subgraph Untrusted["Trust Zone 0: Untrusted External Inputs"]
        U_FILES["Hostile / Malformed User Files (Zip Bombs, XXE, Malformed PDFs/PEs)"]
        U_NET["Untrusted Network Transport (MITM during Catalogue/Module Download)"]
    end

    subgraph Sandbox["Trust Zone 1: OS-Sandboxed Worker Process (Win32 Job Object)"]
        W_PROC["Isolated Worker Process (Native Engines & High-Risk Parsers)"]
        W_STG["Job-Scoped Staging Dir (<scratch>/session-id/job-id/)"]
    end

    subgraph CoreZone["Trust Zone 2: Trusted Core Host & Verified Pure-Java Modules"]
        C_HOST["ConvertIt.exe Core Orchestrator (Standard User Privilege)"]
        C_VAULT["TransientCredentialService (Zeroizable char[]/byte[] in RAM)"]
        C_MOD["Ed25519-Verified Official Pure-Java Modules (JPMS ModuleLayer)"]
    end

    subgraph OfflineRoot["Trust Zone 3: Offline Root of Trust"]
        R_KEYS["Offline Air-Gapped Release & Catalogue Signing Keys (Ed25519)"]
    end

    U_FILES -->|"Read-Only Channel + Magic-Byte & Bomb Guardrails"| W_PROC
    U_FILES -->|"Read-Only Channel + Memory/Stream Guardrails"| C_MOD
    U_NET -->|"HTTPS + Pinned Ed25519 Signature & SHA-256 Check"| C_HOST
    R_KEYS -.->|"Signs .citmod & catalogue-index.json"| C_HOST
    C_HOST <-->|"Length-Prefixed AF_UNIX IPC (Max 4MB Frame)"| W_PROC
    W_PROC -->|"Writes Only Inside"| W_STG
```

### 2.2 STRIDE Threat Analysis & Engineered Countermeasures

| Threat ID | STRIDE Category | Attack Vector | Engineered Mitigation in Convert It |
| :--- | :--- | :--- | :--- |
| **THR-01** | **Tampering / Spoofing** | Attacker compromises a download mirror or intercepts network traffic to serve a trojanized `.citmod` module or downgraded catalogue. | Detached **Ed25519 signature** (`module.sig` and `catalogue-index.sig`) verified against pinned root public keys compiled into `convertit-core`, plus monotonic `catalogueSequenceNumber` and expiration timestamp checks. |
| **THR-02** | **Tampering (Zip Slip)** | Malicious archive contains entries like `..\..\AppData\Roaming\Microsoft\Windows\Start Menu\Programs\Startup\evil.bat` or NTFS symlinks/junctions. | `StagingOutputSink` canonicalizes every target path via `stagingRoot.resolve(entry).normalize()`, asserts `normalizedPath.startsWith(stagingRoot)`, strips drive letters/UNC prefixes, blocks Windows reserved device names (`CON`, `PRN`, `AUX`, `NUL`, `COM1`–`COM9`, `LPT1`–`LPT9`), and rejects symlink escapes (`REQ-SAF-006`). |
| **THR-03** | **Denial of Service (Decompression / XML Bombs)** | 42.zip decompression bomb, deeply nested archive recursion, XML Billion Laughs (`ENTITY` expansion), or multi-GB single-line CSV crashing JVM heap. | Stream counters in `InputSource` and `StagingOutputSink` enforce hard caps (default `100:1` ratio, `10 GB` max entry, `5` nesting depth, `100,000` max entries); all XML parsers force `FEATURE_SECURE_PROCESSING` and disallow DTDs (`disallow-doctype-decl = true`). |
| **THR-04** | **Elevation of Privilege / Memory Corruption** | Crafted media file, archive, or corrupted binary triggers a buffer overflow in a native C/C++ library (`FFmpeg`, `7-Zip`, `Tesseract`) or parser infinite loop. | Native libraries run exclusively in `ISOLATED_PROCESS` workers bound to a **Windows Job Object** with hard RAM caps, no network access, no UI handles, and automatic process termination on timeout or crash. |
| **THR-05** | **Information Disclosure (Privacy / History Leak)** | Shared workstation user or forensic tool recovers processed filenames, document contents, or passwords from disk logs, crash dumps, registry, or temp folders. | Zero operation history (`REQ-PRV-008`), user-ACL-protected session scratch wiped on job close/exit (`REQ-SAF-005`), sanitized path-free in-memory diagnostic ring buffer (`REQ-PRV-007`), and `TransientSecret` `char[]` zeroization (`REQ-SAF-010`). |
| **THR-06** | **Information Disclosure (XXE / SSRF via Documents)** | Malicious `SVG`, `DOCX`, `XML`, `EPUB`, or `PDF` contains external remote URLs (`http://attacker.com/leak`) to phone home when previewed or converted. | 100% of XML/SVG/HTML/Office parsers configure a Null Entity Resolver and Zero-Network URI Resolver; isolated workers have network access blocked, and Core verifies zero outbound sockets during jobs (`REQ-PRV-002`). |

---

## 3. OS-Level Process Isolation & Native Helper Sandbox (`REQ-MOD-004`)

### 3.1 Clarifying Capability Declarations vs. OS Enforcement (Rule 7.D)
In `module-manifest.json`, the `capabilities` block (`filesystemReadSource`, `filesystemWriteStaging`, `allowNativeLibraries`, `maxMemoryMb`) is a **declarative policy input**, NOT self-enforcing security. The Core Host (`IsolatedWorkerSupervisor`) translates that policy into actual **Windows Kernel and Core API enforcement**:

| Capability Policy | Enforcement for `IN_PROCESS_JVM` (Trusted Pure-Java Only) | Enforcement for `ISOLATED_PROCESS` (Native / High-Risk Modules) |
| :--- | :--- | :--- |
| **`filesystemReadSource`** | Module only receives `InputSource` streams opened with `StandardOpenOption.READ` by Core; no raw file paths passed. | Worker process receives read-only file handles or scoped input paths; input files cannot be opened for write. |
| **`filesystemWriteStaging`** | Module can only emit outputs through `StagingOutputSink` inside `<scratch_root>\session-<id>\job-<id>\staged-output\`. | Worker's current working directory and output handle are jailed to `job-<id>\staged-output\`; Core validates all produced files before preview/commit. |
| **`maxMemoryMb`** | Tracked by `AdaptiveResourceGovernor` before scheduling job concurrency. | Enforced by the Windows Kernel via `JOB_OBJECT_LIMIT_PROCESS_MEMORY` and `JOB_OBJECT_LIMIT_JOB_MEMORY` on the Win32 Job Object. |
| **`allowNativeLibraries`** | **Hard-blocked (`false`).** JPMS `ModuleLayer` controller does not grant `enableNativeAccess` to pure-Java modules. | Permitted inside the isolated child process only for Ed25519-verified DLLs/EXEs unpacked from the module's `native/` directory. |
| **Zero Network Access** | `java.net.http` and raw socket factories are excluded from the module's JPMS `ModuleLayer` readability graph, backed by JVM `SocketPermission` / Bytecode static scan in CI (`V-SEC`). | Worker process runs with restricted environment and zero network socket endpoints; Windows Firewall / Winsock denial or loopback-only `AF_UNIX` IPC is used. |

### 3.2 Windows Job Object Configuration (Java 21 FFM API)
Using Java 21's Foreign Function & Memory (FFM) API (`java.lang.foreign.Linker`) to invoke `kernel32.dll` (`CreateJobObjectW`, `SetInformationJobObject`, `AssignProcessToJobObject`), `IsolatedWorkerSupervisor` applies the following kernel flags to every worker process:
- `JOB_OBJECT_LIMIT_KILL_ON_JOB_CLOSE` (`0x00002000`): If `ConvertIt.exe` terminates for any reason (normal exit, Task Manager kill, or JVM crash), Windows immediately terminates all child worker processes (`REQ-PRV-010`).
- `JOB_OBJECT_LIMIT_DIE_ON_UNHANDLED_EXCEPTION` (`0x00000400`): Suppresses Windows Error Reporting (WER) crash popup dialogs if a native parser segfaults on a corrupted file, returning control immediately to Convert It.
- `JOB_OBJECT_LIMIT_ACTIVE_PROCESS` (`1` or `2` when worker wraps a single native CLI tool like `ffmpeg.exe`): Prevents process spawning or fork bombs.
- `JOB_OBJECT_UILIMIT_HANDLES | JOB_OBJECT_UILIMIT_READCLIPBOARD | JOB_OBJECT_UILIMIT_WRITECLIPBOARD | JOB_OBJECT_UILIMIT_DESKTOP`: Prevents worker processes from reading/modifying the user's Windows Clipboard or interacting with other desktop windows.

### 3.3 IPC Security (`AF_UNIX` Socket Authentication)
- **Socket Location & ACL:** The `AF_UNIX` socket file `<scratch_root>\session-<uuid>\ipc\worker-<id>.sock` resides inside the session directory whose NTFS DACL permits access **only** to `SID_CURRENT_USER`.
- **One-Time Capability Handshake:** At process spawn, Core generates a 256-bit `SecureRandom` session nonce passed to the worker via an anonymous stdin pipe. The worker's very first `0x01 INIT_HANDSHAKE` frame on the `AF_UNIX` socket must present this exact 256-bit nonce within 2,000 ms, or the connection and process are terminated immediately.
- **Bounded Frame Parsing:** The IPC reader rejects any frame with `PayloadLength > 4,194,304` (4 MB) prior to buffer allocation to prevent IPC memory exhaustion.

---

## 4. Cryptographic Package Signatures, Catalogue Authenticity & Key Rotation (`REQ-MOD-002`)

### 4.1 Two-Tier Ed25519 Signing Hierarchy
Convert It uses an offline **Root Authority Key** and purpose-scoped **Operational Signing Keys** using **Ed25519 (RFC 8032)**:

```mermaid
flowchart TD
    ROOT["Offline Air-Gapped Root Key (Ed25519 Root-CA-v1 & Backup Root-CA-v2)<br/>Pinned inside convertit-core JAR"]
    KEY_MOD["Official Module Signing Key (Ed25519 ModSign-2026)<br/>Certificate signed by Root Key"]
    KEY_CAT["Official Catalogue & Revocation Signing Key (Ed25519 CatSign-2026)<br/>Certificate signed by Root Key"]

    ROOT -->|"Signs Key Certificate"| KEY_MOD
    ROOT -->|"Signs Key Certificate"| KEY_CAT
    KEY_MOD -->|"Signs META-INF/module.sig"| PKG[".citmod Package (module-manifest.json + contents.sha256)"]
    KEY_CAT -->|"Signs catalogue-index.sig"| CAT["catalogue-index.json + revocation-list.json"]
```

### 4.2 Key Rotation & Revocation Protocol
1. **Pinned Dual Root Public Keys:** `convertit-core` embeds both the primary Root Public Key (`Root-CA-v1`) and a cold-storage Backup Root Public Key (`Root-CA-v2`).
2. **Operational Key Rotation:** Module Signing Keys (`ModSign-*`) and Catalogue Signing Keys (`CatSign-*`) carry an explicit validity window and are rotated annually (or immediately upon suspected compromise) by issuing a new key certificate signed by `Root-CA-v1`.
3. **Module & Key Revocation List (`revocation-list.json`):**
   - Embedded inside the signed `catalogue-index.json` (and deployable via offline core updates) is a signed revocation block listing:
     - `revokedSigningKeyIds`: Any compromised operational key ID and its revocation cutoff timestamp.
     - `revokedModuleVersions`: Specific `<moduleId>@<version>` releases discovered to have critical security vulnerabilities, together with severity and minimum safe replacement version.
   - If an installed or cached `.citmod` matches `revokedModuleVersions`, Convert It immediately transitions the module to `DISABLED_REVOKED`, blocks its execution, and alerts the user in the Module Manager.

---

## 5. Secure Parsing & Resource Guardrails (`REQ-SAF-006`)

Every module and shared engine must enforce these concrete parser configuration rules:

| Parser Family | Mandatory Defensive Configuration |
| :--- | :--- |
| **Archive & Compression Streams (`ZIP`, `7Z`, `TAR`, `GZ`, `XZ`, `ZSTD`, `RAR`)** | 1. Wrap every entry `InputStream` in `BoundedCompressionStream` enforcing `maxExpansionRatio` (default `100:1`) and `maxEntryBytes` (default `10 GB`).<br>2. Enforce `maxTotalEntries` (default `100,000`) and `maxNestingDepth` (default `5`).<br>3. Canonicalize all entry names through `StagingOutputSink` path-traversal filter; skip/quarantine any NTFS ADS (`:` alternate data streams) or symlink escapes. |
| **XML, SVG, OOXML (`DOCX`/`XLSX`/`PPTX`), ODF & EPUB** | 1. Set `XMLConstants.FEATURE_SECURE_PROCESSING = true`.<br>2. Set `http://apache.org/xml/features/disallow-doctype-decl = true` (or for formats requiring standard DTD identifiers like EPUB/XHTML, force an empty local offline entity resolver that throws `SecurityGuardrailException` on any external URI).<br>3. Set `XMLConstants.ACCESS_EXTERNAL_DTD = ""`, `ACCESS_EXTERNAL_SCHEMA = ""`, and `ACCESS_EXTERNAL_STYLESHEET = ""`.<br>4. Strip `<script>` tags and external `xlink:href="http..."` references during SVG rendering. |
| **PDF (`engine-pdf` / PDFBox 3.x)** | 1. Use `MemoryUsageSetting.setupMixed(maxInMemoryBytes)` so large PDF stream objects spill to the scoped job scratch file rather than exhausting JVM heap.<br>2. Never execute or evaluate embedded PDF `/JavaScript`, `/JS`, `/Launch`, `/SubmitForm`, `/ImportData`, or `/URI` auto-actions.<br>3. True Redaction (`mod-pdf-security`) parses page content stream operators (`Tj`, `TJ`, `'`, `"`, `Do`), removes or clips intersecting glyph/image primitives inside the target bounding box, and rasterizes/rebuilds the region before stripping document revision history. |
| **SQLite & Databases (`engine-sqlite`)** | 1. Open SQLite files strictly with `SQLiteConfig.setReadOnly(true)` and immutable mode (`?immutable=1`) so even malformed WAL/journal files cannot trigger write operations on the source folder.<br>2. Disable `load_extension()` (`enable_load_extension(false)`) to prevent malicious SQLite databases from loading native DLLs. |

---

## 6. Sensitive Data Handling, Diagnostics & Privacy Verification

### 6.1 Transient Credentials & Cryptographic Key Lifecycle (`REQ-SAF-010`)
- Passwords entered by the user in aJavaFX `PasswordField` are extracted as a `char[]` buffer, wrapped in `TransientSecret`, and wiped from the UI control immediately after job submission.
- For file encryption (`mod-crypto-vault`), encryption keys are derived using **Argon2id** (`memory = 65536 KiB`, `iterations = 3`, `parallelism = 2`, 256-bit salt) into a `byte[32]` array that is zeroized via `Arrays.fill(key, (byte) 0)` in a `finally` block immediately after the `AES-256-GCM` or `ChaCha20-Poly1305` cipher stream closes.

### 6.2 User-Initiated Sanitized Diagnostic Export (`REQ-PRV-007`)
- Convert It maintains a bounded 2 MB **in-memory ring buffer** of operational events (app startup timing, active module IDs/versions, JVM heap metrics, error codes like `ERR_ARC_CRC_MISMATCH`).
- **Path & Filename Sanitization:** The logging API (`SanitizedLogger`) accepts only structured error codes and numeric metrics—it has no method signature accepting raw `Path` or `File` objects, and a regex scrubber redacts any `C:\...` or `\\...` patterns before inserting into the ring buffer.
- **Manual Export Only:** Diagnostics are never written to disk automatically and never transmitted over the network. If a user encounters an issue and clicks `Help -> Export Diagnostic Report...`, the UI displays the exact text of the diagnostic JSON in a preview pane first, allowing the user to inspect it before saving it via a standard Windows Save File dialog.

### 6.3 Automated Privacy & Zero-History Verification Gate (`V-SEC`)
Every CI release build runs an automated **Privacy Forensics Verification Test**:
1. Snapshots the entire Windows user profile (`%APPDATA%`, `%LOCALAPPDATA%`, `%TEMP%`, and `HKCU\Software` registry keys) before launching Convert It.
2. Launches Convert It in an isolated network-disabled sandbox (`0` network interfaces up).
3. Executes a batch of operations across uniquely named canary files (e.g., `CANARY_SECRET_FILENAME_99481.pdf` encrypted with password `CANARY_PWD_88271` containing body text `CANARY_BODY_PAYLOAD_77162`).
4. Closes Convert It normally (and tests a second run with a simulated `taskkill /F` crash followed by startup cleanup).
5. Scans 100% of remaining files in `%APPDATA%`, `%LOCALAPPDATA%`, `%TEMP%`, and the Registry for the canary substrings (`CANARY_SECRET_FILENAME_99481`, `CANARY_PWD_88271`, `CANARY_BODY_PAYLOAD_77162`, and the file's SHA-256 hex string).
6. **Pass Criterion:** **Zero matches** found anywhere outside the explicitly saved target output directory.

---

## 7. Security & Privacy Acceptance Criteria
- [x] Explicitly states that Java ClassLoaders are not a security sandbox and defines OS-level Windows Job Object process isolation for native and high-risk modules.
- [x] Completes a STRIDE threat model covering package tampering, Zip Slip, decompression/XML bombs, native parser crashes, history leaks, and XXE/SSRF.
- [x] Defines the two-tier Ed25519 package & catalogue signing hierarchy, key rotation, and `revocation-list.json` enforcement (`REQ-MOD-002`).
- [x] Specifies concrete parser hardening rules for Archives, XML/OOXML/SVG, PDF, and SQLite (`REQ-SAF-006`, `REQ-SAF-007`).
- [x] Defines `TransientSecret` zeroization (`REQ-SAF-010`), manual previewable diagnostic export (`REQ-PRV-007`), and the automated Canary Privacy Forensics Verification Gate (`REQ-PRV-008`).
