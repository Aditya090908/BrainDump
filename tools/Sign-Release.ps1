# Run with PowerShell 7, JAVA_HOME and ANDROID_HOME after :app:assembleRelease.
# Uses the existing Windows-user-protected BrainDump key. Never generates a replacement.
param([string]$KeyDirectory = "$HOME\.android\BrainDump-release")
$ErrorActionPreference = 'Stop'
$tools = Join-Path $env:ANDROID_HOME 'build-tools/37.0.0'
$dir = Join-Path $PSScriptRoot '../app/build/outputs/apk/release'
$metadata = Get-Content -Raw "$dir/output-metadata.json" | ConvertFrom-Json
if ($metadata.applicationId -ne 'com.example.braindump' -or
    $metadata.variantName -ne 'release' -or $metadata.elements.Count -ne 1) {
    throw 'Expected one BrainDump release APK.'
}
$item = $metadata.elements[0]
$source = Join-Path $dir $item.outputFile
$apk = Join-Path $dir "BrainDump-v$($item.versionName)-release.apk"
if (Test-Path $apk) { throw "Output already exists at $apk" }
$info = & "$tools/aapt.exe" dump badging $source
if ($LASTEXITCODE -or $info -match 'application-debuggable|android.permission.INTERNET' -or
    !$info[0].StartsWith("package: name='com.example.braindump' versionCode='$($item.versionCode)' versionName='$($item.versionName)'")) {
    throw 'Unexpected manifest, network permission or debug flag.'
}
$secret = Get-Content "$KeyDirectory/password.dpapi" | ConvertTo-SecureString
$expected = '7da72bee9eed3f62f457f04eb1eeecebc3576ebf89532a8aa1d6c885eb225b87'
$temp = Join-Path $dir "$([guid]::NewGuid()).apk"
try {
    $env:BD_SIGNING_PASSWORD = [Net.NetworkCredential]::new('', $secret).Password
    & "$tools/apksigner.bat" sign --ks "$KeyDirectory/BrainDump.p12" --ks-key-alias braindump --ks-pass env:BD_SIGNING_PASSWORD --v4-signing-enabled false --out $temp $source
    if ($LASTEXITCODE) { throw 'APK signing failed.' }
} finally {
    $env:BD_SIGNING_PASSWORD = $null
    $secret.Dispose()
}
$cert = & "$tools/apksigner.bat" verify --print-certs $temp
if ($LASTEXITCODE -or !($cert -match "certificate SHA-256 digest: $expected$")) {
    throw 'Signature verification failed or signer differs from v2.1.0.'
}
& "$tools/zipalign.exe" -c -P 16 4 $temp
if ($LASTEXITCODE) { throw 'APK alignment check failed.' }
Move-Item -LiteralPath $temp -Destination $apk
Get-FileHash $apk -Algorithm SHA256
