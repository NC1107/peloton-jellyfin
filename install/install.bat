@echo off
rem Double-click entry point for Windows: runs install.ps1 without changing the system's script policy.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0install.ps1" %*
pause
