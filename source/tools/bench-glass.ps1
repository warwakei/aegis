$ErrorActionPreference = 'Stop'
Push-Location (Join-Path $PSScriptRoot '..')
try {
    $slf = Get-ChildItem "$env:USERPROFILE\.gradle\caches\modules-2\files-2.1\org.slf4j\slf4j-api" -Recurse -Filter 'slf4j-api-2*.jar' | Select-Object -First 1
    $gl = Get-ChildItem "$env:USERPROFILE\.gradle\caches\modules-2\files-2.1\org.lwjgl" -Filter '*.jar' -Recurse |
        Where-Object { $_.Name -match '^lwjgl(-glfw|-opengl)?-3\.3\.3(-natives-windows)?\.jar$' }
    $cp = "build/glass;src/main/resources;$($slf.FullName);" + ($gl.FullName -join ';')
    New-Item -ItemType Directory -Force build/glass | Out-Null
    & "$env:JAVA_HOME\bin\javac.exe" -encoding UTF-8 -cp $cp -d build/glass src/main/java/rich/util/render/RtGlass.java src/main/java/rich/util/render/GlassTiles.java src/main/java/rich/util/render/GlassWorker.java src/main/java/rich/util/render/GlassBudget.java tools/LiveGlassBench.java tools/GlassGuiBench.java
    if ($LASTEXITCODE) { throw 'Bench compilation failed' }
    & "$env:JAVA_HOME\bin\java.exe" -Xcheck:jni -cp $cp rich.util.render.LiveGlassBench
    if ($LASTEXITCODE) { throw 'Live DXR test failed' }
    & "$env:JAVA_HOME\bin\java.exe" -cp $cp rich.util.render.GlassGuiBench
    if ($LASTEXITCODE) { throw 'Seven-panel GL test failed' }
} finally { Pop-Location }
