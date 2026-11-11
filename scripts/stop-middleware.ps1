# Stop all middleware started by scripts\start-middleware.ps1
# Usage: powershell -ExecutionPolicy Bypass -File scripts\stop-middleware.ps1
$ErrorActionPreference = 'Continue'

Write-Host '=== Stopping middleware ==='

# MySQL: graceful shutdown via mysqladmin, fallback taskkill
$mysqladmin = 'C:\Users\vesperlight\dev\tools\mysql-8.0.29\bin\mysqladmin.exe'
if (Test-Path $mysqladmin) {
    & $mysqladmin -h 127.0.0.1 -P 3307 -u root -pcloud123456 shutdown 2>$null
    if ($LASTEXITCODE -eq 0) { Write-Host '[MySQL ] stopped' } else { Write-Host '[MySQL ] not running or wrong password' }
}

# Redis
$redisCli = 'C:\Users\vesperlight\dev\tools\redis-5.0.14.1\redis-cli.exe'
if (Test-Path $redisCli) {
    & $redisCli -a clouddrive123 shutdown 2>$null
    Write-Host '[Redis ] stop requested'
}

# 对象存储 SeaweedFS 由 Docker 管理，不由本脚本停止
Write-Host '[SeaweedFS ] 由 Docker 管理；如需停止: docker compose -f deploy\docker-compose.yml stop seaweedfs'

Write-Host 'DONE.'
