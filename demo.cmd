@echo off
cd /d "%~dp0"
where pwsh >nul 2>nul
if errorlevel 1 (
  powershell.exe -NoProfile -File "%~dp0demo.ps1" -DbPort 13388
) else (
  pwsh.exe -NoProfile -File "%~dp0demo.ps1" -DbPort 13388
)
pause
