# PicaShelter Mihon extension build script.
#
# Builds a standard Mihon/Tachiyomi extension APK from the Kotlin sources:
#   1. kotlinc against the vendored Mihon v0.21.3 Source API compatibility layer.
#   2. d8 -> classes.dex (Kotlin/OkHttp/coroutines are provided by the host).
#   3. aapt2 resources + manifest -> resources-only APK.
#   4. add classes.dex, zipalign, and optionally apksigner (v1/v2/v3).
#
# Usage:
#   pwsh -NoProfile -File ./tools/build.ps1 `
#     -Jdk C:\path\to\jdk-17 `
#     -AndroidJar C:\path\to\android.jar `
#     -BuildTools C:\path\to\build-tools `
#     -RuntimeWork C:\path\to\runtime-work `
#     -Python C:\path\to\python.exe `
#     -Keystore C:\path\to\local-debug.keystore `
#     -KeyAlias picashelter
#
# Signing passwords are read from these environment variables:
#   PICASHELTER_KEYSTORE_PASSWORD
#   PICASHELTER_KEY_PASSWORD
# If -Keystore is omitted, the script still produces an unsigned, aligned APK.

param(
    [Parameter(Mandatory = $true)]
    [string]$Jdk,
    [Parameter(Mandatory = $true)]
    [string]$AndroidJar,
    [Parameter(Mandatory = $true)]
    [string]$BuildTools,
    [Parameter(Mandatory = $true)]
    [string]$RuntimeWork,
    [string]$Python = 'python',
    [string]$VersionName = '1.0.0',
    [string]$VersionCode = '1',
    [string]$Keystore,
    [string]$KeyAlias = 'picashelter'
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$build = Join-Path $root 'build'
if (Test-Path -LiteralPath $build) { Remove-Item -LiteralPath $build -Recurse -Force }
New-Item -ItemType Directory -Force -Path $build | Out-Null
$env:JAVA_HOME = $Jdk
$env:Path = "$Jdk\bin;$env:Path"

$klib = Join-Path $RuntimeWork 'libs\kotlinc\kotlinc\lib'
$libs = Join-Path $RuntimeWork 'libs'
$runtimeClasses = Join-Path $RuntimeWork 'classes'
$neededJars = @(
    'kotlin-stdlib-2.0.21.jar',
    'kotlinx-coroutines-core-jvm-1.9.0.jar',
    'okhttp-jvm-5.4.0.jar',
    'okio-jvm-3.17.0.jar',
    'rxjava-1.3.8.jar',
    'kotlinx-serialization-json-jvm-1.11.0.jar',
    'kotlinx-serialization-core-jvm-1.11.0.jar',
    'jsoup-1.18.1.jar',
    'injekt-api-1.16.1.jar',
    'injekt-core-1.16.1.jar'
)
$cpParts = @($AndroidJar, $runtimeClasses) + ($neededJars | ForEach-Object { Join-Path $libs $_ })
$compileCp = $cpParts -join ';'
$kcp = @(
    (Join-Path $klib 'kotlin-compiler.jar'),
    (Join-Path $klib 'kotlin-stdlib.jar'),
    (Join-Path $klib 'kotlin-reflect.jar'),
    (Join-Path $klib 'kotlin-script-runtime.jar'),
    (Join-Path $klib 'annotations-13.0.jar')
) -join ';'

Write-Host '== 1/7 kotlinc (old API compat + extension sources) =='
$apiSources = Get-ChildItem (Join-Path $root 'api-compat\mihon-0.21.3') -Filter '*.kt' | ForEach-Object { $_.FullName }
$sources = @($apiSources) + @((Join-Path $root 'src\main\kotlin'))
$allClasses = Join-Path $build 'all-classes'
& "$Jdk\bin\java.exe" -Xmx2g -cp $kcp org.jetbrains.kotlin.cli.jvm.K2JVMCompiler `
    -no-jdk -no-stdlib -jvm-target 17 -classpath $compileCp -d $allClasses @sources 2>&1 |
    Tee-Object -FilePath (Join-Path $build 'compile.log') | Select-Object -Last 20
if ($LASTEXITCODE -ne 0) { throw "kotlinc failed ($LASTEXITCODE)" }

Write-Host '== 2/7 d8 extension classes only =='
$extPkg = 'eu\kanade\tachiyomi\extension\all\picashelter'
$extClasses = Join-Path $build 'extension-classes'
New-Item -ItemType Directory -Force -Path (Join-Path $extClasses 'eu\kanade\tachiyomi\extension\all') | Out-Null
Copy-Item -Recurse (Join-Path $allClasses $extPkg) (Join-Path $extClasses $extPkg)
& "$Jdk\bin\jar.exe" --create --file (Join-Path $build 'extension.jar') -C $extClasses .
$dexout = Join-Path $build 'dex'
New-Item -ItemType Directory -Force -Path $dexout | Out-Null
& "$BuildTools\d8.bat" --release --min-api 26 --lib $AndroidJar --output $dexout (Join-Path $build 'extension.jar') 2>&1 |
    Tee-Object -FilePath (Join-Path $build 'd8.log') | Select-Object -Last 8
if ($LASTEXITCODE -ne 0) { throw "d8 failed ($LASTEXITCODE)" }
if (-not (Test-Path (Join-Path $dexout 'classes.dex'))) { throw 'd8 produced no classes.dex' }

Write-Host '== 3/7 aapt2 compile resources =='
$resZip = Join-Path $build 'res-compiled.zip'
& "$BuildTools\aapt2.exe" compile --dir (Join-Path $root 'res') -o $resZip 2>&1 |
    Tee-Object -FilePath (Join-Path $build 'aapt2_compile.log') | Select-Object -Last 8
if ($LASTEXITCODE -ne 0) { throw "aapt2 compile failed ($LASTEXITCODE)" }

Write-Host '== 4/7 aapt2 link manifest =='
$manifest = Join-Path $root 'manifest\AndroidManifest.xml'
# Keep versionName/versionCode in sync with parameters.
$manifestText = [System.IO.File]::ReadAllText($manifest)
$manifestText = $manifestText -replace 'android:versionCode="[^"]*"', "android:versionCode=`"$VersionCode`""
$manifestText = $manifestText -replace 'android:versionName="[^"]*"', "android:versionName=`"$VersionName`""
[System.IO.File]::WriteAllText($manifest, $manifestText, (New-Object System.Text.UTF8Encoding($false)))
$baseApk = Join-Path $build 'base.apk'
& "$BuildTools\aapt2.exe" link -o $baseApk -I $AndroidJar --manifest $manifest --java (Join-Path $build 'gen') $resZip 2>&1 |
    Tee-Object -FilePath (Join-Path $build 'aapt2_link.log') | Select-Object -Last 8
if ($LASTEXITCODE -ne 0) { throw "aapt2 link failed ($LASTEXITCODE)" }

Write-Host '== 5/7 add classes.dex to APK (keep resources.arsc stored) =='
$py = $Python
if (-not (Test-Path -LiteralPath $py)) {
    $py = (Get-Command $Python -ErrorAction SilentlyContinue).Source
}
if (-not $py) { throw 'python not found (needed for zip merge)' }
$withDex = Join-Path $build 'withdex.apk'
& $py (Join-Path $root 'tools\add_dex.py') $baseApk (Join-Path $dexout 'classes.dex') $withDex
if ($LASTEXITCODE -ne 0) { throw "zip merge failed ($LASTEXITCODE)" }

Write-Host '== 6/7 zipalign + optional signing =='
$aligned = Join-Path $build 'aligned.apk'
& "$BuildTools\zipalign.exe" -p -f 4 $withDex $aligned 2>&1 | Select-Object -Last 3
if ($LASTEXITCODE -ne 0) { throw "zipalign failed ($LASTEXITCODE)" }

$artifact = $aligned
if ($Keystore) {
    if (-not (Test-Path -LiteralPath $Keystore)) { throw "keystore not found: $Keystore" }
    foreach ($name in @('PICASHELTER_KEYSTORE_PASSWORD', 'PICASHELTER_KEY_PASSWORD')) {
        if ([string]::IsNullOrEmpty([Environment]::GetEnvironmentVariable($name))) {
            throw "missing required signing environment variable: $name"
        }
    }
    $dist = Join-Path $root 'dist'
    New-Item -ItemType Directory -Force -Path $dist | Out-Null
    $signed = Join-Path $dist "picashelter-mihon-v$VersionName.apk"
    & "$BuildTools\apksigner.bat" sign --ks $Keystore --ks-key-alias $KeyAlias `
        --ks-pass 'env:PICASHELTER_KEYSTORE_PASSWORD' --key-pass 'env:PICASHELTER_KEY_PASSWORD' `
        --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true `
        --out $signed $aligned 2>&1 | Select-Object -Last 4
    if ($LASTEXITCODE -ne 0) { throw "apksigner failed ($LASTEXITCODE)" }
    $artifact = $signed
} else {
    Write-Host 'No -Keystore supplied: build/aligned.apk is unsigned and cannot be installed directly.'
}

Write-Host '== 7/7 verify =='
if ($Keystore) {
    & "$BuildTools\apksigner.bat" verify --verbose --print-certs $artifact 2>&1 | Select-Object -First 10
    if ($LASTEXITCODE -ne 0) { throw "apksigner verification failed ($LASTEXITCODE)" }
} else {
    Write-Host 'Skipping apksigner verification for the unsigned APK.'
}
$fi = Get-Item -LiteralPath $artifact
Write-Host ("APK: {0} ({1} bytes) SHA-256={2}" -f $fi.FullName, $fi.Length, (Get-FileHash -LiteralPath $fi.FullName -Algorithm SHA256).Hash)
