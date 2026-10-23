. "$PSScriptRoot\env.ps1"
$projectRoot = Split-Path -Parent $PSScriptRoot
Start-Process -FilePath (Join-Path $env:TV_AIRPLAY_DEV_ROOT 'android-studio\bin\studio64.exe') -ArgumentList "`"$projectRoot`"" -WindowStyle Hidden
