<#
One-click Phase 0 setup for Windows (no typing needed).
1. Locates JDK (Android Studio bundled JBR) and Android SDK; writes local.properties.
2. Ensures a Gradle 9.6.1 distribution (wrapper cache, else official download).
3. Runs "gradle wrapper" to create gradlew, gradlew.bat and gradle-wrapper.jar.
4. Runs .\gradlew.bat ktlintFormat, then tools\phase0_checks.ps1.
All output goes to tools\phase0_log.txt (ASCII, no message content).
#>
$ErrorActionPreference = "Continue"
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root
$log = Join-Path $PSScriptRoot "phase0_log.txt"
Start-Transcript -Path $log -Force | Out-Null

function Done([int]$code) {
    Write-Host "EXIT_CODE=$code"
    Stop-Transcript | Out-Null
    exit $code
}

$gradleVersion = "9.6.1"

# JDK
$jbr = "C:\Program Files\Android\Android Studio\jbr"
if (-not (Test-Path (Join-Path $jbr "bin\java.exe"))) { Write-Host "FAIL: bundled JBR not found at $jbr"; Done 2 }
$env:JAVA_HOME = $jbr
$env:Path = (Join-Path $jbr "bin") + ";" + $env:Path
& java -version 2>&1 | ForEach-Object { Write-Host $_ }

# SDK
$sdk = Join-Path $env:LOCALAPPDATA "Android\Sdk"
if (-not (Test-Path $sdk)) { Write-Host "FAIL: SDK not found at $sdk"; Done 2 }
$env:ANDROID_HOME = $sdk
$sdkEscaped = $sdk.Replace("\", "\\").Replace(":", "\:")
Set-Content -Path (Join-Path $root "local.properties") -Value "sdk.dir=$sdkEscaped" -Encoding ascii
Write-Host "INFO: local.properties written."

# Step A: wrapper
if (-not (Test-Path ".\gradlew.bat") -or -not (Test-Path ".\gradle\wrapper\gradle-wrapper.jar")) {
    $gradleBat = $null
    $dists = Join-Path $env:USERPROFILE ".gradle\wrapper\dists\gradle-$gradleVersion-bin"
    if (Test-Path $dists) {
        $found = Get-ChildItem $dists -Recurse -Filter "gradle.bat" -ErrorAction SilentlyContinue |
            Where-Object { $_.FullName -like "*\bin\gradle.bat" } | Select-Object -First 1
        if ($found) { $gradleBat = $found.FullName }
    }
    if (-not $gradleBat) {
        $localDist = Join-Path $env:USERPROFILE ".gradle\finanzas-bootstrap"
        $home2 = Join-Path $localDist "gradle-$gradleVersion"
        if (-not (Test-Path (Join-Path $home2 "bin\gradle.bat"))) {
            New-Item -ItemType Directory -Force -Path $localDist | Out-Null
            $zip = Join-Path $localDist "gradle-$gradleVersion-bin.zip"
            $url = "https://services.gradle.org/distributions/gradle-$gradleVersion-bin.zip"
            Write-Host "INFO: downloading $url"
            $ProgressPreference = "SilentlyContinue"
            try { Invoke-WebRequest -Uri $url -OutFile $zip -UseBasicParsing } catch { Write-Host "FAIL: Gradle download failed."; Done 3 }
            # Verify official checksum
            try {
                $expected = (Invoke-WebRequest -Uri "$url.sha256" -UseBasicParsing).Content.Trim()
                $actual = (Get-FileHash -Algorithm SHA256 $zip).Hash.ToLower()
                if ($expected -ne $actual) { Write-Host "FAIL: Gradle checksum mismatch."; Done 3 }
                Write-Host "PASS: Gradle distribution checksum verified."
            } catch { Write-Host "FAIL: could not verify Gradle checksum."; Done 3 }
            Expand-Archive -Path $zip -DestinationPath $localDist -Force
        }
        $gradleBat = Join-Path $home2 "bin\gradle.bat"
    }
    Write-Host ""
    Write-Host "== gradle wrapper"
    & $gradleBat wrapper --gradle-version $gradleVersion --distribution-type bin --no-daemon
    if ($LASTEXITCODE -ne 0) { Write-Host "FAIL: gradle wrapper (exit $LASTEXITCODE)"; Done 4 }
    Write-Host "PASS: wrapper generated."
} else {
    Write-Host "INFO: wrapper already present."
}

# Step A2: pin the Gradle daemon JDK to 21 (detekt 1.23.8 cannot run on JDK 25)
$daemonProps = Join-Path $root "gradle\gradle-daemon-jvm.properties"
if (-not (Test-Path $daemonProps) -or -not (Select-String -Path $daemonProps -Pattern '^toolchainVersion=21$' -Quiet)) {
    Write-Host ""
    Write-Host "== updateDaemonJvm 21"
    & .\gradlew.bat --console=plain updateDaemonJvm --jvm-version=21 2>&1 | ForEach-Object { "$_" }
    if ($LASTEXITCODE -ne 0) { Write-Host "FAIL: updateDaemonJvm (exit $LASTEXITCODE)"; Done 5 }
    & .\gradlew.bat --stop 2>&1 | ForEach-Object { "$_" }
}

# Step B: ktlintFormat
Write-Host ""
Write-Host "== ktlintFormat"
& .\gradlew.bat --console=plain ktlintFormat 2>&1 | ForEach-Object { "$_" }
if ($LASTEXITCODE -ne 0) { Write-Host "WARN: ktlintFormat exit $LASTEXITCODE (remaining issues reported by ktlintCheck)." }

# Step C: full Phase 0 gate
Write-Host ""
Write-Host "== phase0_checks.ps1"
& (Join-Path $PSScriptRoot "phase0_checks.ps1") -SdkRoot $sdk -JavaHome $jbr
Done $LASTEXITCODE
