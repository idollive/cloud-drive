# 阶段 J4：生成 v1.0.0 的 compose 部署包与 SHA256SUMS。
# 产物在 .tmp/release/，不入库；由维护者上传到 GitCode Release。
# 用法：
#   powershell -ExecutionPolicy Bypass -File scripts\release\package-release.ps1 [-Version 1.0.0]
param(
    [string]$Version = '1.0.0'
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$outDir = Join-Path $root '.tmp/release'
$stage = Join-Path $outDir 'stage'
$zipName = "cloud-drive-v${Version}-compose.zip"
$zipPath = Join-Path $outDir $zipName

if (Test-Path $outDir) { Remove-Item $outDir -Recurse -Force }
New-Item -ItemType Directory -Force $stage | Out-Null

# 只打包部署所需文件；绝不包含 deploy/.env（真实密钥）。
Copy-Item (Join-Path $root 'deploy') (Join-Path $stage 'deploy') -Recurse
$secrets = Join-Path $stage 'deploy/.env'
if (Test-Path $secrets) { Remove-Item $secrets -Force }
Get-ChildItem (Join-Path $stage 'deploy') -Recurse -Force |
    Where-Object { $_.Name -match '\.(log|pid)$' } |
    Remove-Item -Force -ErrorAction SilentlyContinue

Compress-Archive -Path (Join-Path $stage 'deploy') -DestinationPath $zipPath -CompressionLevel Optimal

$hash = Get-FileHash $zipPath -Algorithm SHA256
$sums = Join-Path $outDir 'SHA256SUMS'
"$($hash.Hash.ToLower())  $zipName" | Set-Content -Path $sums -Encoding ASCII

Write-Host "[package-release] 已生成："
Write-Host "  $zipPath"
Write-Host "  $sums"
Write-Host ''
Write-Host '[package-release] 内容预览：'
Get-ChildItem (Join-Path $stage 'deploy') -Recurse -File |
    ForEach-Object { $_.FullName.Replace($stage + [IO.Path]::DirectorySeparatorChar, '') } |
    Sort-Object |
    Select-Object -First 30
Write-Host ''
Write-Host '[package-release] 提醒：源码归档由 GitCode Release 自动生成；docs/materials 公开前需先处理。'
exit 0