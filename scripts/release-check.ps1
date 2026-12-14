# 本地发布质量门禁（不依赖任何远端 CI）
# 依次执行：后端 85 个测试 → 前端生产构建 → 仓库密钥/敏感文件/体积扫描。
# 用法：
#   powershell -ExecutionPolicy Bypass -File scripts\release-check.ps1
#   powershell -ExecutionPolicy Bypass -File scripts\release-check.ps1 -SkipScan
param(
    [switch]$SkipScan
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$results = @()

function Invoke-Step {
    param(
        [string]$Name,
        [scriptblock]$Action
    )
    Write-Host ""
    Write-Host "==== $Name ====" -ForegroundColor Cyan
    $started = Get-Date
    & $Action
    if ($LASTEXITCODE -ne 0) {
        throw "[release-check] $Name 失败，退出码 $LASTEXITCODE"
    }
    $seconds = [math]::Round(((Get-Date) - $started).TotalSeconds, 1)
    $script:results += [pscustomobject]@{ Step = $Name; Result = 'PASS'; Seconds = $seconds }
}

Push-Location $root
try {
    Invoke-Step '后端测试（85）' {
        & powershell -NoProfile -ExecutionPolicy Bypass -File (Join-Path $root 'scripts\test-backend.ps1')
    }

    Invoke-Step '前端生产构建' {
        $buildTemp = Join-Path $root '.tmp\esbuild-temp'
        New-Item -ItemType Directory -Force $buildTemp | Out-Null
        $env:TEMP = $buildTemp
        $env:TMP = $buildTemp
        Push-Location (Join-Path $root 'frontend')
        try {
            & pnpm build
        } finally {
            Pop-Location
        }
    }

    if (-not $SkipScan) {
        Invoke-Step '仓库安全扫描' {
            & powershell -NoProfile -ExecutionPolicy Bypass -File (Join-Path $root 'scripts\security\scan-repo.ps1')
        }
    }
} finally {
    Pop-Location
}

Write-Host ""
Write-Host "==== 结果汇总 ====" -ForegroundColor Green
$results | Format-Table -AutoSize
Write-Host "全部通过。" -ForegroundColor Green
exit 0
