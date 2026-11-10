<#
Build and run the in-memory Room tests on one authorized Android device.
Uses non-streaming adb installs because this phone rejects Gradle's automatic -g install
and sometimes rejects streaming installs without showing a confirmation prompt.
Clears only the separate app.finanzas.probe package; never touches the owner app data.
#>
param(
    [string]$SdkRoot = (Join-Path $env:LOCALAPPDATA "Android\Sdk"),
    [string]$JavaHome = "C:\Program Files\Android\Android Studio\jbr",
    [switch]$SkipBuild
)

$ErrorActionPreference = "Stop"
$OutputEncoding = [System.Text.UTF8Encoding]::new()
[Console]::OutputEncoding = [System.Text.UTF8Encoding]::new()
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root
$adb = Join-Path $SdkRoot "platform-tools\adb.exe"
if (-not (Test-Path $adb)) { throw "adb.exe not found at $adb" }
if (-not $env:JAVA_HOME -and (Test-Path (Join-Path $JavaHome "bin\java.exe"))) {
    $env:JAVA_HOME = $JavaHome
}

if (-not $SkipBuild) {
    & .\gradlew.bat --console=plain :app:assembleProbe :app:assembleProbeAndroidTest
    if ($LASTEXITCODE -ne 0) { throw "Android test build failed" }
}

$devices = @(& $adb devices | Select-String '^\S+\s+device$')
if ($devices.Count -ne 1) { throw "Connect and authorize exactly one device (adb devices)." }

$app = Join-Path $root "app\build\outputs\apk\probe\app-probe.apk"
$test = Join-Path $root "app\build\outputs\apk\androidTest\probe\app-probe-androidTest.apk"
foreach ($apk in @($app, $test)) {
    if (-not (Test-Path $apk)) { throw "APK not found: $apk" }
    & $adb install --no-streaming -r $apk
    if ($LASTEXITCODE -ne 0) { throw "Install failed. Accept the USB installation prompt on the phone, then rerun." }
}

& $adb shell pm clear app.finanzas.probe
if ($LASTEXITCODE -ne 0) { throw "Could not reset isolated probe data." }

function Invoke-ProbeTest([string]$testClass) {
    $result = & $adb shell am instrument -w -e class $testClass app.finanzas.probe.test/androidx.test.runner.AndroidJUnitRunner 2>&1
    $result | ForEach-Object { Write-Host $_ }
    if ($LASTEXITCODE -ne 0 -or (($result -join "`n") -notmatch 'OK \([0-9]+ tests?\)')) {
        throw "Device test failed: $testClass"
    }
}

Invoke-ProbeTest 'app.finanzas.data.AndroidDatabaseTest'
Invoke-ProbeTest 'app.finanzas.data.RoomMigrationTest'
Invoke-ProbeTest 'app.finanzas.capture.NotificationCaptureTest#extractsCommonVisibleFieldsWithoutInventingRedactedText'
Invoke-ProbeTest 'app.finanzas.capture.NotificationCaptureTest#prepareProbe'

& $adb shell cmd appops set app.finanzas.probe 10008 allow
if ($LASTEXITCODE -ne 0) { Write-Warning "Enable autostart for Finanzas Prueba manually on non-Xiaomi devices." }
& $adb shell am start -n app.finanzas.probe/app.finanzas.MainActivity
if ($LASTEXITCODE -ne 0) { throw "Could not start isolated probe app." }
& $adb shell cmd notification disallow_listener app.finanzas.probe/app.finanzas.capture.BankNotificationListener
& $adb shell cmd notification allow_listener app.finanzas.probe/app.finanzas.capture.BankNotificationListener
if ($LASTEXITCODE -ne 0) { throw "Could not enable isolated probe listener." }
Start-Sleep -Seconds 2
for ($n = 0; $n -lt 2; $n++) {
    & $adb shell 'cmd notification post -S bigtext -t Bancolombia finanzas_probe ''Bancolombia: Transferiste $5,000.00 desde tu cuenta *876543211234 a la cuenta *123456782233 el 25/10/26 a las 10:21'''
    if ($LASTEXITCODE -ne 0) { throw "Synthetic notification failed." }
    Start-Sleep -Seconds 2
}
& $adb shell 'cmd notification post -S bigtext -t Bancolombia finanzas_probe_co ''Bancolombia: Transferiste COP 5000.00 desde tu cuenta *876543211234 a la cuenta *123456782233 el 25/10/26 a las 10:21'''
if ($LASTEXITCODE -ne 0) { throw "Synthetic CO notification failed." }
Start-Sleep -Seconds 2
Invoke-ProbeTest 'app.finanzas.capture.NotificationCaptureTest#verifyProbeNotificationAndUpdate'
Invoke-ProbeTest 'app.finanzas.capture.NotificationCaptureTest#prepareNequiProbe'
& $adb shell am start -n app.finanzas.probe/app.finanzas.MainActivity
& $adb shell cmd notification disallow_listener app.finanzas.probe/app.finanzas.capture.BankNotificationListener
& $adb shell cmd notification allow_listener app.finanzas.probe/app.finanzas.capture.BankNotificationListener
Start-Sleep -Seconds 3
$nequiPost = ('cmd notification post -S bigtext -t ''Env{0}o de plata exitoso'' finanzas_probe_nequi ''Te contamos que el env{0}o de plata por $1.000 fue exitoso. Puedes revisar en tus movimientos el detalle del env{0}o.''' -f [char]0x00ED)
for ($n = 0; $n -lt 2; $n++) {
    & $adb shell $nequiPost
    if ($LASTEXITCODE -ne 0) { throw "Synthetic Nequi notification failed." }
    Start-Sleep -Seconds 5
}
Invoke-ProbeTest 'app.finanzas.capture.NotificationCaptureTest#verifyNequiProbe'
Invoke-ProbeTest 'app.finanzas.capture.NotificationCaptureTest#prepareNuProbe'
& $adb shell am start -n app.finanzas.probe/app.finanzas.MainActivity
& $adb shell cmd notification disallow_listener app.finanzas.probe/app.finanzas.capture.BankNotificationListener
& $adb shell cmd notification allow_listener app.finanzas.probe/app.finanzas.capture.BankNotificationListener
Start-Sleep -Seconds 3
for ($n = 0; $n -lt 2; $n++) {
    & $adb shell 'cmd notification post -S bigtext -t ''Enviaste $2.000,00'' finanzas_probe_nu ''Le enviaste a NOMBRE PRUEBA en su cuenta de Bancolombia.'''
    if ($LASTEXITCODE -ne 0) { throw "Synthetic Nu notification failed." }
    Start-Sleep -Seconds 5
}
Invoke-ProbeTest 'app.finanzas.capture.NotificationCaptureTest#verifyNuProbe'
Write-Host "PASS: isolated Android database and synthetic notification tests."
& $adb uninstall app.finanzas.probe.test
if ($LASTEXITCODE -ne 0) { throw "Could not remove isolated probe test package." }
& $adb uninstall app.finanzas.probe
if ($LASTEXITCODE -ne 0) { throw "Could not remove isolated probe app." }
Write-Host "Probe packages removed; owner app untouched."
