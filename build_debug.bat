@echo off
setlocal
where python >nul 2>nul
if errorlevel 1 goto use_py
python "%~dp0tools\project_tool.py" build
exit /b %errorlevel%
:use_py
where py >nul 2>nul
if errorlevel 1 goto missing_python
py -3 "%~dp0tools\project_tool.py" build
exit /b %errorlevel%
:missing_python
echo ERROR: Install Python 3.10 or newer and enable its PATH entry.
exit /b 1
