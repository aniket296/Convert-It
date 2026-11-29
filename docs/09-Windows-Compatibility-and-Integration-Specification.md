# Document 9: Windows Compatibility and Integration Specification
**Project:** Convert It — Offline-First Windows Document Toolkit & Universal File Extractor  
**Document Version:** 1.0.0  
**Date:** 2026-11-28  
**Status:** Authoritative Platform & OS Integration Specification  
**Related Documents:** [`00-Requirements-Traceability-Matrix.md`](00-Requirements-Traceability-Matrix.md), [`03-Complete-System-Architecture.md`](03-Complete-System-Architecture.md), [`05-Installer-and-Module-Management-Specification.md`](05-Installer-and-Module-Management-Specification.md), [`06-Module-Dependency-and-Compatibility-Matrix.md`](06-Module-Dependency-and-Compatibility-Matrix.md)

---

## 1. Purpose and Scope

This document defines the supported Windows operating system versions, CPU architecture feasibility evaluation (`x64`, `ARM64`, and `32-bit x86`), custom Java 21 + JavaFX runtime packaging (`jlink` / `jpackage`), Per-User vs. System-Wide installation privilege boundaries, Windows Explorer shell integration (Context Menu, `Open With`, `Send To`, File Associations), uninstallation and upgrade behavior, and Windows OS compatibility testing matrices for **Convert It**.

---

## 2. Supported Windows Versions & Architecture Matrix (`REQ-FND-001`, `REQ-FND-007`)

### 2.1 Operating System Version Support Matrix

| Windows Version | Minimum Build / Update | Support Status | Technical Rationale |
| :--- | :--- | :--- | :--- |
| **Windows 11 (22H2, 23H2, 24H2+)** | Build `22621+` | **Tier-1 Fully Supported** | Primary desktop target; supports modern Win32 Job Objects, `AF_UNIX` domain sockets, Direct3D 11+ JavaFX hardware rendering, and Windows 11 Explorer shell integration. |
| **Windows 10 (22H2)** | Build `19045+` | **Tier-1 Fully Supported** | Mainstream enterprise/consumer Windows 10 baseline; fully supports `AF_UNIX` (`java.net.UnixDomainSocketAddress` requires build `17063+`), per-monitor DPI scaling v2, and all JDK 21 Win32 APIs. |
| **Windows 10 LTSC (2019 / 2021)** | Build `17763+` / `19044+` | **Tier-2 Compatible** | Meets `AF_UNIX` and JDK 21 kernel requirements (`17763+`). |
| **Windows 7 / 8 / 8.1 / Win 10 < 1809** | Builds `< 17763` | **Formally Unsupported** | OpenJDK 21 and modern JavaFX no longer support Windows 7/8, and builds prior to 1809 lack full `AF_UNIX` domain socket semantics. |

### 2.2 CPU Architecture Feasibility Evaluation (Prompt Section 4.1)

Per Section 4.1 (*"Evaluate the actual feasibility of Windows x64, ARM64 and 32-bit support. Do not promise unsupported architectures"*):

| Architecture | Identifier | Official Support Level | Detailed Engineering Feasibility & Dependency Audit |
| :--- | :--- | :--- | :--- |
| **64-bit x86_64 (Intel / AMD)** | `win-x64` | **Tier-1 Mandatory (100% of Modules)** | Full native support across OpenJDK 21 LTS, OpenJFX 21+, `jlink`/`jpackage`, and 100% of native isolated worker engines (`7-Zip x64`, `FFmpeg x64`, `Tesseract x64`, `SQLite/DuckDB x64`). |
| **64-bit ARM64 (Snapdragon X / Windows on ARM)** | `win-arm64` | **Tier-2 Supported (Native Core + Compatible Modules)** | **Feasibility:** OpenJDK 21 LTS (JEP 388) and OpenJFX 21+ ship official native `windows-aarch64` builds. All 17 pure-Java modules and shared engines run **100% natively on `win-arm64`**. Native workers (`7-Zip`, `FFmpeg`, `Tesseract`, `SQLite`) also compile natively for `win-arm64` (or execute transparently under Windows 11 ARM64 Prism x64 emulation if a specialist third-party native DLL only ships `win-x64`). Every `.citmod` manifest explicitly declares `"supportedArchitectures": ["win-x64", "win-arm64"]` or `["win-x64"]`. |
| **32-bit x86 (ia32)** | `win-x86` | **Formally Unsupported** | **Feasibility:** OpenJDK 21 LTS formally deprecated and removed the Windows 32-bit x86 port (**JEP 449 / JEP 479**), and OpenJFX 21+ no longer publishes 32-bit Windows native libraries.Furthermore, a 2 GB 32-bit virtual address space cannot reliably host a JVM heap alongside multi-hundred-MB document processing buffers. Therefore, 32-bit Windows is **explicitly unsupported** and blocked at installer pre-flight. |

