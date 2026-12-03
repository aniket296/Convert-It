# Convert It v1.0.0 — Native Windows Distribution & Installer Builder
# Produces standalone native Windows executables in .\distribution\ using jar + jlink + jpackage.
$ErrorActionPreference = "Stop"
$env:CLASSPATH = ""
$r = Split-Path -Parent $MyInvocation.MyCommand.Path
$b = "$r\build\runtime-modules"
$jarDir = "$r\build\dist-jars"
$runtimeDir = "$r\build\dist-runtime"
$distDir = "$r\distribution"

function Get-JavaMajorVersion([string]$javacExe) {
    if (-not (Test-Path $javacExe)) { return 0 }
    try {
        $verOut = (& $javacExe -version 2>&1 | Out-String).Trim()
        if ($verOut -match 'javac\s+(\d+)') {
            return [int]$Matches[1]
        }
    } catch {
        return 0
    }
    return 0
}

function Resolve-Jdk21PackagingTools {
    $candidates = New-Object System.Collections.Generic.List[string]
    if (-not [string]::IsNullOrWhiteSpace($env:CONVERTIT_JDK_HOME)) {
        $candidates.Add((Join-Path $env:CONVERTIT_JDK_HOME "bin"))
    }
    if (-not [string]::IsNullOrWhiteSpace($env:JAVA_HOME)) {
        $candidates.Add((Join-Path $env:JAVA_HOME "bin"))
    }
    if (Test-Path "C:\Program Files\Java\jdk-24\bin") {
        $candidates.Add("C:\Program Files\Java\jdk-24\bin")
    }
    $pathJavac = Get-Command javac -ErrorAction SilentlyContinue
    if ($null -ne $pathJavac -and -not [string]::IsNullOrWhiteSpace($pathJavac.Source)) {
        $candidates.Add((Split-Path -Parent $pathJavac.Source))
    }

    foreach ($binDir in $candidates) {
        $jc = Join-Path $binDir "javac.exe"
        $jr = Join-Path $binDir "jar.exe"
        $jl = Join-Path $binDir "jlink.exe"
        $jp = Join-Path $binDir "jpackage.exe"
        if ((Test-Path $jc) -and (Test-Path $jr) -and (Test-Path $jl) -and (Test-Path $jp)) {
            $major = Get-JavaMajorVersion $jc
            if ($major -ge 21) {
                return @{ Jar = $jr; Jlink = $jl; Jpackage = $jp; Major = $major }
            }
        }
    }
    throw "No Java 21+ JDK with jar/jlink/jpackage found. Set CONVERTIT_JDK_HOME or JAVA_HOME."
}

$tools = Resolve-Jdk21PackagingTools
Write-Host "=== Convert It v1.0.0 Native Windows Distribution Builder (JDK $($tools.Major)) ===" -ForegroundColor Cyan

# Step 1: Clean compile & verify all 6 release gates
Write-Host "[1/5] Running clean rebuild and 6-Gate Release Verification..." -ForegroundColor Cyan
& "$r\run-convert-it.ps1" --rebuild --verify-release-gates
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

# Step 2: Package all 12 runtime JPMS modules into modular JARs
Write-Host "[2/5] Packaging 12 JPMS runtime modules into modular JARs..." -ForegroundColor Cyan
if (Test-Path $jarDir) { Remove-Item -Recurse -Force $jarDir }
New-Item -ItemType Directory -Force -Path $jarDir | Out-Null

$moduleMap = @(
    @{ Dir = "sdk";      Jar = "convertit-sdk-api-1.0.0.jar" },
    @{ Dir = "core-sec"; Jar = "convertit-core-security-1.0.0.jar" },
    @{ Dir = "core-svc"; Jar = "convertit-core-services-1.0.0.jar" },
    @{ Dir = "worker";   Jar = "convertit-worker-host-1.0.0.jar" },
    @{ Dir = "sdk-test"; Jar = "convertit-module-sdk-test-1.0.0.jar" },
    @{ Dir = "pkg-res";  Jar = "convertit-packaging-resolver-1.0.0.jar" },
    @{ Dir = "pkg-inst"; Jar = "convertit-packaging-installer-1.0.0.jar" },
    @{ Dir = "mod-basic";Jar = "convertit-modules-basic-1.0.0.jar" },
    @{ Dir = "mod-pro";  Jar = "convertit-modules-pro-1.0.0.jar" },
    @{ Dir = "mod-dev";  Jar = "convertit-modules-master-dev-1.0.0.jar" },
    @{ Dir = "mod-spec"; Jar = "convertit-modules-master-specialist-1.0.0.jar" },
    @{ Dir = "ui";       Jar = "convertit-ui-shell-1.0.0.jar" }
)

foreach ($m in $moduleMap) {
    & $tools.Jar --create --file "$jarDir\$($m.Jar)" -C "$b\$($m.Dir)" .
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
}

