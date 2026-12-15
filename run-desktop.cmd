@echo off
setlocal
pushd "%~dp0" || exit /b 1
set "JAR=low-carbon-system.jar"
if not exist "%JAR%" set "JAR=target\low-carbon-system.jar"
if not exist "%JAR%" (
  echo Cannot find low-carbon-system.jar. Extract the complete package or run mvn package.
  goto :failed
)
set "JVM="
if defined JAVA_HOME call :check "%JAVA_HOME%\bin\java.exe"
if not defined JVM for /d %%D in ("%ProgramFiles%\Java\jdk-*" "%ProgramFiles%\Eclipse Adoptium\jdk-*") do if not defined JVM call :check "%%~fD\bin\java.exe"
if not defined JVM for /f "delims=" %%J in ('where java.exe 2^>nul') do if not defined JVM call :check "%%J"
if not defined JVM (
  echo Java 17 or later is required. Check JAVA_HOME or PATH.
  goto :failed
)
"%JVM%" -jar "%JAR%"
if errorlevel 1 (
  echo Application failed to start. Check Java, write access and the logs directory.
  goto :failed
)
popd
exit /b 0

:check
if not exist "%~1" exit /b 0
for /f "tokens=1,3" %%V in ('call "%~1" -XshowSettings:properties -version 2^>^&1') do if "%%V"=="java.specification.version" (
  for /f "tokens=1 delims=." %%M in ("%%W") do if %%M GEQ 17 set "JVM=%~1"
)
exit /b 0

:failed
popd
pause
exit /b 1
