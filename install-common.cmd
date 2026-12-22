@echo off
setlocal
if not defined JAVA_HOME goto missing
if not exist "%JAVA_HOME%\bin\java.exe" goto missing
set "JVER="
for /f "tokens=3" %%v in ('"%JAVA_HOME%\bin\java.exe" -version 2^>^&1 ^| findstr /i "version"') do set "JVER=%%~v"
if not "%JVER:~0,3%"=="25." goto wrong
set "PATH=%JAVA_HOME%\bin;%PATH%"
echo Installing revocart-common with JDK 25...
call "%~dp0mvnw.cmd" -q -pl infrastructure/revocart-common install -DskipTests %*
if errorlevel 1 exit /b %errorlevel%
echo revocart-common installed. You can now open or build any service module.
exit /b 0
:missing
echo ERROR: JAVA_HOME is not set or does not point to a JDK. 1>&2
echo Set JAVA_HOME to JDK 25 and run this script again. 1>&2
exit /b 1
:wrong
echo ERROR: RevoCart requires JDK 25, but JAVA_HOME points to Java %JVER%. 1>&2
echo Set JAVA_HOME to JDK 25 and run this script again. 1>&2
exit /b 1