# Step 3: Build custom minimal jlink runtime image
Write-Host "[3/5] Creating custom minimal jlink runtime image..." -ForegroundColor Cyan
if (Test-Path $runtimeDir) { Remove-Item -Recurse -Force $runtimeDir }
& $tools.Jlink `
    --add-modules java.base,java.desktop,java.logging,java.management,java.naming,java.sql,java.xml,jdk.charsets,jdk.crypto.ec,jdk.zipfs `
    --strip-debug `
    --no-header-files `
    --no-man-pages `
    --output $runtimeDir
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

# Step 4: Build native Windows app-image for ConvertIt.exe and ConvertItSetup.exe
Write-Host "[4/5] Building native Windows executables in .\distribution\ via jpackage..." -ForegroundColor Cyan
if (Test-Path $distDir) { Remove-Item -Recurse -Force $distDir }
New-Item -ItemType Directory -Force -Path $distDir | Out-Null

# 4A. Main Desktop Workbench: distribution\ConvertIt\ConvertIt.exe
& $tools.Jpackage `
    --type app-image `
    --name "ConvertIt" `
    --app-version "1.0.0" `
    --vendor "Convert It Official" `
    --description "Convert It v1.0.0 — Offline-First Windows Document Toolkit & Universal File Extractor" `
    --dest $distDir `
    --runtime-image $runtimeDir `
    --module-path $jarDir `
    --module "org.convertit.ui.shell/org.convertit.ui.shell.window.ConvertItDesktopWorkbenchFrame" `
    --java-options "-Xmx1024m" `
    --java-options "-Dfile.encoding=UTF-8"
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

# 4B. Interactive Windows Setup Wizard: distribution\ConvertItSetup\ConvertItSetup.exe
& $tools.Jpackage `
    --type app-image `
    --name "ConvertItSetup" `
    --app-version "1.0.0" `
    --vendor "Convert It Official" `
    --description "Convert It v1.0.0 — 4-Profile Windows Installer Setup Wizard" `
    --dest $distDir `
    --runtime-image $runtimeDir `
    --module-path $jarDir `
    --module "org.convertit.packaging.installer/org.convertit.packaging.installer.ui.ConvertItInstallerWizardFrame" `
    --java-options "-Xmx512m" `
    --java-options "-Dfile.encoding=UTF-8" `
    --java-options '-Dconvertit.installer.payload=$APPDIR\payload\ConvertIt'
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

# Step 5: Embed ConvertIt app-image payload inside ConvertItSetup so installer deploys real ConvertIt.exe
Write-Host "[5/5] Embedding ConvertIt.exe payload into ConvertItSetup and creating shortcuts..." -ForegroundColor Cyan
$payloadTarget = "$distDir\ConvertItSetup\app\payload\ConvertIt"
New-Item -ItemType Directory -Force -Path (Split-Path -Parent $payloadTarget) | Out-Null
Copy-Item -Recurse -Force "$distDir\ConvertIt" $payloadTarget

@"
@echo off
title Convert It v1.0.0 Setup Wizard
cd /d "%~dp0ConvertItSetup"
start "" "%~dp0ConvertItSetup\ConvertItSetup.exe"
"@ | Set-Content -Path "$distDir\Launch-ConvertIt-Installer.bat" -Encoding ASCII

@"
Convert It v1.0.0 — Native Windows Distribution
===============================================

1. Test the Interactive Windows Installer Wizard:
   Double-click:  distribution\Launch-ConvertIt-Installer.bat
   Or run:        distribution\ConvertItSetup\ConvertItSetup.exe

   Inside the wizard you can test:
   - Host Windows architecture & build pre-flight check (win-x64 / win-arm64)
   - All 4 Installation Profiles: BASIC (6), PRO (16), MASTER (24 STABLE), CUSTOMIZED (+ optional BETA opt-in)
   - Live DAG dependency resolution & per-volume Disk-Space Gate (+15% margin + 100 MB reserve)
   - Ed25519 cryptographic .citmod package signing & journaled atomic transaction install
   - Real deployment of ConvertIt.exe to %LOCALAPPDATA%\Programs\ConvertIt (or any chosen folder)
   - Launching the installed ConvertIt.exe & testing Clean Uninstall (preserves user settings/workflows)

2. Run the Standalone Portable App Directly (No Install Needed):
   Run:           distribution\ConvertIt\ConvertIt.exe
"@ | Set-Content -Path "$distDir\README-INSTALLER.txt" -Encoding UTF8

Write-Host ""
Write-Host "================================================================================" -ForegroundColor Green
Write-Host "DISTRIBUTION BUILD COMPLETE!" -ForegroundColor Green
Write-Host "  Installer Executable:  $distDir\ConvertItSetup\ConvertItSetup.exe" -ForegroundColor White
Write-Host "  Quick Launch Shortcut: $distDir\Launch-ConvertIt-Installer.bat" -ForegroundColor White
Write-Host "  Portable App Binary:   $distDir\ConvertIt\ConvertIt.exe" -ForegroundColor White
Write-Host "================================================================================" -ForegroundColor Green
