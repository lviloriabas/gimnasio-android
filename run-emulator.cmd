@echo off
setlocal
title Gym Tracker
"%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe" -NoProfile -File "%~dp0run-emulator.ps1"
if errorlevel 1 (
    echo No se pudo abrir Gym Tracker.
    pause
    exit /b 1
)
