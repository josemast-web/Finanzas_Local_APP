<#
Runs each non-comment line of tools\tasks.txt as one gradlew.bat invocation.
Stops at the first failing line. Log: tools\tasks_log.txt (ASCII, no message content).
#>
$ErrorActionPreference = "Continue"
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root
$log = Join-Path $PSScriptRoot "tasks_log.txt"
Start-Transcript -Path $log -Force | Out-Null
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
$env:ANDROID_HOME = Join-Path $env:LOCALAPPDATA "Android\Sdk"
$code = 0
foreach ($line in Get-Content (Join-Path $PSScriptRoot "tasks.txt")) {
    $t = $line.Trim()
    if ($t -eq "" -or $t.StartsWith("#")) { continue }
    Write-Host ""
    Write-Host "== $t"
    $gradleArgs = @("--console=plain") + ($t -split '\s+')
    & .\gradlew.bat @gradleArgs 2>&1 | ForEach-Object { "$_" }
    if ($LASTEXITCODE -ne 0) { Write-Host "FAIL: $t (exit $LASTEXITCODE)"; $code = 1; break }
    Write-Host "PASS: $t"
}
Write-Host "EXIT_CODE=$code"
Stop-Transcript | Out-Null
exit $code
