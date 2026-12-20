param(
    [Parameter(Mandatory=$true)][string]$Work,
    [Parameter(Mandatory=$true)][string]$BuildTools,
    [int]$Jobs = 8
)
$ErrorActionPreference = 'Stop'
$Work = (Resolve-Path $Work).Path.Replace('\','/')
$BuildTools = (Resolve-Path $BuildTools).Path
$root = Split-Path -Parent $PSScriptRoot
$cm = "$Work/tools/cmake/data/bin/cmake.exe"
$env:TEMP = $env:TMP = "$Work/tmp"
New-Item -ItemType Directory -Force -Path $env:TMP | Out-Null
& $cm -S $root -B "$Work/build" -G Ninja "-DCMAKE_MAKE_PROGRAM=$Work/ninja.exe" `
    "-DCMAKE_TOOLCHAIN_FILE=$Work/ndk/build/cmake/android.toolchain.cmake" `
    -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-33 -DANDROID_STL=c++_static `
    -DCMAKE_BUILD_TYPE=Release "-DTP_DEPS=$Work" "-DGEN_DIR=$Work/gen" `
    -DTPHD_VERSION=GirdeniaTwilight-004 "-DCMAKE_C_FLAGS_RELEASE=-O1 -DNDEBUG" "-DCMAKE_CXX_FLAGS_RELEASE=-O1 -DNDEBUG"
if ($LASTEXITCODE) { throw 'CMake configure failed' }
& "$Work/ninja.exe" -C "$Work/build" -j $Jobs tphd
if ($LASTEXITCODE) { throw 'Native build failed' }
python "$PSScriptRoot/package.py" $Work $BuildTools "$Work/android.jar"
if ($LASTEXITCODE) { throw 'Packaging failed' }
