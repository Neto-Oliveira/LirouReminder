[CmdletBinding()]
param(
    [ValidateSet('debug', 'release', 'all')]
    [string]$Configuration = 'debug',
    [switch]$SkipTests
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$android = Join-Path $root 'android'
$tooling = Join-Path $root '.tooling'
$localSdk = Join-Path $tooling 'android-sdk'

if (Test-Path $localSdk) {
    $env:ANDROID_HOME = $localSdk
    $env:ANDROID_SDK_ROOT = $localSdk
}

if (-not $env:ANDROID_HOME -and -not $env:ANDROID_SDK_ROOT) {
    throw 'Configure ANDROID_HOME ou instale o SDK local em .tooling/android-sdk.'
}

if (-not $env:JAVA_HOME -and (Test-Path 'C:\Program Files\Java\jdk-21')) {
    $env:JAVA_HOME = 'C:\Program Files\Java\jdk-21'
}

$env:GRADLE_USER_HOME = Join-Path $tooling 'gradle-home'
New-Item -ItemType Directory -Force -Path $env:GRADLE_USER_HOME | Out-Null

$wrapper = Join-Path $android 'gradlew.bat'
$localGradle = Join-Path $tooling 'gradle-8.11.1\bin\gradle.bat'
if (Test-Path $wrapper) {
    $gradle = $wrapper
} elseif (Test-Path $localGradle) {
    $gradle = $localGradle
} else {
    $gradle = (Get-Command gradle -ErrorAction Stop).Source
}

$buildRelease = $Configuration -in @('release', 'all')
if ($buildRelease -and -not (Test-Path (Join-Path $android 'keystore.properties'))) {
    throw 'Para gerar uma release assinada, configure android/keystore.properties. Esse arquivo não deve ser commitado.'
}

$tasks = [System.Collections.Generic.List[string]]::new()
if (-not $SkipTests) {
    $tasks.Add('testDebugUnitTest')
}
if ($Configuration -in @('debug', 'all')) {
    $tasks.Add('lintDebug')
    $tasks.Add('assembleDebug')
}
if ($buildRelease) {
    $tasks.Add('lintRelease')
    $tasks.Add('assembleRelease')
    $tasks.Add('bundleRelease')
}

Push-Location $android
try {
    & $gradle --no-daemon @tasks
    if ($LASTEXITCODE -ne 0) {
        throw "O build Android falhou com código $LASTEXITCODE."
    }
} finally {
    Pop-Location
}

if ($buildRelease) {
    $dist = Join-Path $root 'dist'
    New-Item -ItemType Directory -Force -Path $dist | Out-Null
    $apkSource = Join-Path $android 'app\build\outputs\apk\release\app-release.apk'
    $aabSource = Join-Path $android 'app\build\outputs\bundle\release\app-release.aab'
    $apkTarget = Join-Path $dist 'LirouReminder.apk'
    $aabTarget = Join-Path $dist 'LirouReminder.aab'
    Copy-Item $apkSource $apkTarget -Force
    Copy-Item $aabSource $aabTarget -Force

    $checksums = @($apkTarget, $aabTarget) | ForEach-Object {
        $hash = Get-FileHash $_ -Algorithm SHA256
        "$($hash.Hash.ToLowerInvariant())  $(Split-Path $_ -Leaf)"
    }
    $checksums | Set-Content -Path (Join-Path $dist 'SHA256SUMS.txt') -Encoding ascii
    Write-Output "Artefatos disponíveis em $dist"
}
