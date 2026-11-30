# 阶段 J：把仓库地址从占位符切换为真实 GitCode 仓库，并配置 origin。
# 不会 push、不会创建仓库、不会发 Release（这些是 [HUMAN] gate）。
# 用法：
#   powershell -ExecutionPolicy Bypass -File scripts\release\configure-gitcode.ps1 -Owner <GitCode用户名或组织> [-Repo cloud-drive]
param(
    [Parameter(Mandatory = $true)][string]$Owner,
    [string]$Repo = 'cloud-drive',
    [string]$Protocol = 'https'
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$files = @(
    'README.md',
    'CHANGELOG.md',
    'docs/13-GitCode代码托管与发布.md',
    'docs/releases/v1.0.0.md'
)

foreach ($relative in $files) {
    $path = Join-Path $root $relative
    if (-not (Test-Path $path)) { continue }
    $text = [System.IO.File]::ReadAllText($path, [System.Text.Encoding]::UTF8)
    $updated = $text.Replace('GITCODE_OWNER', $Owner)
    if ($updated -ne $text) {
        [System.IO.File]::WriteAllText($path, $updated, (New-Object System.Text.UTF8Encoding($false)))
        Write-Host "[configure-gitcode] 已更新 $relative"
    }
}

$url = if ($Protocol -eq 'ssh') {
    "git@gitcode.com:${Owner}/${Repo}.git"
} else {
    "https://gitcode.com/${Owner}/${Repo}.git"
}

$existing = git -C $root remote get-url origin 2>$null
if ($LASTEXITCODE -eq 0) {
    git -C $root remote set-url origin $url
    Write-Host "[configure-gitcode] origin 已改为 $url"
} else {
    git -C $root remote add origin $url
    Write-Host "[configure-gitcode] 已添加 origin $url"
}

Write-Host ''
Write-Host '[configure-gitcode] 下一步（需人工执行）：'
Write-Host '  1. 在 GitCode 创建私有仓库（不要初始化 README），地址：'
Write-Host "     https://gitcode.com/${Owner}/${Repo}"
Write-Host '  2. 推送分支与标签：'
Write-Host '     git push -u origin dev'
Write-Host '     git push origin main'
Write-Host '     git push origin v1.0.0'
Write-Host '  3. 在 GitCode 配置分支保护（docs/13 §8），确认 CI 绿后再把仓库转公开。'
Write-Host '  4. 仓库公开前先处理 docs/materials 的个人材料（docs/13 §3.4）。'