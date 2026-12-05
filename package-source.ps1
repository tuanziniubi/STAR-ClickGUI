$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$files = @('src', 'README.md', 'DEVELOPMENT.md', 'LICENSE', 'bridge-anticheat-fixture.md', 'bridge_anticheat_fixture.py', 'test_bridge_anticheat_fixture.py', 'build.gradle', 'settings.gradle', 'gradle.properties', 'build-local.ps1', 'fetch-font.ps1', 'package-source.ps1')
& "$env:SystemRoot\System32\tar.exe" --format zip -cf 'StarClickGUI-1.5.0-local.1-source.zip' @files
if ($LASTEXITCODE -ne 0) { throw 'Source packaging failed' }
