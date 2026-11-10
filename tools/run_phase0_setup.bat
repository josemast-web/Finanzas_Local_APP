@echo off
rem Double-click to run Phase 0 setup and checks. Log: tools\phase0_log.txt
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0run_phase0_setup.ps1"
echo.
echo Finished. Log saved to tools\phase0_log.txt
pause
