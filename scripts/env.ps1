param([string]$DevRoot = $(if ($env:TV_AIRPLAY_DEV_ROOT) { $env:TV_AIRPLAY_DEV_ROOT } else { 'E:\lord\android-dev' }))
$env:TV_AIRPLAY_DEV_ROOT = $DevRoot
$env:JAVA_HOME = Join-Path $DevRoot 'jdk-17'
$env:ANDROID_HOME = Join-Path $DevRoot 'sdk'
$env:ANDROID_USER_HOME = Join-Path $DevRoot 'android-user'
$env:ANDROID_AVD_HOME = Join-Path $DevRoot 'avd'
$env:ANDROID_EMULATOR_HOME = Join-Path $DevRoot 'emulator-user'
$env:GRADLE_USER_HOME = Join-Path $DevRoot 'gradle-cache'
$env:STUDIO_PROPERTIES = Join-Path $DevRoot 'studio.properties'
$env:TEMP = Join-Path $DevRoot 'temp'
$env:TMP = $env:TEMP
$env:PATH = "$env:JAVA_HOME\bin;$env:ANDROID_HOME\platform-tools;$env:ANDROID_HOME\cmdline-tools\19.0\bin;$DevRoot\gradle-8.9\bin;$env:PATH"
Write-Host "TV AirPlay Free environment: $DevRoot (current PowerShell process only)"
