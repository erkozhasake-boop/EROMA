@echo off
setlocal EnableExtensions
cd /d "%~dp0"
set "JAVAC_EXE="
set "JAR_EXE="
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\javac.exe" set "JAVAC_EXE=%JAVA_HOME%\bin\javac.exe"
if not defined JAVAC_EXE for /f "delims=" %%J in ('where javac 2^>nul') do if not defined JAVAC_EXE set "JAVAC_EXE=%%J"
if not defined JAVAC_EXE for /d %%D in ("%USERPROFILE%\.jdks\*") do if not defined JAVAC_EXE if exist "%%~fD\bin\javac.exe" set "JAVAC_EXE=%%~fD\bin\javac.exe"
if not defined JAVAC_EXE (
 echo ERROR: JDK not found.
 pause
 exit /b 1
)
for %%J in ("%JAVAC_EXE%") do set "JAR_EXE=%%~dpJjar.exe"
if not exist "%JAR_EXE%" (
 echo ERROR: jar.exe not found.
 pause
 exit /b 1
)
if exist build rmdir /s /q build
mkdir build
"%JAVAC_EXE%" --release 21 -encoding UTF-8 -d build "src\main\java\kz\darihana\DarihanaApplication.java"
if errorlevel 1 goto fail
xcopy /E /I /Y "src\main\resources\public" "build\public" >nul
"%JAR_EXE%" cfe "Darihana.jar" kz.darihana.DarihanaApplication -C build .
if errorlevel 1 goto fail
echo Build successful: Darihana.jar
pause
exit /b 0
:fail
echo ERROR: Build failed.
pause
exit /b 1
