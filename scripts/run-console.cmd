@echo off
REM run-console.cmd - starts the studio with the console attached, so the
REM engine's output (the R session echo, the flow's log) is visible in this
REM window. The RMLStudio.exe launcher hides it.
REM
REM The jar is found wherever the last build left it: the image layout (this
REM file beside app\), the image built under dist\, or the bare package jar
REM under dist\ — the repo copy of this script works too.
REM
REM A .rmls path may be given as an argument - the studio opens that flow.
REM This file is copied into the image by scripts\build-win.cmd app-image.
setlocal enabledelayedexpansion
set "APP_HOME=%~dp0"
for %%I in ("%APP_HOME%") do set "APP_HOME=%%~fI"

set "JAR="
if exist "%APP_HOME%\app\rmls-1.0.0-win.jar" set "JAR=%APP_HOME%\app\rmls-1.0.0-win.jar"
if not defined JAR if exist "%APP_HOME%\dist\RMLStudio\app\rmls-1.0.0-win.jar" set "JAR=%APP_HOME%\dist\RMLStudio\app\rmls-1.0.0-win.jar"
if not defined JAR if exist "%APP_HOME%\..\dist\rmls-1.0.0-win.jar" set "JAR=%APP_HOME%\..\dist\rmls-1.0.0-win.jar"
if not defined JAR (
    echo [run-console] no studio jar found - build it first ^(scripts\build-win.cmd app-image^).
    pause
    exit /b 1
)

REM the run directory is what the app resolves its root from: the image
REM root for the image layouts, the repository root for the bare jar
set "RUN_DIR=%APP_HOME%"
if "%JAR%"=="%APP_HOME%\dist\RMLStudio\app\rmls-1.0.0-win.jar" set "RUN_DIR=%APP_HOME%\dist\RMLStudio"
if "%JAR%"=="%APP_HOME%\..\dist\rmls-1.0.0-win.jar" for %%I in ("%APP_HOME%\..") do set "RUN_DIR=%%~fI"
cd /d "%RUN_DIR%"

if not defined JAVA_HOME if exist "%USERPROFILE%\scoop\apps\temurin25-jdk\current\bin\java.exe" set "JAVA_HOME=%USERPROFILE%\scoop\apps\temurin25-jdk\current"
if defined JAVA_HOME "%JAVA_HOME%\bin\java.exe" -version 2>&1 | findstr /c:"25." >nul
if errorlevel 1 if exist "%USERPROFILE%\scoop\apps\temurin25-jdk\current\bin\java.exe" (
    REM a preset JAVA_HOME that is not JDK 25 falls back to the known one -
    REM the jar is built for 25 and older runtimes cannot load it
    set "JAVA_HOME=%USERPROFILE%\scoop\apps\temurin25-jdk\current"
)
if not defined JAVA_HOME (
    echo [run-console] JAVA_HOME is not set - point it at a JDK 25 install ^(Temurin recommended^).
    pause
    exit /b 1
)

"%JAVA_HOME%\bin\java.exe" --add-exports=java.desktop/sun.awt.shell=ALL-UNNAMED -jar "%JAR%" %*
pause
