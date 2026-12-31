@echo off
setlocal
pushd "%~dp0source" || exit /b 1
if not defined JAVA_HOME (
    for /d %%J in ("%ProgramFiles%\Java\jdk-21*" "%ProgramFiles%\Eclipse Adoptium\jdk-21*") do if exist "%%~fJ\bin\javac.exe" set "JAVA_HOME=%%~fJ"
)
call gradlew.bat runClient --console=plain %*
set "result=%ERRORLEVEL%"
popd
if not "%result%"=="0" if "%~1"=="" pause
exit /b %result%
