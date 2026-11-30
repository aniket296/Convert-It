# Convert It v1.0.0 — Desktop Workbench & Release Gate Launcher
$ErrorActionPreference = "Stop"
$env:CLASSPATH = ""
$r = Split-Path -Parent $MyInvocation.MyCommand.Path
$b = "$r\build\runtime-modules"
$javac = "C:\Program Files\Java\jdk-24\bin\javac.exe"
$java = "C:\Program Files\Java\jdk-24\bin\java.exe"

if (-not (Test-Path "$b\rel\org\convertit\tests\release\ReleaseV1VerificationSuite.class")) {
    Write-Host "Compiling Convert It v1.0.0 (13 JPMS Modules)..." -ForegroundColor Cyan
    New-Item -ItemType Directory -Force -Path "$b\sdk","$b\core-sec","$b\core-svc","$b\worker","$b\sdk-test","$b\pkg-res","$b\pkg-inst","$b\mod-basic","$b\mod-pro","$b\mod-dev","$b\mod-spec","$b\ui","$b\rel" | Out-Null
    function Src($p) { (Get-ChildItem -Path "$r\$p\src\main\java" -Recurse -Filter "*.java").FullName }
    & $javac --release 21 -Xlint:all,-serial -Werror -d "$b\sdk" (Src "sdk\convertit-sdk-api")
    & $javac --release 21 -Xlint:all,-serial -Werror --module-path "$b\sdk" -d "$b\core-sec" (Src "core\convertit-core-security")
    & $javac --release 21 -Xlint:all,-serial -Werror --module-path "$b\sdk" -d "$b\core-svc" (Src "core\convertit-core-services")
    & $javac --release 21 -Xlint:all,-serial -Werror --module-path "$b\sdk;$b\core-sec;$b\core-svc" -d "$b\worker" (Src "core\convertit-worker-host")
    & $javac --release 21 -Xlint:all,-serial -Werror --module-path "$b\sdk;$b\core-svc" -d "$b\sdk-test" (Src "sdk\convertit-module-sdk-test")
    & $javac --release 21 -Xlint:all,-serial -Werror --module-path "$b\sdk;$b\core-sec;$b\core-svc" -d "$b\pkg-res" (Src "packaging\convertit-packaging-resolver")
    & $javac --release 21 -Xlint:all,-serial -Werror --module-path "$b\sdk;$b\core-sec;$b\core-svc;$b\pkg-res" -d "$b\pkg-inst" (Src "packaging\convertit-installer-bootstrapper")
    & $javac --release 21 -Xlint:all,-serial -Werror --module-path "$b\sdk" -d "$b\mod-basic" (Src "modules\convertit-modules-basic")
    & $javac --release 21 -Xlint:all,-serial -Werror --module-path "$b\sdk;$b\mod-basic" -d "$b\mod-pro" (Src "modules\convertit-modules-pro")
    & $javac --release 21 -Xlint:all,-serial -Werror --module-path "$b\sdk" -d "$b\mod-dev" (Src "modules\convertit-modules-master-dev")
    & $javac --release 21 -Xlint:all,-serial -Werror --module-path "$b\sdk;$b\mod-dev" -d "$b\mod-spec" (Src "modules\convertit-modules-master-specialist")
    $mp = "$b\sdk;$b\core-sec;$b\core-svc;$b\worker;$b\sdk-test;$b\pkg-res;$b\pkg-inst;$b\mod-basic;$b\mod-pro;$b\mod-dev;$b\mod-spec"
    & $javac --release 21 -Xlint:all,-serial -Werror --module-path $mp -d "$b\ui" (Src "ui\convertit-ui-shell")
    & $javac --release 21 -Xlint:all,-serial -Werror --module-path "$mp;$b\ui" -d "$b\rel" (Src "tests\convertit-release-verification")
}

$fullModulePath = "$b\sdk;$b\core-sec;$b\core-svc;$b\worker;$b\sdk-test;$b\pkg-res;$b\pkg-inst;$b\mod-basic;$b\mod-pro;$b\mod-dev;$b\mod-spec;$b\ui;$b\rel"

if ($args.Count -gt 0 -and $args[0] -eq "--verify-release-gates") {
    Write-Host "Running Convert It v1.0.0 6-Gate Release Verification Suite..." -ForegroundColor Cyan
    & $java -Xmx1024m --module-path $fullModulePath -m org.convertit.tests.release/org.convertit.tests.release.ReleaseV1VerificationSuite
    exit $LASTEXITCODE
}

Write-Host "Launching Convert It v1.0.0 Desktop Workbench..." -ForegroundColor Green
& $java -Xmx1024m --module-path $fullModulePath -m org.convertit.ui.shell/org.convertit.ui.shell.window.ConvertItDesktopWorkbenchFrame $args
