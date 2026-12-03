# Convert It v1.0.0 — Headless Java 21 Backend + PySide6 Desktop Launcher & Test Runner
$ErrorActionPreference = "Stop"
$env:CLASSPATH = ""
$r = Split-Path -Parent $MyInvocation.MyCommand.Path
$b = "$r\build\runtime-modules"
$stampFile = "$b\rel\org\convertit\tests\release\ReleaseV1VerificationSuite.class"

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

function Resolve-Jdk21Toolchain {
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
        $jv = Join-Path $binDir "java.exe"
        if ((Test-Path $jc) -and (Test-Path $jv)) {
            $major = Get-JavaMajorVersion $jc
            if ($major -ge 21) {
                return @{ Javac = $jc; Java = $jv; Major = $major }
            }
        }
    }

    throw "No Java 21+ JDK found. Set CONVERTIT_JDK_HOME or JAVA_HOME to a JDK 21+ installation (or ensure Java 21+ javac is on PATH)."
}

function Resolve-Python310Plus {
    $pyCmd = Get-Command python -ErrorAction SilentlyContinue
    if ($null -ne $pyCmd) {
        $v = (& $pyCmd.Source --version 2>&1 | Out-String).Trim()
        if ($v -match 'Python\s+3\.(\d+)' -and [int]$Matches[1] -ge 10) {
            return @{ Exe = $pyCmd.Source; Args = @() }
        }
    }
    $launcher = Get-Command py -ErrorAction SilentlyContinue
    if ($null -ne $launcher) {
        $v = (& $launcher.Source -3 --version 2>&1 | Out-String).Trim()
        if ($v -match 'Python\s+3\.(\d+)' -and [int]$Matches[1] -ge 10) {
            return @{ Exe = $launcher.Source; Args = @("-3") }
        }
    }
    throw "Python 3.10+ is required for the PySide6 desktop frontend. Install Python 3.10+ and retry."
}

$forceRebuild = $false
$verifyReleaseGates = $false
$verifyLaunch = $false
$verifyE2e = $false
$forwardArgs = New-Object System.Collections.Generic.List[string]

foreach ($arg in $args) {
    if ($arg -eq "--rebuild" -or $arg -eq "-Rebuild") {
        $forceRebuild = $true
    } elseif ($arg -eq "--verify-release-gates") {
        $verifyReleaseGates = $true
    } elseif ($arg -eq "--verify-launch") {
        $verifyLaunch = $true
    } elseif ($arg -eq "--verify-e2e") {
        $verifyE2e = $true
    } else {
        $forwardArgs.Add($arg)
    }
}

$jdk = Resolve-Jdk21Toolchain
$javac = $jdk.Javac
$java = $jdk.Java

$needsCompile = $forceRebuild -or (-not (Test-Path $stampFile))
if (-not $needsCompile) {
    $stampTimeUtc = (Get-Item $stampFile).LastWriteTimeUtc
    $newerJava = Get-ChildItem -Path $r -Recurse -Filter "*.java" |
        Where-Object { $_.FullName -notmatch '\\build\\' -and $_.LastWriteTimeUtc -gt $stampTimeUtc } |
        Select-Object -First 1
    if ($null -ne $newerJava) {
        Write-Host "Detected modified Java sources; triggering clean rebuild..." -ForegroundColor Yellow
        $needsCompile = $true
    }
}

