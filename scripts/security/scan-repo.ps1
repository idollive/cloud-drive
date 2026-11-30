# 阶段 J1：仓库卫生与密钥扫描（可重复执行）
# 依赖：git、Docker Desktop（gitleaks 使用官方镜像，不在本机安装二进制）。
# 用法：
#   powershell -ExecutionPolicy Bypass -File scripts\security\scan-repo.ps1
# 退出码：0 = 全部通过；1 = 发现泄露/敏感文件/超大对象/仓库超限。
param(
    [string]$MaxRepoSizeMb = 20,
    [string]$MaxBlobSizeMb = 5
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$reportDir = Join-Path $root '.tmp'
New-Item -ItemType Directory -Force $reportDir | Out-Null
$report = Join-Path $reportDir 'gitleaks-report.json'
$failed = $false

Write-Host '[scan-repo] gitleaks: 扫描全部 Git 历史...'
docker info 1>$null 2>&1
if ($LASTEXITCODE -ne 0) {
    throw '[scan-repo] Docker 未就绪。请先启动 Docker Desktop。'
}

# 路径分隔符统一为正斜杠，避免 Windows 反斜杠被 docker -v 解析。
$mount = $root.Replace('\', '/')
& docker run --rm -v "${mount}:/repo" zricethezav/gitleaks:latest detect `
    --source=/repo --config=/repo/.gitleaks.toml `
    --log-opts="--all" --no-banner --redact `
    --report-format=json --report-path=/repo/.tmp/gitleaks-report.json
$gitleaksCode = $LASTEXITCODE
if ($gitleaksCode -ne 0) {
    Write-Host "[scan-repo] gitleaks 命中泄露，报告：$report"
    if (Test-Path $report) { Get-Content $report }
    $failed = $true
} else {
    Write-Host '[scan-repo] gitleaks: 0 泄露'
}

Write-Host '[scan-repo] 检查被跟踪的敏感文件...'
$sensitive = git -C $root ls-files |
    Where-Object { $_ -match '(^|/)\.env($|\.)|\.(pem|key)$' } |
    Where-Object { $_ -notmatch '\.env\.example$' }
if ($sensitive) {
    $sensitive | ForEach-Object { Write-Host "  [敏感] $_" }
    $failed = $true
} else {
    Write-Host '[scan-repo] 未被跟踪的 .env / 证书：通过'
}

Write-Host '[scan-repo] 检查历史中的大对象...'
$maxBlobBytes = [int64]$MaxBlobSizeMb * 1MB
$large = @()
git -C $root rev-list --objects --all |
    ForEach-Object {
        $parts = $_ -split ' ', 2
        $sha = $parts[0]
        $path = if ($parts.Count -gt 1) { $parts[1] } else { '' }
        if ($path -and $sha) {
            $size = [int64](git -C $root cat-file -s $sha 2>$null)
            if ($size -gt $maxBlobBytes) {
                [pscustomobject]@{ SizeMB = [math]::Round($size / 1MB, 2); Path = $path; Sha = $sha }
            }
        }
    } | Sort-Object SizeMB -Descending | Select-Object -First 10
$large = @($large)
if ($large.Count -gt 0) {
    $large | Format-Table -AutoSize | Out-String | Write-Host
    $failed = $true
} else {
    Write-Host "[scan-repo] 无超过 ${MaxBlobSizeMb}MB 的历史对象"
}

Write-Host '[scan-repo] 仓库体积...'
$counts = git -C $root count-objects -vH
$counts | Write-Host
$packLine = $counts | Select-String 'size-pack:'
$sizeText = ($packLine -replace '.*size-pack:\s*', '').Trim()
if ($sizeText -match '([\d.]+)\s*([KMG])iB') {
    $value = [double]$Matches[1]
    switch ($Matches[2]) {
        'K' { $sizeMb = $value / 1024 }
        'M' { $sizeMb = $value }
        'G' { $sizeMb = $value * 1024 }
    }
    if ($sizeMb -ge [double]$MaxRepoSizeMb) {
        Write-Host "[scan-repo] 仓库 ${sizeMb}MB 超过 ${MaxRepoSizeMb}MB 上限"
        $failed = $true
    } else {
        Write-Host "[scan-repo] 仓库 ${sizeMb}MB < ${MaxRepoSizeMb}MB：通过"
    }
}

if ($failed) { exit 1 }
Write-Host '[scan-repo] 全部检查通过'
exit 0