---

## 3. Custom Runtime Packaging (`jlink` & `jpackage`) (`REQ-FND-006`)

Convert It does not rely on any system-installed `JAVA_HOME` or pre-existing JRE on the user's computer.

### 3.1 Minimal Custom `jlink` Runtime Image
During the Gradle release build, `jlink` constructs a stripped, self-contained Java 21 + JavaFX 21 runtime containing **only** the required platform modules:
- **Included JDK/JavaFX Modules:**
  - `java.base`, `java.logging`, `java.xml`, `java.sql`, `java.desktop` (required by ImageIO/AWT bridge), `java.naming`, `java.management` (for `MemoryMXBean` in `AdaptiveResourceGovernor`), `jdk.crypto.ec`, `jdk.charsets`, `jdk.zipfs`
  - `javafx.base`, `javafx.graphics`, `javafx.controls` (explicitly **excluding** `javafx.web` / WebKit and excluding `javafx.media` to save ~60 MB of attack surface and footprint).
- **`jlink` Optimization Flags:**
  `--strip-debug --no-man-pages --no-header-files --compress=zip-6`
- **Resulting Runtime Footprint:** ~55–68 MB unpacked on disk.

### 3.2 Native Windows Launcher (`jpackage` Configuration)
`jpackage` generates the native Windows PE executable `ConvertIt.exe` embedded with:
- Application Icon (`.ico` multi-resolution 16x16 to 256x256), Version Resource metadata, and Apache-2.0 copyright header.
- Embedded Windows Application Manifest (`ConvertIt.exe.manifest`) declaring:
  - `asInvoker` execution level (never prompts for UAC elevation when launching the main app).
  - `PerMonitorV2` HiDPI awareness (`<dpiAwareness>PerMonitorV2</dpiAwareness>`) for crisp rendering across mixed 100%/150%/200% 4K monitors.
  - Long Path Awareness (`<longPathAware>true</longPathAware>`) enabling NTFS paths beyond 260 characters (`MAX_PATH`) when enabled in Windows 10/11.
- Default JVM Launch Arguments:
  - `-XX:+UseG1GC -XX:MaxGCPauseMillis=50 -XX:+UseStringDeduplication`
  - `-Dprism.order=d3d,sw` (Direct3D hardware acceleration with automatic software fallback)
  - `--enable-native-access=org.convertit.core` (scoped strictly to the Core Host for Win32 Job Object FFM calls).

---

## 4. Installation Privileges: Per-User vs. System-Wide (`REQ-INS-001`)

The Installer (`ConvertItSetup.exe`) supports both enterprise/multi-user machines and non-admin standard user accounts:

