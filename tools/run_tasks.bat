@echo off
rem Runs the Gradle tasks listed in tools\tasks.txt. Log: tools\tasks_log.txt
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0run_tasks.ps1"
exit
