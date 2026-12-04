$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$files = @('src', 'README.md', 'LICENSE', 'build.gradle', 'settings.gradle', 'gradle.properties', 'build-local.ps1', 'fetch-font.ps1', 'package-source.ps1')
& "$env:SystemRoot\System32\tar.exe" --format zip -cf 'StarClickGUI-1.4.0-source.zip' @files
if ($LASTEXITCODE -ne 0) { throw 'Source packaging failed' }
