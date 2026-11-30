@echo off
setlocal EnableExtensions
cd /d "%~dp0"
set "JAVA_EXE="
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
if not defined JAVA_EXE for /f "delims=" %%J in ('where java 2^>nul') do if not defined JAVA_EXE set "JAVA_EXE=%%J"
if not defined JAVA_EXE if exist "%USERPROFILE%\.jdks\temurin-21.0.13.1\bin\java.exe" set "JAVA_EXE=%USERPROFILE%\.jdks\temurin-21.0.13.1\bin\java.exe"
if not defined JAVA_EXE for /d %%D in ("%USERPROFILE%\.jdks\*") do if not defined JAVA_EXE if exist "%%~fD\bin\java.exe" set "JAVA_EXE=%%~fD\bin\java.exe"
if not defined JAVA_EXE (
 echo ERROR: Java not found. Install Java 21 or set JAVA_HOME.
 pause
 exit /b 1
)
if not exist "Darihana.jar" (
 echo ERROR: Darihana.jar not found. Extract the entire ZIP archive.
 pause
 exit /b 1
)
echo Starting Darihana on http://localhost:8080
echo Keep this window open while using the website.
echo Java: "%JAVA_EXE%"
"%JAVA_EXE%" -Dfile.encoding=UTF-8 -jar "Darihana.jar" --open
if errorlevel 1 echo ERROR: Server exited with an error. Check the message above.
echo Server stopped.
pause
