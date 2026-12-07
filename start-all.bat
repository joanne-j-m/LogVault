@echo off
start "LogVault Backend" cmd /k ""%~dp0start-backend.bat""
timeout /t 6 /nobreak >nul
start "LogVault Frontend" cmd /k ""%~dp0start-frontend.bat""
timeout /t 5 /nobreak >nul
start http://localhost:5173