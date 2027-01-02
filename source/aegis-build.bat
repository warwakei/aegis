@echo off
setlocal enabledelayedexpansion

set "ROOT_DIR=%~dp0"
set "DONE_DIR=%ROOT_DIR%..\DonePacks"

echo ===== Aegis Neo Build =====
echo.

REM One Gradle invocation = one Sentinel workflow
echo [1/4] Main: clean build...
cd /d "%ROOT_DIR%"
call gradlew.bat clean build %*
if %errorlevel% neq 0 (
    echo [FAIL] Main build failed!
    pause
    exit /b 1
)
echo [OK]
echo.

REM 3 -- Create DonePacks
if not exist "%DONE_DIR%" mkdir "%DONE_DIR%"

REM 4 -- Copy main jar (skip -sources and -nosplash)
echo [2/4] Copy main jar...
for %%f in ("%ROOT_DIR%build\libs\AegisNeo-*.jar") do (
    echo %%f | findstr /C:"-sources" /C:"-nosplash" >nul
    if errorlevel 1 (
        copy /Y "%%f" "%DONE_DIR%" >nul
        echo      %%~nxf
        goto :main_done
    )
)
:main_done
echo [OK]
echo.

REM 5 -- Launcher clean compileJava
echo [3/4] Launcher: clean compileJava...
cd /d "%~dp0launcher"
call gradlew.bat clean compileJava %*
if %errorlevel% neq 0 (
    echo [FAIL] Launcher compileJava failed!
    pause
    exit /b 1
)
echo [OK]
echo.

REM 6 -- Launcher build
echo [4/4] Launcher: build...
call gradlew.bat build %*
if %errorlevel% neq 0 (
    echo [FAIL] Launcher build failed!
    pause
    exit /b 1
)
echo [OK]
echo.

REM 7 -- Copy launcher jar
echo Copy launcher jar...
for %%f in ("%ROOT_DIR%launcher\build\libs\AegisUpdater*.jar") do (
    echo %%f | findstr /C:"-sources" >nul
    if errorlevel 1 (
        copy /Y "%%f" "%DONE_DIR%" >nul
        echo      %%~nxf
    )
)
echo [OK]
echo.

echo ===== Done =====
dir "%DONE_DIR%"
echo.

REM last findstr/copy may leave residue errorlevel -- finish clean
exit /b 0
