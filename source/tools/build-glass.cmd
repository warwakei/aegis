@echo off
setlocal
for /f "usebackq tokens=*" %%i in (`"%ProgramFiles(x86)%\Microsoft Visual Studio\Installer\vswhere.exe" -latest -products * -requires Microsoft.VisualStudio.Component.VC.Tools.x86.x64 -property installationPath`) do set "VSROOT=%%i"
call "%VSROOT%\VC\Auxiliary\Build\vcvars64.bat" || exit /b 1
cd /d "%~dp0.."
if not exist build\glass mkdir build\glass
dxc /T cs_6_5 /E main /O3 /Fh build\glass\trace.h /Vn traceCode tools\glass.hlsl || exit /b 1
dxc /T cs_6_5 /E main /O3 /Fh build\glass\live_trace.h /Vn liveCode tools\live_glass.hlsl || exit /b 1
cl /nologo /std:c++20 /EHsc /O2 /MT /LD /I"%JAVA_HOME%\include" /I"%JAVA_HOME%\include\win32" /Ibuild\glass tools\glass.cpp /Fo:build\glass\glass.obj /link d3d12.lib dxgi.lib /IMPLIB:build\glass\glass.lib /OUT:src\main\resources\natives\aegis-glass.dll
