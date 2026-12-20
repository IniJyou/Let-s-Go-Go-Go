#Requires -Version 7.0
# Run on Windows after assembleRelease. Gradle never receives the signing password.
[CmdletBinding()]
param(
    [Parameter(Mandatory)][ValidateSet('offline', 'offline-full', 'amap')][string]$Variant,
    [Parameter(Mandatory)][string]$SigningDirectory,
    [string]$AndroidHome = $env:ANDROID_HOME
)
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
if (-not $IsWindows) { throw 'This signer uses Windows DPAPI.' }
$signing = (Resolve-Path -LiteralPath $SigningDirectory).Path
$tools = Join-Path $AndroidHome 'build-tools\36.0.0'
$signer = Join-Path $tools 'lib\apksigner.jar'
$java = Join-Path $env:JAVA_HOME 'bin\java.exe'
$keyStore = Join-Path $signing 'release.p12'
$passwordFile = Join-Path $signing 'password.dpapi'
$certFile = Join-Path $signing 'release.cer'
$certHash = (Get-FileHash -LiteralPath $certFile -Algorithm SHA256).Hash
$amap = $Variant -eq 'amap'
$build = if ($amap) { 'app/build/amap' } else { 'app/build' }

function Test-ReleasePackage([string]$Apk) {
    & "$tools\zipalign.exe" -c -P 16 4 $Apk
    if ($LASTEXITCODE -ne 0) { throw 'APK alignment check failed.' }
    $badging = & "$tools\aapt.exe" dump badging $Apk
    if ($LASTEXITCODE -ne 0 -or $badging -contains 'application-debuggable' -or
        -not $badging[0].StartsWith("package: name='app.letsgogogo' versionCode='$code' versionName='$version' ")) {
        throw 'Unexpected application ID, version, or debug flag.'
    }
    $names = & "$tools\aapt.exe" list $Apk
    if ($LASTEXITCODE -ne 0 -or [bool]($names -match '^lib/[^/]+/lib(AMap|apssdk)') -ne $amap) {
        throw 'Unexpected map SDK content.'
    }
    # AGP can shorten resource paths in the ZIP. Check the resource table as well.
    if ($Variant -eq 'offline-full' -or ($Variant -eq 'offline' -and $version -match '^\d+\.\d+\.\d+$')) {
        $resources = & "$tools\aapt2.exe" dump resources --no-values $Apk
        if ($LASTEXITCODE -ne 0 -or -not $resources) { throw 'Cannot inspect APK resources.' }
        $eggIds = @(foreach ($line in $resources) {
            if ($line -match '\bresource 0x[0-9a-f]+ ((?:raw|drawable)/egg_\w+)\b') { $Matches[1] }
        })
        $videos = @($names -match '\.mp4$')
        if ($Variant -eq 'offline-full') {
            $expected = @('drawable/egg_domain', 'drawable/egg_heaven', 'drawable/egg_laughter',
                          'drawable/egg_only', 'raw/egg_comic', 'raw/egg_laugh')
            if ($videos.Count -ne 1 -or (Compare-Object $expected $eggIds)) {
                throw 'offline-full requires both endings. Build with -Pamap.offline=true -Pegg.local=true.'
            }
        } elseif ($eggIds.Count -or $videos.Count) {
            throw 'Use -Pegg.local=false for offline, or select -Variant offline-full for both endings.'
        }
    }
    # Never output the manifest. Only the private package may have a populated key.
    $xml = & "$tools\aapt.exe" dump xmltree $Apk AndroidManifest.xml
    $entries = @($xml | Select-String -SimpleMatch 'com.amap.api.v2.apikey' -Context 0,1)
    if ($LASTEXITCODE -ne 0 -or $entries.Count -ne 1) { throw 'Map metadata not found.' }
    $value = [regex]::Match($entries[0].Context.PostContext[0], 'android:value\([^)]+\)="([^"]*)"')
    if (-not $value.Success -or ($value.Groups[1].Length -gt 0) -ne $amap) {
        throw 'Unexpected map key configuration.'
    }
}

Push-Location -LiteralPath (Join-Path $PSScriptRoot '..')
try {
    # Relative names also work with aapt in a non-ASCII checkout on Windows.
    $inputDir = "$build/outputs/apk/release"
    $metadata = Get-Content -Raw -LiteralPath "$inputDir/output-metadata.json" | ConvertFrom-Json
    if ($metadata.variantName -ne 'release' -or $metadata.elements.Count -ne 1) {
        throw 'Expected a single release APK.'
    }
    $version = $metadata.elements[0].versionName
    $code = [int]$metadata.elements[0].versionCode
    if ($version -notmatch '^\d+\.\d+\.\d+(-(alpha|beta|rc)\.[1-9]\d*)?$') { throw 'Invalid version.' }
    $unsigned = "$inputDir/app-release-unsigned.apk"
    $target = "Executable/LetsGoGoGo-$version-$Variant.apk"
    if (Test-Path -LiteralPath $target) { throw "Refusing to overwrite $target" }
    Test-ReleasePackage $unsigned
    $stage = "$inputDir/signed-$([guid]::NewGuid().ToString('N')).apk"
    $password = [Security.Cryptography.ProtectedData]::Unprotect(
        [IO.File]::ReadAllBytes($passwordFile), $null, [Security.Cryptography.DataProtectionScope]::CurrentUser)
    try {
        [Text.Encoding]::ASCII.GetString($password) | & $java -jar $signer sign --ks $keyStore --ks-type PKCS12 --ks-key-alias letsgogogo-release --ks-pass stdin --v4-signing-enabled false --out $stage $unsigned
        if ($LASTEXITCODE -ne 0) { throw 'APK signing failed.' }
    } finally {
        [Array]::Clear($password, 0, $password.Length)
    }
    $proof = & $java -jar $signer verify --verbose --print-certs $stage
    if ($LASTEXITCODE -ne 0 -or $proof -notcontains "Signer #1 certificate SHA-256 digest: $certHash" -or
        $proof -notcontains 'Number of signers: 1') { throw 'Release certificate verification failed.' }
    Test-ReleasePackage $stage
    if (-not (Test-Path -LiteralPath 'Executable')) { New-Item -ItemType Directory -Path 'Executable' | Out-Null }
    Move-Item -LiteralPath $stage -Destination $target
    $proof | Where-Object { $_ -match '^Verified using v[23] scheme|certificate SHA-(1|256) digest' }
    Write-Output "$target SHA-256 $((Get-FileHash -LiteralPath $target).Hash)"
} finally {
    Pop-Location
}
