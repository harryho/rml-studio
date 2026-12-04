@echo off
REM run-win.cmd - build the studio and launch it.
REM
REM   run-win.cmd                build the app image, then launch it
REM   run-win.cmd --no-build     launch the image as it stands
REM   run-win.cmd --build-only   build the app image and stop
REM
REM The launch runs with the console attached, so the engine's output is
REM visible; the image's own launcher (RMLStudio.exe) hides it. A .rmls path
REM may be given as an argument - the studio opens that flow:
REM
REM   scripts\run-win.cmd --no-build demo\flows\keras-abalone.rmls
REM
REM The build does not run the test gate; use scripts\build-win.cmd test for
REM that (the *ProbeIT rows).
setlocal
REM %~dp0 is relative when the script is called with a relative path, so the
REM repository root is resolved to a full path first
set "REPO_HOME=%~dp0.."
for %%I in ("%REPO_HOME%") do set "REPO_HOME=%%~fI"
cd /d "%REPO_HOME%"

set "BUILD=1"
set "LAUNCH=1"
set "FLOW="

:parse
if "%~1"=="" goto parsed
if /i "%~1"=="--no-build" (set "BUILD=0" & shift & goto parse)
if /i "%~1"=="--build-only" (set "LAUNCH=0" & shift & goto parse)
if /i "%~1"=="--help" goto usage
if /i "%~1"=="-h" goto usage
set "FLOW=%~1"
shift
goto parse

:parsed
REM a flow given by a relative path belongs to the repository, not to the
REM image - resolve it before the launcher changes directory
if not "%FLOW%"=="" if exist "%REPO_HOME%\%FLOW%" for %%I in ("%REPO_HOME%\%FLOW%") do set "FLOW=%%~fI"
if "%BUILD%"=="1" (
    call "%REPO_HOME%\scripts\build-win.cmd" app-image || exit /b 1
)
if "%LAUNCH%"=="0" exit /b 0
if not exist "%REPO_HOME%\dist\RMLStudio\app\rmls-1.0.0-win.jar" (
    echo [run-win] there is no image to launch - build it first.
    exit /b 1
)
if not exist "%REPO_HOME%\dist\RMLStudio\run-console.cmd" (
    echo [run-win] the image has no launcher - rebuild it.
    exit /b 1
)
if not "%FLOW%"=="" call "%REPO_HOME%\dist\RMLStudio\run-console.cmd" "%FLOW%"
if not "%FLOW%"=="" exit /b %errorlevel%
call "%REPO_HOME%\dist\RMLStudio\run-console.cmd"
exit /b %errorlevel%

:usage
echo usage: scripts\run-win.cmd [--no-build^|--build-only] [flow.rmls]
echo   (no option)   build the app image, then launch the studio
echo   --no-build    launch the image as it stands
echo   --build-only  build the app image and stop
exit /b 2
