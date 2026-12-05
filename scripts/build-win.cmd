@echo off
REM build-win.cmd - RML Studio Windows build wrapper.
REM Requires JDK 25 and Maven (Maven 3.9+, JDK 25) - the pom enforces both;
REM these checks fail fast with a readable message instead of a Maven stack.
REM Optional: JAVA_HOME, MVN (full path to mvn.cmd), RPKG_HOME.
setlocal
cd /d "%~dp0.."

if not defined JAVA_HOME if exist "%USERPROFILE%\scoop\apps\temurin25-jdk\current\bin\java.exe" set "JAVA_HOME=%USERPROFILE%\scoop\apps\temurin25-jdk\current"
REM a preset JAVA_HOME that is not JDK 25 (a developer shell pointing at an
REM older runtime) falls back to the known Temurin 25 instead of refusing
if defined JAVA_HOME "%JAVA_HOME%\bin\java" -version 2>&1 | findstr /c:"25." >nul
if errorlevel 1 if exist "%USERPROFILE%\scoop\apps\temurin25-jdk\current\bin\java.exe" (
    echo [build-win] JAVA_HOME is not JDK 25 - falling back to the scoop Temurin 25.
    set "JAVA_HOME=%USERPROFILE%\scoop\apps\temurin25-jdk\current"
)
if not defined JAVA_HOME (
    echo [build-win] JAVA_HOME is not set - point it at a JDK 25 install ^(Temurin recommended^).
    exit /b 1
)
set "PATH=%JAVA_HOME%\bin;%PATH%"
"%JAVA_HOME%\bin\java" -version 2>&1 | findstr /c:"25." >nul || (
    echo [build-win] JDK 25 required, found:
    "%JAVA_HOME%\bin\java" -version
    exit /b 1
)

if not defined MVN for /f "delims=" %%i in ('where mvn.cmd 2^>nul') do set "MVN=%%i"
if not defined MVN if exist "%USERPROFILE%\scoop\apps\maven\current\bin\mvn.cmd" set "MVN=%USERPROFILE%\scoop\apps\maven\current\bin\mvn.cmd"
if not defined MVN (
    echo [build-win] Maven not found - set MVN or put mvn.cmd on PATH.
    exit /b 1
)
if not defined RPKG_HOME if exist "%USERPROFILE%\scoop\apps\r\current\bin" set "RPKG_HOME=%USERPROFILE%\scoop\apps\r\current"
echo [build-win] JAVA_HOME=%JAVA_HOME%

if "%1"=="package" goto :package
if "%1"=="test" goto :test
if "%1"=="app-image" goto :appimage
echo usage: build-win.cmd package^|test^|app-image & exit /b 2

:package
cd /d "%~dp0.."
call "%MVN%" -q -Dmaven.repo.local=.m2 package || exit /b 1
if not exist dist mkdir dist
copy /y target\rmls-1.0.0.jar dist\rmls-1.0.0-win.jar >nul
echo [build-win] package OK -^> dist\rmls-1.0.0-win.jar
exit /b 0

:test
cd /d "%~dp0.."
call "%MVN%" -Dmaven.repo.local=.m2 verify || exit /b 1
echo [build-win] verify OK -^> all *ProbeIT rows
exit /b 0

