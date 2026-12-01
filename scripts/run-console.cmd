@echo off
REM run-console.cmd - starts the studio with the console attached, so the
REM engine's output (the R session echo, the flow's log) is visible in this
REM window. The RMLStudio.exe launcher hides it.
REM
REM The image ships a runtime without java.exe (jpackage keeps the launchers
REM out of it), so the studio runs on the JDK 25 it was built with.
REM
REM A .rmls path may be given as an argument - the studio opens that flow.
REM This file is copied into the image by scripts\build-win.cmd app-image.
REM
REM %~dp0 is relative when the script is called with a relative path, so the
REM home is resolved to a full path before anything is addressed.
set "APP_HOME=%~dp0"
for %%I in ("%APP_HOME%") do set "APP_HOME=%%~fI"
cd /d "%APP_HOME%"
if not defined JAVA_HOME if exist "%USERPROFILE%\scoop\apps\temurin25-jdk\current\bin\java.exe" set "JAVA_HOME=%USERPROFILE%\scoop\apps\temurin25-jdk\current"
if not defined JAVA_HOME (
    echo [run-console] JAVA_HOME is not set - point it at a JDK 25 install ^(Temurin recommended^).
    exit /b 1
)
"%JAVA_HOME%\bin\java.exe" --add-exports=java.desktop/sun.awt.shell=ALL-UNNAMED -jar "%APP_HOME%\app\rmls-1.0.0-win.jar" %*
pause
