@echo off
REM build-win.cmd - RML Studio Windows build wrapper.
REM Requires JDK 25 and Maven (Maven 3.9+, JDK 25) - the pom enforces both;
REM these checks fail fast with a readable message instead of a Maven stack.
REM Optional: JAVA_HOME, MVN (full path to mvn.cmd), RPKG_HOME.
setlocal
cd /d "%~dp0.."

if not defined JAVA_HOME if exist "%USERPROFILE%\scoop\apps\temurin25-jdk\current\bin\java.exe" set "JAVA_HOME=%USERPROFILE%\scoop\apps\temurin25-jdk\current"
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
copy /y target\rmls-1.0.0.jar rmls-1.0.0-win.jar >nul
echo [build-win] package OK -^> rmls-1.0.0-win.jar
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
rem user flow first, restore after staging, stage demo files only when absent.
set "RML_FLOW_BACKUP=%TEMP%\rml-user-flows"
if exist dist-win\RMLStudio\rmflow\"My Flows"\*.rmls (
    if exist "%RML_FLOW_BACKUP%" rmdir /s /q "%RML_FLOW_BACKUP%"
    mkdir "%RML_FLOW_BACKUP%"
    copy /y dist-win\RMLStudio\rmflow\"My Flows"\*.rmls "%RML_FLOW_BACKUP%" >nul
)
if exist dist-win\RMLStudio rmdir /s /q dist-win\RMLStudio
if exist dist-win\RMLStudio (
    echo [build-win] dist-win\RMLStudio is in use - close RMLStudio.exe and retry.
    exit /b 1
)
rem stage a clean M1 runtime layout — --input . would copy the whole project
rem (src/target/devdoc/dist-win/.m2) into the image and pollute the cfg classpath
if exist dist-win\stage rmdir /s /q dist-win\stage
mkdir dist-win\stage
copy /y rmls-1.0.0-win.jar dist-win\stage\ >nul || exit /b 1
rem thirdparty must sit beside the jar: the manifest Class-Path is relative
xcopy /e /i /y thirdparty dist-win\stage\thirdparty >nul || exit /b 1
call "%JAVA_HOME%\bin\jpackage" --type app-image --name RMLStudio --input dist-win\stage --main-jar rmls-1.0.0-win.jar --java-options "--add-exports=java.desktop/sun.awt.shell=ALL-UNNAMED" --dest dist-win || exit /b 1
rmdir /s /q dist-win\stage
rem ONE ROOT: applicationPath resolves to the image root (the parent of app\,
rem found by the marker walk in RMAppContext). Every runtime asset must live
rem there, beside rmflow/ and logs/ - assets left under app\ would be one
rem level away from the root and invisible to the app.
xcopy /e /i /y data dist-win\RMLStudio\data >nul || exit /b 1
xcopy /e /i /y Test dist-win\RMLStudio\Test >nul || exit /b 1
copy /y *.theme dist-win\RMLStudio\ >nul || exit /b 1
mkdir "dist-win\RMLStudio\rmflow\My Flows"
if exist "%RML_FLOW_BACKUP%\*.rmls" copy /y "%RML_FLOW_BACKUP%\*.rmls" "dist-win\RMLStudio\rmflow\My Flows\" >nul
for %%f in (data\my\*.rmls) do if not exist "dist-win\RMLStudio\rmflow\My Flows\%%~nxf" copy /y "%%f" "dist-win\RMLStudio\rmflow\My Flows\" >nul
rem runtime logging — SystemLogger loads <root>/log4j.properties (era design,
rem file never shipped inside the jar); logs/ must pre-exist for the appender
mkdir "dist-win\RMLStudio\logs"
copy /y log4j.properties "dist-win\RMLStudio\log4j.properties" >nul || exit /b 1
echo [build-win] app-image OK -^> dist-win\RMLStudio
exit /b 0
