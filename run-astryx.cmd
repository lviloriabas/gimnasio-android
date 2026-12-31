@echo off
setlocal
title Gym Tracker Astryx
"%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe" -NoProfile -File "%~dp0run-emulator.ps1" -Astryx
if errorlevel 1 (
    echo No se pudo abrir Gym Tracker Astryx.
    pause
    exit /b 1
)
exit /b 0
