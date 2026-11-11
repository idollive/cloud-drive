# Start all middleware (MySQL / Redis / RustFS) in background windows.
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

# ---------- 对象存储（MinIO 推荐用 Docker；本机进程方式可选） ----------
$rustfs = Join-Path $Tools 'rustfs\rustfs.exe'
if (Test-Listening 9000) {
    Write-Host '[OBS   ] already running on 9000'
} elseif (-not (Test-Path $rustfs)) {
    Write-Warning '[OBS   ] 本机对象存储未安装（推荐用 Docker 方式启动 MinIO，见 docs/06-Docker环境与一键部署手册.md）；跳过'
} else {
    $env:RUSTFS_VOLUMES = Join-Path $Data 'rustfs'
    $env:RUSTFS_ADDRESS = '127.0.0.1:9000'
    $env:RUSTFS_CONSOLE_ADDRESS = '127.0.0.1:9001'
    $env:RUSTFS_ACCESS_KEY = 'clouddrive'
    $env:RUSTFS_SECRET_KEY = 'clouddrive123'
    Start-Process -FilePath $rustfs -ArgumentList '', '--console-address', '127.0.0.1:9001' -WorkingDirectory (Split-Path $rustfs) -WindowStyle Hidden
    Write-Host '[OBS   ] started on 9000 (console 9001)'
}

Write-Host ''
Write-Host 'DONE. Give services 5-10 seconds to accept connections.'
