<#
Phase 0 local quality gate for Windows PowerShell.
Runs, in the order required by docs/07: unit tests, ktlint + detekt, Android Lint,
debug build, then the APK network-permission gate (tools/verify_apk.py).
Usage (from the project root, in the Android Studio terminal):
    powershell -ExecutionPolicy Bypass -File tools\phase0_checks.ps1
Optional:
    -SdkRoot  <path>   Android SDK (default: %LOCALAPPDATA%\Android\Sdk)
    -JavaHome <path>   JDK for Gradle (default: Android Studio bundled JBR)
    -WriteVerificationMetadata   Also write gradle/verification-metadata.xml (sha256)
Output is ASCII only and contains no message content.
#>
param(
    [string]$SdkRoot = (Join-Path $env:LOCALAPPDATA "Android\Sdk"),
    [string]$JavaHome = "C:\Program Files\Android\Android Studio\jbr",
    [switch]$WriteVerificationMetadata
)

$ErrorActionPreference = "Continue"
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root

function Fail([string]$msg) {
    Write-Host "FAIL: $msg"
    exit 1
}

function Run-Step([string]$name, [string[]]$gradleArgs) {
    Write-Host ""
    Write-Host "== $name"
    & .\gradlew.bat --console=plain @gradleArgs 2>&1 | ForEach-Object { "$_" }
    if ($LASTEXITCODE -ne 0) { Fail "$name (exit $LASTEXITCODE)" }
    Write-Host "PASS: $name"
}

# Preconditions
if (-not (Test-Path ".\gradlew.bat")) {
    Fail "gradlew.bat not found. Generate the wrapper first (docs/14, step 3)."
}
if (-not $env:JAVA_HOME) {
    if (Test-Path (Join-Path $JavaHome "bin\java.exe")) {
        $env:JAVA_HOME = $JavaHome
        Write-Host "INFO: JAVA_HOME set to bundled JBR."
    } else {
        Fail "JAVA_HOME is not set and the bundled JBR was not found. Pass -JavaHome."
    }
}
if (-not (Test-Path $SdkRoot)) { Fail "Android SDK not found at $SdkRoot. Pass -SdkRoot." }

$python = Get-Command python -ErrorAction SilentlyContinue
if (-not $python) { $python = Get-Command py -ErrorAction SilentlyContinue }
if (-not $python) { Fail "Python 3 not found on PATH (needed for tools\verify_apk.py)." }

# 1. Unit tests
Run-Step "Unit tests" @(":parser:test", ":app:testProbeUnitTest")
# 2. Formatting and static analysis
Run-Step "ktlint and detekt" @("ktlintCheck", "detekt")
# 3. Android Lint
Run-Step "Android Lint" @(":app:lintDebug")
# 4. Build
Run-Step "Debug build" @(":app:assembleDebug")

if ($WriteVerificationMetadata) {
    Run-Step "Dependency verification metadata" @(
        "--write-verification-metadata", "sha256",
        ":parser:test", ":app:testProbeUnitTest", "ktlintCheck", "detekt", ":app:lintDebug", ":app:assembleDebug"
    )
}

# 5. APK network-permission gate on the exact built APK
$apk = Join-Path $root "app\build\outputs\apk\debug\app-debug.apk"
if (-not (Test-Path $apk)) { Fail "Debug APK not found at $apk." }

$buildTools = Get-ChildItem (Join-Path $SdkRoot "build-tools") -Directory |
    Sort-Object { [version]($_.Name -replace '[^0-9.].*$', '') } -Descending
$aapt2 = $null
foreach ($dir in $buildTools) {
    $candidate = Join-Path $dir.FullName "aapt2.exe"
    if (Test-Path $candidate) { $aapt2 = $candidate; break }
}
if (-not $aapt2) { Fail "aapt2.exe not found under $SdkRoot\build-tools." }

Write-Host ""
Write-Host "== APK network-permission gate"
Write-Host "aapt2 dump permissions (raw):"
& $aapt2 dump permissions $apk 2>&1 | ForEach-Object { "  $_" }
& $python.Source "tools\verify_apk.py" --aapt2 $aapt2 --apk $apk 2>&1 | ForEach-Object { "$_" }
if ($LASTEXITCODE -ne 0) { Fail "verify_apk.py (exit $LASTEXITCODE)" }

$hash = (Get-FileHash -Algorithm SHA256 $apk).Hash
Write-Host ""
Write-Host "PASS: all Phase 0 local checks."
Write-Host "APK: $apk"
Write-Host "APK SHA-256: $hash   (record it in the device result log, docs/05)"
