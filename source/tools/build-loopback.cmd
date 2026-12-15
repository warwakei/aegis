@echo off
setlocal
for /f "usebackq tokens=*" %%i in (`"%ProgramFiles(x86)%\Microsoft Visual Studio\Installer\vswhere.exe" -latest -products * -requires Microsoft.VisualStudio.Component.VC.Tools.x86.x64 -property installationPath`) do set "VSROOT=%%i"
call "%VSROOT%\VC\Auxiliary\Build\vcvars64.bat" || exit /b 1
cd /d "%~dp0.."
if not exist build\loopback mkdir build\loopback
cl /nologo /std:c++20 /EHsc /O2 /MT /W4 /LD /I"%JAVA_HOME%\include" /I"%JAVA_HOME%\include\win32" tools\loopback.cpp /Fo:build\loopback\loopback.obj /link ole32.lib ksuser.lib /IMPLIB:build\loopback\loopback.lib /OUT:src\main\resources\natives\aegis-loopback.dll
