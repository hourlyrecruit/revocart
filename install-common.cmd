@echo off
setlocal
if not exist "%JAVA_HOME%\bin\java.exe" goto use_default
"%JAVA_HOME%\bin\java.exe" -version 2>&1 | findstr /C:"25." >nul
if errorlevel 1 goto use_default
goto run
:use_default
set "JAVA_HOME=C:\Users\jiten\.jdks\temurin-25"
:run
set "PATH=%JAVA_HOME%\bin;%PATH%"
echo Installing revocart-common with JDK 25...
call "%~dp0mvnw.cmd" -q -pl infrastructure/revocart-common install -DskipTests %*
if errorlevel 1 exit /b %errorlevel%
echo revocart-common installed. You can now open or build any service module.
