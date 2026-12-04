$ErrorActionPreference = 'Stop'
$root = Join-Path $PSScriptRoot 'src\main\resources\assets\prismclickgui\font'
$base = 'https://raw.githubusercontent.com/google/fonts/main/ofl/notosanssc'
$font = Join-Path $root 'noto_sans_sc.ttf'
$license = Join-Path $PSScriptRoot 'src\main\resources\META-INF\noto-sans-sc-ofl.txt'
if (-not (Test-Path $license)) {
    & curl.exe -fsSL --retry 2 -o "$license.tmp" "$base/OFL.txt"
    if ($LASTEXITCODE -ne 0) { throw 'Font license download failed' }
    Move-Item -LiteralPath "$license.tmp" -Destination $license
}
if (-not (Test-Path $font)) {
    & curl.exe -fsSL --retry 2 -o "$font.tmp" "$base/NotoSansSC%5Bwght%5D.ttf"
    if ($LASTEXITCODE -ne 0) { throw 'Font download failed' }
    Move-Item -LiteralPath "$font.tmp" -Destination $font
}
