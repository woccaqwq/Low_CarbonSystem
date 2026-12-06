@echo off
setlocal
pushd "%~dp0"
set "JAR=target\low-carbon-system.jar"
if not exist "%JAR%" (
  echo Build the application with mvn package first.
  pause
  popd
  exit /b 1
)
set "JAVA=javaw.exe"
if exist "%JAVA_HOME%\bin\javaw.exe" set "JAVA=%JAVA_HOME%\bin\javaw.exe"
if exist "%ProgramFiles%\Java\latest\bin\javaw.exe" set "JAVA=%ProgramFiles%\Java\latest\bin\javaw.exe"
if exist "%ProgramFiles%\Java\jdk-26\bin\javaw.exe" set "JAVA=%ProgramFiles%\Java\jdk-26\bin\javaw.exe"
start "" "%JAVA%" -jar "%JAR%"
popd
