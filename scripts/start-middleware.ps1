# Start local middleware (MySQL / Redis) in background windows.
# 对象存储 SeaweedFS 不在本脚本中启动，见下方提示与 docs/06 手册。
# Usage: powershell -ExecutionPolicy Bypass -File scripts\start-middleware.ps1
$ErrorActionPreference = 'Stop'


$Tools = 'C:\Users\vesperlight\dev\tools'
$Data  = 'C:\Users\vesperlight\dev\data'

function Test-Listening([int]$port) {
    $conn = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue
    return [bool]$conn
}

Write-Host '=== Checking middleware ==='

# ---------- MySQL ----------
if (Test-Listening 3307) {
    Write-Host '[MySQL ] already running on 3307'
} else {
    $mysqld = Join-Path $Tools 'mysql-8.0.29\bin\mysqld.exe'
    if (-not (Test-Path $mysqld)) { throw "mysqld not found: $mysqld" }
    Start-Process -FilePath $mysqld -ArgumentList "--defaults-file=$Tools\mysql-8.0.29\my.ini" -WindowStyle Hidden
    Write-Host '[MySQL ] started on 3307'
}

# ---------- Redis ----------
if (Test-Listening 6379) {
    Write-Host '[Redis ] already running on 6379'
} else {
    $redis = Join-Path $Tools 'redis-5.0.14.1\redis-server.exe'
    $conf  = Join-Path $Tools 'redis-5.0.14.1\redis.conf'
    if (-not (Test-Path $redis)) { throw "redis-server not found: $redis" }
    Start-Process -FilePath $redis -ArgumentList "`"$conf`"" -WorkingDirectory (Split-Path $redis) -WindowStyle Hidden
    Write-Host '[Redis ] started on 6379'
}

# ---------- 对象存储 SeaweedFS（由 Docker 管理，本脚本不启动） ----------
if (Test-Listening 8333) {
    Write-Host '[SeaweedFS ] already running on 8333 (console 8888)'
} else {
    Write-Host '[SeaweedFS ] 未启动。对象存储统一用 SeaweedFS，请在项目根目录执行：'
    Write-Host '         docker compose -f deploy\docker-compose.yml up -d seaweedfs seaweedfs-init'
}

Write-Host ''
Write-Host 'DONE. Give services 5-10 seconds to accept connections.'
