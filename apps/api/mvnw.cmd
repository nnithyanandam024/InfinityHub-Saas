@echo off
setlocal enabledelayedexpansion

set "SCRIPT_DIR=%~dp0"
set "MVN_EXEC="

REM Ensure Java 21+ is used by Maven even if system JAVA_HOME points to JDK 17 for Android
if exist "C:\Program Files\Java\jdk-21" (
  set "JAVA_HOME=C:\Program Files\Java\jdk-21"
) else (
  for /d %%J in ("C:\Program Files\Java\jdk-25*") do (
    if exist "%%J\bin\javac.exe" set "JAVA_HOME=%%J"
  )
)

where mvn >nul 2>nul
if %ERRORLEVEL%==0 (
  set "MVN_EXEC=mvn"
  goto :run
)

for /f "delims=" %%F in ('dir /b /s "%USERPROFILE%\.m2\wrapper\dists\mvn.cmd" 2^>nul') do (
  set "MVN_EXEC=%%F"
  goto :run
)

echo Maven not found in PATH or %USERPROFILE%\.m2\wrapper\dists. Downloading Maven 3.9.11...
powershell -NoProfile -Command "$distDir = Join-Path $env:USERPROFILE '.m2\wrapper\dists\apache-maven-3.9.11\bin-dist'; New-Item -ItemType Directory -Force -Path $distDir | Out-Null; $zip = Join-Path $distDir 'maven.zip'; Invoke-WebRequest -Uri 'https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/3.9.11/apache-maven-3.9.11-bin.zip' -OutFile $zip; Expand-Archive -Path $zip -DestinationPath $distDir -Force; Remove-Item $zip"

for /f "delims=" %%F in ('dir /b /s "%USERPROFILE%\.m2\wrapper\dists\mvn.cmd" 2^>nul') do (
  set "MVN_EXEC=%%F"
  goto :run
)

:run
if "%MVN_EXEC%"=="" (
  echo Failed to locate mvn.cmd
  exit /b 1
)

call "%MVN_EXEC%" -f "%SCRIPT_DIR%pom.xml" %*
exit /b %ERRORLEVEL%
