@echo off
rem Full local gate (tests, ktlint, detekt, Lint, build, APK check), then installs over the existing app.
rem Log: tools\verify_install_log.txt
setlocal
cd /d "%~dp0.."
set "LOG=%~dp0verify_install_log.txt"
if not defined ANDROID_HOME set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"
set "ADB=%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe"
echo START %DATE% %TIME% > "%LOG%"
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0phase0_checks.ps1" >> "%LOG%" 2>&1
if errorlevel 1 (echo RESULT: CHECKS_FAILED >> "%LOG%" & echo Verificacion fallo. Revisa tools\verify_install_log.txt & pause & exit /b 1)
"%ADB%" devices >> "%LOG%" 2>&1
"%ADB%" install --no-streaming -r app\build\outputs\apk\debug\app-debug.apk >> "%LOG%" 2>&1
if errorlevel 1 (echo RESULT: INSTALL_FAILED >> "%LOG%" & echo Instalacion fallo. & pause & exit /b 1)
call "%~dp0restore_autostart.bat" "%LOG%"
echo RESULT: OK >> "%LOG%"
echo Listo: verificado e instalado.
pause