:appimage
cd /d "%~dp0.."
rem always repackage: a stale -win jar silently ships old code (this trap bit twice)
call "%~f0" package || exit /b 1
rem USER DATA GUARD - user flows live in the image at rmflow\My Flows; a rebuild
rem must never destroy them (2026-11-19: a rebuild reset the human's configured
rem alumni.rmls to the pristine demo - close-out incident). Back up every
rem user flow first, restore after staging. A file that is byte-identical to
rem the demo flow of the same name is a copy an earlier build seeded into
rem My Flows, not the user's own work - it is dropped from the backup.
set "RML_FLOW_BACKUP=%TEMP%\rml-user-flows"
if exist dist\RMLStudio\rmflow\"My Flows"\*.rmls (
    if exist "%RML_FLOW_BACKUP%" rmdir /s /q "%RML_FLOW_BACKUP%"
    mkdir "%RML_FLOW_BACKUP%"
    for %%f in ("dist\RMLStudio\rmflow\My Flows\*.rmls") do (
        fc /b "%%f" "demo\flows\%%~nxf" >nul 2>&1 || copy /y "%%f" "%RML_FLOW_BACKUP%\" >nul
    )
)
rem the app must be closed before the image is removed: deleting first and
rem checking afterwards leaves a half-deleted image behind
tasklist /fi "IMAGENAME eq RMLStudio.exe" 2>nul | findstr /i "RMLStudio.exe" >nul && (
    echo [build-win] RMLStudio.exe is running - close the app and retry.
    exit /b 1
)
rem a studio runs as RMLStudio.exe (the image launcher) or as java.exe
rem holding the app jar (the console launcher) - catch both shapes
set "STUDIO_RUNNING=0"
tasklist /FI "IMAGENAME eq RMLStudio.exe" 2>nul | find /I "RMLStudio.exe" >nul && set "STUDIO_RUNNING=1"
powershell -NoProfile -Command "if (Get-CimInstance Win32_Process -Filter \"Name='java.exe'\" | Where-Object { $_.CommandLine -like '*rmls-1.0.0-win.jar*' }) { exit 0 } else { exit 1 }" >nul 2>&1 && set "STUDIO_RUNNING=1"
if "%STUDIO_RUNNING%"=="1" (
    choice /C YN /N /T 20 /D Y /M "A studio is running - close it and rebuild? [Y/n (20s auto-yes)]"
    if errorlevel 2 (
        echo [build-win] kept the running studio - rebuild cancelled.
        exit /b 1
    )
    taskkill /f /im RMLStudio.exe >nul 2>&1
    powershell -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"Name='java.exe'\" | Where-Object { $_.CommandLine -like '*rmls-1.0.0-win.jar*' } | ForEach-Object { Stop-Process -Id $_.ProcessId -Force }" >nul 2>&1
    timeout /t 2 /nobreak >nul
)
if exist dist\RMLStudio rmdir /s /q dist\RMLStudio
if exist dist\RMLStudio (
    echo [build-win] dist\RMLStudio could not be removed - close RMLStudio.exe and retry.
    exit /b 1
)
rem stage a clean runtime layout — --input . would copy the whole project
rem (src/target/docs/dist/.m2) into the image and pollute the cfg classpath
if exist dist\stage rmdir /s /q dist\stage
mkdir dist\stage
copy /y dist\rmls-1.0.0-win.jar dist\stage\ >nul || exit /b 1
rem thirdparty must sit beside the jar: the manifest Class-Path is relative
xcopy /e /i /y thirdparty dist\stage\thirdparty >nul || exit /b 1
call "%JAVA_HOME%\bin\jpackage" --type app-image --name RMLStudio --input dist\stage --main-jar rmls-1.0.0-win.jar --java-options "--add-exports=java.desktop/sun.awt.shell=ALL-UNNAMED" --icon packaging\app.ico --dest dist || exit /b 1
rem jpackage can still hold a directory handle for a moment; retry the cleanup
rmdir /s /q dist\stage 2>nul
if exist dist\stage rmdir /s /q dist\stage 2>nul
rem ONE ROOT: applicationPath resolves to the image root (the parent of app\,
rem found by the marker walk in RMAppContext). Every runtime asset must live
rem there, beside rmflow/ and logs/ - assets left under app\ would be one
rem level away from the root and invisible to the app. Themes ship inside the
rem jar (src/main/resources/themes), so only demo content and the editable
rem logging config are staged here.
xcopy /e /i /y demo dist\RMLStudio\demo >nul || exit /b 1
xcopy /e /i /y config dist\RMLStudio\config >nul || exit /b 1
rem the console launcher rides with the image: the rebuild removes the whole
rem image, so a launcher that only lived there would vanish on every build
copy /y scripts\run-console.cmd dist\RMLStudio\run-console.cmd >nul || exit /b 1
mkdir "dist\RMLStudio\rmflow\My Flows"
rem the demo flows live in the read-only demo tree (demo/flows); "My Flows"
rem holds the user's own flows only, so nothing is seeded into it
if exist "%RML_FLOW_BACKUP%\*.rmls" copy /y "%RML_FLOW_BACKUP%\*.rmls" "dist\RMLStudio\rmflow\My Flows\" >nul
rem runtime logging — SystemLogger loads <root>/config/log4j.properties from
rem the staged config/; logs/ must pre-exist for the appender
mkdir "dist\RMLStudio\logs"
echo [build-win] app-image OK -^> dist\RMLStudio
exit /b 0