| Dimension | Mode 1: Per-User Installation (Default for Standard Users) | Mode 2: System-Wide Installation (Admin / Enterprise) |
| :--- | :--- | :--- |
| **UAC Elevation Required?** | **No** (`asInvoker`). Any non-admin user can install and update. | **Yes** (`requireAdministrator` prompt during installer/core upgrade). |
| **Core Binary Path (`<install_root>`)** | `%LOCALAPPDATA%\Programs\ConvertIt\` | `C:\Program Files\ConvertIt\` |
| **Registry Hive Used** | `HKCU\Software\ConvertIt` & `HKCU\Software\Microsoft\Windows\CurrentVersion\Uninstall\ConvertIt` | `HKLM\Software\ConvertIt` & `HKLM\Software\Microsoft\Windows\CurrentVersion\Uninstall\ConvertIt` |
| **Module Store Location (`<data_root>`)** | `%LOCALAPPDATA%\ConvertIt\` (or user-relocated path). | Baseline profile modules installed in `C:\ProgramData\ConvertIt\SharedModules\` (read-only to standard users); user-added modules via In-App Module Manager overlay cleanly in `%LOCALAPPDATA%\ConvertIt\modules\` without needing admin UAC prompts! |
| **Start Menu & Desktop Shortcuts** | Current User Start Menu (`%APPDATA%\Microsoft\Windows\Start Menu\Programs\Convert It.lnk`) | All Users Start Menu (`%PROGRAMDATA%\Microsoft\Windows\Start Menu\Programs\Convert It.lnk`) |

---

## 5. Windows Explorer Shell Integration (`REQ-GUI-009`)

Convert It provides optional, user-toggleable Windows Explorer integrations (selectable during installation and toggleable anytime in `Settings -> Windows Integration` without requiring elevation for `HKCU` registrations):

### 5.1 Single-Instance Argument Handoff Protocol
When a user invokes Convert It from Windows Explorer on one or more selected files/folders:
1. `ConvertIt.exe` launches with CLI flags: `ConvertIt.exe --open-paths "<path1>" "<path2>" [--operation <opId>]`.
2. It checks for an active running instance of `ConvertIt.exe` belonging to the current user via a local `AF_UNIX` control socket (`%LOCALAPPDATA%\ConvertIt\Scratch\ui-instance.sock`).
3. If an instance is already running, the newly launched stub sends the selected file paths to the running UI instance (which opens a new tab/window pre-populated with those files and automatically filters the Operation Catalogue to operations compatible with the detected file formats) and exits within `< 100 ms`.
4. **Zero-History Compliance:** Once the user closes that workspace tab or exits the application, the passed CLI paths are discarded from RAM and never written to any persistent history list (`REQ-PRV-008`).

### 5.2 Supported Shell Integration Mechanisms

| Integration Feature | Windows Mechanism | Behavior & Scope |
| :--- | :--- | :--- |
| **1. Explorer Context Menu ("Process with Convert It...")** | `HKCU\Software\Classes\*\shell\ConvertIt` and `Directory\shell\ConvertIt` (plus sparse package / IExplorerCommand registration for Windows 11 top-level menu compatibility). | Right-clicking any file(s) or folder shows **"Process with Convert It..."**, opening the application directly at Stage 2/3 filtered to operations supporting those file types. |
| **2. "Send To" Menu Integration** | Shortcut `Convert It.lnk` placed in `%APPDATA%\Microsoft\Windows\SendTo\`. | Allows selecting up to 100+ mixed files in Explorer and choosing `Right-Click -> Send to -> Convert It`. |
| **3. "Open With" Program Registration** | Registered in `HKCU\Software\Classes\Applications\ConvertIt.exe\SupportedTypes` for all installed module extensions (`.pdf`, `.7z`, `.zip`, `.rar`, `.citflow`, `.sqlite`, `.dcm`, `.stl`, `.geojson`, etc.). | Appears in Windows `Open with -> Choose another app` list without forcibly hijacking the user's default PDF browser or Office suite. |
| **4. Native File Association (`.citflow` & `.citmod`)** | Registers `ConvertIt.Workflow.1` (`.citflow`) and `ConvertIt.Module.1` (`.citmod`) under `HKCU\Software\Classes\`. | Double-clicking a `.citflow` template opens it in the Visual Workflow runner; double-clicking a `.citmod` file opens the In-App Module Manager verification/import dialog. |

---

## 6. Uninstallation & Upgrade Behavior (`REQ-INS-006`)

### 6.1 Clean Uninstallation Contract
When uninstalled via Windows `Settings -> Installed Apps` (`Add or Remove Programs`) or `unins000.exe`:
1. Checks if `ConvertIt.exe` or any worker Job Object is currently running; if so, prompts the user to close the application.
2. Removes all Explorer context menu registry keys (`HKCU\Software\Classes\*\shell\ConvertIt`, `SendTo` shortcut, `.citflow`/`.citmod` file associations, and `Uninstall\ConvertIt` registry key).
3. Deletes `<install_root>` (application binaries and `jlink` runtime) and `<scratch_root>` (any temporary files).
4. **Preserves User Data by Default (`Section 4.8`):** Leaves `%APPDATA%\ConvertIt\` (`settings.json`, `module-settings\`, and `workflows\*.citflow`) untouched unless the user explicitly checked `[ ] Delete all saved settings, module cache, and custom workflows` in the uninstaller wizard.

### 6.2 In-Place Upgrade Contract
1. Upgrades detect the existing installation scope (Per-User vs. System-Wide), current installation path, and active profile (`BASIC`, `PRO`, `MASTER`, `CUSTOMIZED`) from `installed-modules.json`.
2. Any running `ConvertIt.exe` instance is cleanly shut down before binary replacement.
3. The custom `jlink` runtime and core JARs are replaced transactionally; all installed modules incompatible with the new Core API version are queued for simultaneous upgrade in the same atomic transaction (`Doc 5 Section 7`).
4. All user preferences, relocated storage pointers (`storage-locations.json`), manually installed modules (`installOrigin == "USER_MANUAL"`), and custom `.citflow` templates are preserved 100% intact.

---

## 7. Windows OS Compatibility Testing Matrix

Every release candidate must pass automated and VM-based verification across the following Windows environment configurations:

| Test Environment ID | OS & Build | CPU Arch | Install Scope & Drive Config | Mandatory Verification Checks |
| :--- | :--- | :--- | :--- | :--- |
| **WIN-ENV-01** | Windows 11 23H2/24H2 | `win-x64` | Per-User (Standard non-admin account), Single SSD (`C:`), 150% HiDPI scaling | Cold start $\le 1.8\text{ s}$, zero UAC prompts, Explorer context menu / Send To handoff, Job Object worker isolation, clean uninstall. |
| **WIN-ENV-02** | Windows 11 23H2/24H2 | `win-x64` | System-Wide (`C:\Program Files`), Relocated Module Store (`D:\`) & Scratch (`E:\`), Long Paths (`> 260` chars) & Unicode filenames (CJK/Emoji/RTL) | Multi-volume disk space gate, standard user running app from `Program Files` while adding a user-scoped module, long/Unicode path read/stage/commit. |
| **WIN-ENV-03** | Windows 10 22H2 (Build 19045) | `win-x64` | Air-Gapped VM (Network Adapter Disabled), Master Profile Offline Bundle | 100% offline Master installation, `AF_UNIX` worker IPC, Direct3D & software rendering (`-Dprism.order=sw`) fallback test. |
| **WIN-ENV-04** | Windows 11 ARM64 | `win-arm64` | Per-User & System-Wide on native ARM64 VM / hardware | Native `windows-aarch64` `jlink` runtime execution, pure-Java and ARM64 worker module execution, accurate architecture badge filtering in Module Manager. |

---

## 8. Windows Compatibility Acceptance Criteria
- [x] Evaluates Windows x64 (`Tier-1`), Windows ARM64 (`Tier-2`), and 32-bit x86 (`Formally Unsupported` due to Java 21 JEP 449/479 removal and 2 GB RAM limits) honestly (`REQ-FND-007`).
- [x] Defines custom `jlink` runtime module selection and `jpackage` native launcher configuration with HiDPI (`PerMonitorV2`), Long Path awareness, and `asInvoker` standard user privilege (`REQ-FND-006`).
- [x] Specifies both Per-User and System-Wide installation scopes and registry hives.
- [x] Details Windows Explorer integrations (`Context Menu`, `Send To`, `Open With`, `.citflow`/`.citmod` associations) with zero persistent file history (`REQ-GUI-009`, `REQ-PRV-008`).
- [x] Defines clean uninstallation (preserving user settings/workflows by default) and transactional upgrades (`REQ-INS-006`).
