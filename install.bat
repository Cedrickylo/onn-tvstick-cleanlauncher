@echo off
setlocal
cd /d "%~dp0"
where python >nul 2>&1
if %errorlevel% neq 0 (
    echo ERROR: Python 3 is not installed or not in PATH.
    echo Install Python 3 from https://www.python.org/downloads/ or run: winget install Python.Python.3
    pause
    exit /b 1
)
python install.py %*
if %errorlevel% neq 0 pause
