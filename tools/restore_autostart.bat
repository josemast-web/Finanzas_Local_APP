@echo off
rem HyperOS/MIUI resets autostart (app-op 10008) on every APK update; restore and verify it for Finanzas only.
rem Usage: restore_autostart.bat LOGFILE. Exit 1 if it could not be verified. Other brands are skipped.
setlocal
set "LOG=%~1"
if "%LOG%"=="" set "LOG=%~dp0autostart_log.txt"
set "ADB=%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe"
"%ADB%" shell getprop ro.product.manufacturer | findstr /i "xiaomi" >nul
if errorlevel 1 (echo AUTOSTART: SKIPPED_NOT_XIAOMI >> "%LOG%" & exit /b 0)
rem HyperOS applies its reset a moment after the install, so the value must survive a wait. ping works without a console.
set /a TRIES=0
:retry
set /a TRIES+=1
"%ADB%" shell cmd appops set app.finanzas 10008 allow >> "%LOG%" 2>&1
ping -n 6 127.0.0.1 >nul
"%ADB%" shell cmd appops get app.finanzas 10008 | findstr /c:"MIUIOP(10008): allow" >nul
if not errorlevel 1 goto ok
if %TRIES% LSS 5 goto retry
echo AUTOSTART: FAILED >> "%LOG%"
echo Activa Inicio automatico de Finanzas en el telefono.
exit /b 1
:ok
echo AUTOSTART: OK after %TRIES% attempts >> "%LOG%"
echo Inicio automatico activo. Abre Finanzas para reconectar la captura.
exit /b 0
