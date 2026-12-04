param([Parameter(ValueFromRemainingArguments=$true)][string[]]$Tasks)
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$version = '8.8'
$work = Join-Path $PSScriptRoot '.tooling'
New-Item -Force -ItemType Directory -Path $work | Out-Null
$exe = Join-Path $work "gradle-$version\bin\gradle.bat"
if (-not (Test-Path $exe)) {
    $zip = Join-Path $work "gradle-$version-bin.zip"
    $uri = "https://downloads.gradle.org/distributions/gradle-$version-bin.zip"
    $sha = 'a4b4158601f8636cdeeab09bd76afb640030bb5b144aafe261a5e8af027dc612'
    if (-not (Test-Path $zip) -or (Get-FileHash $zip -Algorithm SHA256).Hash -ne $sha) {
        & curl.exe -fL --retry 2 -o $zip $uri
        if ($LASTEXITCODE -ne 0) { throw 'Gradle download failed' }
    }
    if ((Get-FileHash $zip -Algorithm SHA256).Hash -ne $sha) { throw 'Gradle SHA-256 mismatch' }
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    [IO.Compression.ZipFile]::ExtractToDirectory($zip, $work)
    Remove-Item -LiteralPath $zip
}
if (-not $Tasks) { $Tasks = @('build') }
$network = @()
foreach ($entry in @('http','https')) {
    $raw = [Environment]::GetEnvironmentVariable($entry.ToUpperInvariant() + '_PROXY')
    $proxyUri = $null
    if ($raw -and [Uri]::TryCreate($raw, [UriKind]::Absolute, [ref]$proxyUri) -and $proxyUri.Host -and -not $proxyUri.UserInfo) {
        $network += "-D$entry.proxyHost=$($proxyUri.Host)"
        $network += "-D$entry.proxyPort=$($proxyUri.Port)"
    }
}
& $exe --no-daemon @network @Tasks
exit $LASTEXITCODE
