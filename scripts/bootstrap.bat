@echo off
rem One-time bootstrap: installs the vendored thirdparty jars into the project-local
rem Maven repo (.m2) so the reactor can resolve them, and copies the reload4j jar into
rem thirdparty/ so the shipped/runtime classpath equals the jar manifest's Class-Path.
rem Requires mvn on PATH (or the MVN variable) and the JDK the build will use (25).
setlocal
cd /d "%~dp0.."
if "%MVN%"=="" set MVN=mvn
set REPO=%CD%\.m2

call "%MVN%" -q install:install-file -Dmaven.repo.local="%REPO%" -Dfile="thirdparty/jgraph-1.0.jar" -DgroupId=com.thirdparty -DartifactId="jgraph" -Dversion="1.0" -Dpackaging=jar
if errorlevel 1 exit /b 1
call "%MVN%" -q install:install-file -Dmaven.repo.local="%REPO%" -Dfile="thirdparty/l2fprod-common-all-1.0.jar" -DgroupId=com.thirdparty -DartifactId="l2fprod-common-all" -Dversion="1.0" -Dpackaging=jar
if errorlevel 1 exit /b 1
call "%MVN%" -q install:install-file -Dmaven.repo.local="%REPO%" -Dfile="thirdparty/l2fprod-common-buttonbar-1.0.jar" -DgroupId=com.thirdparty -DartifactId="l2fprod-common-buttonbar" -Dversion="1.0" -Dpackaging=jar
if errorlevel 1 exit /b 1
call "%MVN%" -q install:install-file -Dmaven.repo.local="%REPO%" -Dfile="thirdparty/l2fprod-common-directorychooser-1.0.jar" -DgroupId=com.thirdparty -DartifactId="l2fprod-common-directorychooser" -Dversion="1.0" -Dpackaging=jar
if errorlevel 1 exit /b 1
call "%MVN%" -q install:install-file -Dmaven.repo.local="%REPO%" -Dfile="thirdparty/l2fprod-common-fontchooser-1.0.jar" -DgroupId=com.thirdparty -DartifactId="l2fprod-common-fontchooser" -Dversion="1.0" -Dpackaging=jar
if errorlevel 1 exit /b 1
call "%MVN%" -q install:install-file -Dmaven.repo.local="%REPO%" -Dfile="thirdparty/l2fprod-common-outlookbar-1.0.jar" -DgroupId=com.thirdparty -DartifactId="l2fprod-common-outlookbar" -Dversion="1.0" -Dpackaging=jar
if errorlevel 1 exit /b 1
call "%MVN%" -q install:install-file -Dmaven.repo.local="%REPO%" -Dfile="thirdparty/l2fprod-common-sandbox-1.0.jar" -DgroupId=com.thirdparty -DartifactId="l2fprod-common-sandbox" -Dversion="1.0" -Dpackaging=jar
if errorlevel 1 exit /b 1
call "%MVN%" -q install:install-file -Dmaven.repo.local="%REPO%" -Dfile="thirdparty/l2fprod-common-shared-1.0.jar" -DgroupId=com.thirdparty -DartifactId="l2fprod-common-shared" -Dversion="1.0" -Dpackaging=jar
if errorlevel 1 exit /b 1
call "%MVN%" -q install:install-file -Dmaven.repo.local="%REPO%" -Dfile="thirdparty/l2fprod-common-sheet-1.0.jar" -DgroupId=com.thirdparty -DartifactId="l2fprod-common-sheet" -Dversion="1.0" -Dpackaging=jar
if errorlevel 1 exit /b 1
call "%MVN%" -q install:install-file -Dmaven.repo.local="%REPO%" -Dfile="thirdparty/l2fprod-common-springrcp-1.0.jar" -DgroupId=com.thirdparty -DartifactId="l2fprod-common-springrcp" -Dversion="1.0" -Dpackaging=jar
if errorlevel 1 exit /b 1
call "%MVN%" -q install:install-file -Dmaven.repo.local="%REPO%" -Dfile="thirdparty/l2fprod-common-tasks-1.0.jar" -DgroupId=com.thirdparty -DartifactId="l2fprod-common-tasks" -Dversion="1.0" -Dpackaging=jar
if errorlevel 1 exit /b 1
call "%MVN%" -q install:install-file -Dmaven.repo.local="%REPO%" -Dfile="thirdparty/l2fprod-common-totd-1.0.jar" -DgroupId=com.thirdparty -DartifactId="l2fprod-common-totd" -Dversion="1.0" -Dpackaging=jar
if errorlevel 1 exit /b 1
call "%MVN%" -q install:install-file -Dmaven.repo.local="%REPO%" -Dfile="thirdparty/tinylaf-1.0.jar" -DgroupId=com.thirdparty -DartifactId="tinylaf" -Dversion="1.0" -Dpackaging=jar
if errorlevel 1 exit /b 1
call "%MVN%" -q install:install-file -Dmaven.repo.local="%REPO%" -Dfile="thirdparty/IKExpression2.0-1.0.jar" -DgroupId=com.thirdparty -DartifactId="IKExpression2.0" -Dversion="1.0" -Dpackaging=jar
if errorlevel 1 exit /b 1
call "%MVN%" -q install:install-file -Dmaven.repo.local="%REPO%" -Dfile="thirdparty/swing-layout-1.0.jar" -DgroupId=com.thirdparty -DartifactId="swing-layout" -Dversion="1.0" -Dpackaging=jar
if errorlevel 1 exit /b 1
call "%MVN%" -q install:install-file -Dmaven.repo.local="%REPO%" -Dfile="thirdparty/grappa1_2-1.0.jar" -DgroupId=com.thirdparty -DartifactId="grappa1_2" -Dversion="1.0" -Dpackaging=jar
if errorlevel 1 exit /b 1

rem reload4j: fetch into .m2 from Central, then ship it too (thirdparty/ = 17 jars)
call "%MVN%" -q -Dmaven.repo.local="%REPO%" dependency:get -Dartifact=ch.qos.reload4j:reload4j:1.2.25
if errorlevel 1 exit /b 1
copy /y "%REPO%\ch\qos\reload4j\reload4j\1.2.25\reload4j-1.2.25.jar" thirdparty\ >nul
if errorlevel 1 exit /b 1
echo bootstrap complete
exit /b 0
