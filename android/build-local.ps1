$ErrorActionPreference = 'Stop'
$toolchain = Join-Path $PSScriptRoot '.toolchain'
$jdk = Get-ChildItem (Join-Path $toolchain 'jdk') -Directory -Filter 'jdk-*' | Select-Object -First 1
$sdk = Join-Path $toolchain 'sdk'
$gradle = Join-Path $toolchain 'gradle/gradle-8.11.1/bin/gradle.bat'
if (-not $jdk -or -not (Test-Path $sdk) -or -not (Test-Path $gradle)) {
    throw 'Ferramentas locais ausentes. Abra android/ no Android Studio ou instale JDK 17, Android SDK 35 e Gradle 8.11.1.'
}
$env:JAVA_HOME = $jdk.FullName
$env:ANDROID_HOME = $sdk
$env:ANDROID_SDK_ROOT = $sdk
$env:GRADLE_USER_HOME = Join-Path $toolchain 'gradle-user'
Push-Location $PSScriptRoot
try {
    & $gradle testDebugUnitTest assembleDebug --no-daemon --console=plain
    if ($LASTEXITCODE -ne 0) { throw "Compilação falhou com código $LASTEXITCODE" }
    Write-Host "APK: $(Join-Path $PSScriptRoot 'app/build/outputs/apk/debug/app-debug.apk')"
} finally {
    Pop-Location
}
