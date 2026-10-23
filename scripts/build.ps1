$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\env.ps1"
$projectRoot = Split-Path -Parent $PSScriptRoot
Push-Location $projectRoot
try {
    & .\gradlew.bat :device-probe:assembleDebug :device-probe:lintDebug :device-probe:testDebugUnitTest --console=plain
    if ($LASTEXITCODE -ne 0) { throw 'Gradle verification failed' }
    New-Item -ItemType Directory -Path '.\apk' -Force | Out-Null
    Copy-Item -LiteralPath '.\device-probe\build\outputs\apk\debug\device-probe-debug.apk' -Destination '.\apk\device-probe-debug.apk'
    $hash = (Get-FileHash -Algorithm SHA256 -LiteralPath '.\apk\device-probe-debug.apk').Hash.ToLowerInvariant()
    [IO.File]::WriteAllText((Join-Path $projectRoot 'apk\device-probe-debug.apk.sha256'), "$hash  device-probe-debug.apk`n", [Text.UTF8Encoding]::new($false))
} finally { Pop-Location }
