@echo off
REM register-file-association.cmd - make a double-clicked .rmls open in RML Studio.
REM Per-user registry (HKCU\Software\Classes) - no administrator rights needed.
REM Run it once after a build; re-run it after moving the studio.
setlocal
cd /d "%~dp0.."

if not defined APP_HOME set "APP_HOME=%CD%\dist\RMLStudio"
if not exist "%APP_HOME%\RMLStudio.exe" (
    echo [assoc] %APP_HOME%\RMLStudio.exe not found - build the app image first
    exit /b 1
)

set "KEY=HKCU\Software\Classes\RMLStudio.Flow"
reg add "HKCU\Software\Classes\.rmls" /ve /d "RMLStudio.Flow" /f >nul || exit /b 1
reg add "%KEY%" /ve /d "RML Studio Flow" /f >nul || exit /b 1
reg add "%KEY%\DefaultIcon" /ve /d "\"%APP_HOME%\RMLStudio.exe\",0" /f >nul || exit /b 1
reg add "%KEY%\shell\open\command" /ve /d "\"%APP_HOME%\RMLStudio.exe\" \"%%1\"" /f >nul || exit /b 1

echo [assoc] .rmls now opens with RML Studio (%APP_HOME%\RMLStudio.exe)
echo [assoc] Windows may need a moment to refresh the icon; new Explorer windows show it.
exit /b 0
