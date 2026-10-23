$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\env.ps1"
$projectRoot = Split-Path -Parent $PSScriptRoot
$ndkRoot = Join-Path $env:ANDROID_HOME 'ndk\23.2.8568313'
$cmake = Join-Path $env:ANDROID_HOME 'cmake\3.22.1\bin\cmake.exe'
$ninja = Join-Path $env:ANDROID_HOME 'cmake\3.22.1\bin\ninja.exe'
$output = Join-Path $projectRoot 'native-smoke\build'
& $cmake -S "$projectRoot\native-smoke" -B $output -G Ninja "-DCMAKE_MAKE_PROGRAM=$ninja" "-DCMAKE_TOOLCHAIN_FILE=$ndkRoot\build\cmake\android.toolchain.cmake" -DANDROID_ABI=armeabi-v7a -DANDROID_PLATFORM=android-19 -DANDROID_ARM_NEON=FALSE -DANDROID_STL=none -DCMAKE_BUILD_TYPE=Release
if ($LASTEXITCODE -ne 0) { throw 'Native configure failed' }
& $cmake --build $output --clean-first
if ($LASTEXITCODE -ne 0) { throw 'Native compile/link failed' }
& "$ndkRoot\toolchains\llvm\prebuilt\windows-x86_64\bin\llvm-readelf.exe" --file-header --dynamic --dyn-syms --arch-specific "$output\libapi19_probe.so"
if ($LASTEXITCODE -ne 0) { throw 'ELF inspection failed' }
