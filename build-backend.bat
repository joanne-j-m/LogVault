@echo off
cd /d "%~dp0backend"
echo Compiling backend...
powershell -NoProfile -Command "javac -d out (Get-ChildItem -Recurse src -Filter *.java).FullName; exit $LASTEXITCODE"
if errorlevel 1 (
  echo COMPILE FAILED
  exit /b 1
)
echo Compile OK