if ($needsCompile) {
    if (Test-Path $b) {
        Remove-Item -Recurse -Force $b
    }
    Write-Host "Compiling Convert It v1.0.0 (13 JPMS Modules, JDK $($jdk.Major) --release 21)..." -ForegroundColor Cyan
    New-Item -ItemType Directory -Force -Path "$b\sdk","$b\core-sec","$b\core-svc","$b\worker","$b\sdk-test","$b\pkg-res","$b\pkg-inst","$b\mod-basic","$b\mod-pro","$b\mod-dev","$b\mod-spec","$b\ui","$b\rel" | Out-Null
    function Src($p) { (Get-ChildItem -Path "$r\$p\src\main\java" -Recurse -Filter "*.java").FullName }
    & $javac --release 21 -Xlint:all,-serial -Werror -d "$b\sdk" (Src "sdk\convertit-sdk-api")
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    & $javac --release 21 -Xlint:all,-serial -Werror --module-path "$b\sdk" -d "$b\core-sec" (Src "core\convertit-core-security")
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    & $javac --release 21 -Xlint:all,-serial -Werror --module-path "$b\sdk" -d "$b\core-svc" (Src "core\convertit-core-services")
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    & $javac --release 21 -Xlint:all,-serial -Werror --module-path "$b\sdk;$b\core-sec;$b\core-svc" -d "$b\worker" (Src "core\convertit-worker-host")
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    & $javac --release 21 -Xlint:all,-serial -Werror --module-path "$b\sdk;$b\core-svc" -d "$b\sdk-test" (Src "sdk\convertit-module-sdk-test")
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    & $javac --release 21 -Xlint:all,-serial -Werror --module-path "$b\sdk;$b\core-sec;$b\core-svc" -d "$b\pkg-res" (Src "packaging\convertit-packaging-resolver")
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    & $javac --release 21 -Xlint:all,-serial -Werror --module-path "$b\sdk;$b\core-sec;$b\core-svc;$b\pkg-res" -d "$b\pkg-inst" (Src "packaging\convertit-installer-bootstrapper")
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    & $javac --release 21 -Xlint:all,-serial -Werror --module-path "$b\sdk" -d "$b\mod-basic" (Src "modules\convertit-modules-basic")
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    & $javac --release 21 -Xlint:all,-serial -Werror --module-path "$b\sdk;$b\mod-basic" -d "$b\mod-pro" (Src "modules\convertit-modules-pro")
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    & $javac --release 21 -Xlint:all,-serial -Werror --module-path "$b\sdk" -d "$b\mod-dev" (Src "modules\convertit-modules-master-dev")
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    & $javac --release 21 -Xlint:all,-serial -Werror --module-path "$b\sdk;$b\mod-dev" -d "$b\mod-spec" (Src "modules\convertit-modules-master-specialist")
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    $mp = "$b\sdk;$b\core-sec;$b\core-svc;$b\worker;$b\sdk-test;$b\pkg-res;$b\pkg-inst;$b\mod-basic;$b\mod-pro;$b\mod-dev;$b\mod-spec"
    & $javac --release 21 -Xlint:all,-serial -Werror --module-path $mp -d "$b\ui" (Src "ui\convertit-ui-shell")
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    & $javac --release 21 -Xlint:all,-serial -Werror --module-path "$mp;$b\ui" -d "$b\rel" (Src "tests\convertit-release-verification")
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
}

$runtimeModulePath = "$b\sdk;$b\core-sec;$b\core-svc;$b\worker;$b\sdk-test;$b\pkg-res;$b\pkg-inst;$b\mod-basic;$b\mod-pro;$b\mod-dev;$b\mod-spec;$b\ui"
$fullModulePath = "$runtimeModulePath;$b\rel"

if ($verifyReleaseGates) {
    Write-Host "Running Convert It v1.0.0 6-Gate Release Verification Suite..." -ForegroundColor Cyan
    & $java -Xmx1024m --module-path $fullModulePath -m org.convertit.tests.release/org.convertit.tests.release.ReleaseV1VerificationSuite
    exit $LASTEXITCODE
}

if ($verifyLaunch) {
    Write-Host "Running Convert It v1.0.0 Headless Backend Launch Verification..." -ForegroundColor Cyan
    & $java -Xmx1024m --module-path $runtimeModulePath -m org.convertit.ui.shell/org.convertit.ui.shell.ConvertItShellLauncher --verify-launch
    exit $LASTEXITCODE
}

$pyInfo = Resolve-Python310Plus

if ($verifyE2e) {
    Write-Host "Running Python <-> Java End-to-End Bridge & Offscreen PySide6 UI Tests..." -ForegroundColor Cyan
    $env:CONVERTIT_JAVA_EXE = $java
    $env:CONVERTIT_MODULE_PATH = $runtimeModulePath
    $env:QT_QPA_PLATFORM = "offscreen"
    $venvPython = "$r\.venv\Scripts\python.exe"
    if (Test-Path $venvPython) {
        & $venvPython -m unittest discover -s "$r\ui-python\tests" -p "test_*.py" -v
    } else {
        & $pyInfo.Exe @($pyInfo.Args) -m unittest discover -s "$r\ui-python\tests" -p "test_*.py" -v
    }
    exit $LASTEXITCODE
}

# GUI Launch Mode: Ensure .venv and PySide6 are ready, then launch ui-python/main.py
$venvDir = "$r\.venv"
$venvPython = "$venvDir\Scripts\python.exe"
if (-not (Test-Path $venvPython)) {
    Write-Host "Creating Python virtual environment in .venv..." -ForegroundColor Cyan
    & $pyInfo.Exe @($pyInfo.Args) -m venv $venvDir
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
}

& $venvPython -c "import PySide6" 2>$null
if ($LASTEXITCODE -ne 0) {
    Write-Host "Installing PySide6 frontend dependencies from ui-python\requirements.txt..." -ForegroundColor Cyan
    & $venvPython -m pip install --upgrade pip
    & $venvPython -m pip install -r "$r\ui-python\requirements.txt"
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
}

Write-Host "Launching Convert It v1.0.0 (PySide6 Frontend + Java 21 Headless Backend)..." -ForegroundColor Green
& $venvPython "$r\ui-python\main.py" --java-exe $java --module-path $runtimeModulePath @forwardArgs
exit $LASTEXITCODE
