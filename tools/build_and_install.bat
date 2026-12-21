@echo off
rem Builds the debug APK and installs it over the existing app (keeps data). Log: tools\build_install_log.txt
setlocal
cd /d "%~dp0.."
set "LOG=%~dp0build_install_log.txt"
if exist "C:\Program Files\Android\Android Studio\jbr\bin\java.exe" set "JAVA_HOME=C:\Program Files\Android\Android Studio\jbr"
if not defined ANDROID_HOME set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"
set "ADB=%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe"
echo START %DATE% %TIME% > "%LOG%"
call .\gradlew.bat --console=plain :app:assembleDebug >> "%LOG%" 2>&1
if errorlevel 1 (echo RESULT: BUILD_FAILED >> "%LOG%" & echo Build fallo. Revisa tools\build_install_log.txt & pause & exit /b 1)
"%ADB%" devices >> "%LOG%" 2>&1
"%ADB%" install --no-streaming -r app\build\outputs\apk\debug\app-debug.apk >> "%LOG%" 2>&1
if errorlevel 1 (echo RESULT: INSTALL_FAILED >> "%LOG%" & echo Instalacion fallo. Revisa el telefono y el log. & pause & exit /b 1)
call "%~dp0restore_autostart.bat" "%LOG%"
echo RESULT: OK >> "%LOG%"
echo Listo: app instalada.
pause
