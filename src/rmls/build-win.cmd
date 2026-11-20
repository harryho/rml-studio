@echo off
REM build-win.cmd - RML Studio Windows build wrapper (milestone 1, rev-4 human decision).
REM Pins the JDK: the host's global JAVA_HOME and PATH java are Temurin 21 (Verified,
REM windows-environment-preflight-2026-11-15.md SS1) - Maven would silently build under 21.
set "JAVA_HOME=C:\Users\harry\scoop\apps\temurin25-jdk\current"
set "PATH=%JAVA_HOME%\bin;C:\Users\harry\scoop\apps\maven\current\bin;%PATH%"
set "RPKG_HOME=C:\Users\harry\scoop\apps\r\current"
echo [build-win] JAVA_HOME=%JAVA_HOME%
java -version
"%JAVA_HOME%\bin\java" -version 2>&1 | findstr /c:"25." || (echo [build-win] JDK pin FAILED & exit /b 1)
set "MVN=C:\Users\harry\scoop\apps\maven\current\bin\mvn.cmd"

if "%1"=="package" goto :package
if "%1"=="test" goto :test
if "%1"=="app-image" goto :appimage
echo usage: build-win.cmd package^|test^|app-image & exit /b 2

:package
cd /d "%~dp0"
call "%MVN%" -q -Dmaven.repo.local=.m2 package || exit /b 1
copy /y target\rmls-1.0.0.jar rmls-1.0.0-win.jar >nul
echo [build-win] package OK -^> rmls-1.0.0-win.jar
exit /b 0

:test
cd /d "%~dp0"
call "%MVN%" -Dmaven.repo.local=.m2 test -Dtest="LogProbeIT,BridgeProbeIT,FamilyProbeIT,EvalProbeIT,ExplainProbeIT,TextWindowProbeIT,FlowProbeIT,ImportProbeIT,Rm4esProbeIT" -DfailIfNoTests=false || exit /b 1
echo [build-win] test OK
exit /b 0

:appimage
cd /d "%~dp0"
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
rem stage a clean M1 runtime layout — --input . would copy the whole project
rem (src/target/devdoc/dist-win/.m2) into the image and pollute the cfg classpath
if exist dist-win\stage rmdir /s /q dist-win\stage
mkdir dist-win\stage
copy /y rmls-1.0.0-win.jar dist-win\stage\ >nul || exit /b 1
xcopy /e /i /y data dist-win\stage\data >nul || exit /b 1
xcopy /e /i /y Test dist-win\stage\Test >nul || exit /b 1
xcopy /e /i /y icons dist-win\stage\icons >nul || exit /b 1
copy /y Default.theme dist-win\stage\Default.theme >nul || exit /b 1
xcopy /e /i /y thirdparty dist-win\stage\thirdparty >nul || exit /b 1
copy /y *.theme dist-win\stage\ >nul || exit /b 1
call "%JAVA_HOME%\bin\jpackage" --type app-image --name RMLStudio --input dist-win\stage --main-jar rmls-1.0.0-win.jar --java-options "--add-exports=java.desktop/sun.awt.shell=ALL-UNNAMED" --dest dist-win || exit /b 1
rmdir /s /q dist-win\stage
rem applicationPath = the process CWD = the app-image ROOT (not app\) —
rem RMAppContext.derivePaths appends rmflow/My Flows to it; era parity keeps
rem the flow library there. jpackage --input would land it under app\ — wrong.
rem RML theme at the image root — TinyLaF resolves it from the process CWD
copy /y Default.theme dist-win\RMLStudio\Default.theme >nul || exit /b 1
mkdir "dist-win\RMLStudio\rmflow\My Flows"
if exist "%RML_FLOW_BACKUP%\*.rmls" copy /y "%RML_FLOW_BACKUP%\*.rmls" "dist-win\RMLStudio\rmflow\My Flows\" >nul
for %%f in (data\my\*.rmls) do if not exist "dist-win\RMLStudio\rmflow\My Flows\%%~nxf" copy /y "%%f" "dist-win\RMLStudio\rmflow\My Flows\" >nul
rem runtime logging — SystemLogger loads <root>/log4j.properties (era design,
rem file never shipped); logs/ must pre-exist for the RollingFileAppender
mkdir "dist-win\RMLStudio\logs"
copy /y log4j.properties "dist-win\RMLStudio\log4j.properties" >nul || exit /b 1
echo [build-win] app-image OK -^> dist-win\RMLStudio
exit /b 0
