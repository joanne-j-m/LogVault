@echo off
call "%~dp0build-backend.bat"
if errorlevel 1 (
  pause
  exit /b 1
)
cd /d "%~dp0backend"
java -cp out logvault.Main