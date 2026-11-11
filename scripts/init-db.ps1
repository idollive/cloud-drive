# One-time MySQL initialization for local development:
#   1. initialize data dir (root without password)
#   2. start mysqld
#   3. set root password, create database + app user, grant privileges
#   4. run deploy\schema.sql and deploy\seed.sql
#   5. stop mysqld
# Usage: powershell -ExecutionPolicy Bypass -File scripts\init-db.ps1
$ErrorActionPreference = 'Stop'

$Tools = 'C:\Users\vesperlight\dev\tools'
$Data  = 'C:\Users\vesperlight\dev\data\mysql'
$Root  = 'C:\Users\vesperlight\dev\cloud-drive'
$Home1 = Join-Path $Tools 'mysql-8.0.29'
$Mysqld = Join-Path $Home1 'bin\mysqld.exe'
$Mysql  = Join-Path $Home1 'bin\mysql.exe'
$Mysqladmin = Join-Path $Home1 'bin\mysqladmin.exe'
$Ini = Join-Path $Home1 'my.ini'

if (-not (Test-Path $Mysqld)) { throw "mysqld not found: $Mysqld; unzip mysql-8.0.29-winx64.zip into $Home1 first" }

# ---------- 1. initialize data dir ----------
if (Test-Path (Join-Path $Data 'mysql')) {
    Write-Host '[init] data dir exists, skip initialize'
} else {
    New-Item -ItemType Directory -Force -Path $Data | Out-Null
    Write-Host '[init] running mysqld --initialize-insecure ...'
    & $Mysqld --defaults-file="$Ini" --initialize-insecure
    if ($LASTEXITCODE -ne 0) { throw "mysqld --initialize-insecure failed: $LASTEXITCODE" }
}

# ---------- 2. start mysqld ----------
$running = Get-NetTCPConnection -LocalPort 3307 -State Listen -ErrorAction SilentlyContinue
if (-not $running) {
    Start-Process -FilePath $Mysqld -ArgumentList "--defaults-file=$Ini" -WindowStyle Hidden
    Write-Host '[init] waiting for mysqld ...'
    $ok = $false
    for ($i = 0; $i -lt 30; $i++) {
        Start-Sleep -Seconds 1
        $conn = Get-NetTCPConnection -LocalPort 3307 -State Listen -ErrorAction SilentlyContinue
        if ($conn) { $ok = $true; break }
    }
    if (-not $ok) { throw 'mysqld did not start within 30s, check data/mysql/*.err' }
}

# ---------- 3. root password + database + app user ----------
$sql = @"
ALTER USER 'root'@'localhost' IDENTIFIED BY 'cloud123456';
CREATE DATABASE IF NOT EXISTS cloud_drive DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS 'cloud'@'localhost' IDENTIFIED BY 'cloud123456';
CREATE USER IF NOT EXISTS 'cloud'@'%' IDENTIFIED BY 'cloud123456';
GRANT ALL PRIVILEGES ON cloud_drive.* TO 'cloud'@'localhost';
GRANT ALL PRIVILEGES ON cloud_drive.* TO 'cloud'@'%';
FLUSH PRIVILEGES;
"@
# first run root has empty password; after that use the password
& $Mysql -h 127.0.0.1 -P 3307 -u root --skip-password -e $sql 2>$null
if ($LASTEXITCODE -ne 0) {
    & $Mysql -h 127.0.0.1 -P 3307 -u root -pcloud123456 -e $sql
    if ($LASTEXITCODE -ne 0) { throw 'failed to configure root/database/user' }
}
Write-Host '[init] database cloud_drive and user cloud ready'

# ---------- 4. schema + seed ----------
$schema = Join-Path $Root 'deploy\schema.sql'
& $Mysql -h 127.0.0.1 -P 3307 -u cloud -pcloud123456 cloud_drive --default-character-set=utf8mb4 -e "source $($schema -replace '\\','/')"
if ($LASTEXITCODE -ne 0) { throw 'schema.sql failed' }
Write-Host '[init] schema.sql applied'

$seed = Join-Path $Root 'deploy\seed.sql'
if (Test-Path $seed) {
    & $Mysql -h 127.0.0.1 -P 3307 -u cloud -pcloud123456 cloud_drive --default-character-set=utf8mb4 -e "source $($seed -replace '\\','/')"
    Write-Host '[init] seed.sql applied'
}

# ---------- 5. stop ----------
& $Mysqladmin -h 127.0.0.1 -P 3307 -u root -pcloud123456 shutdown
Write-Host '[init] mysqld stopped. Start it later with scripts\start-middleware.ps1'
Write-Host 'DONE.'
