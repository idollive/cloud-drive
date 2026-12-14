# Start middleware via Docker (MySQL / Redis / SeaweedFS / bucket init) and wait until ready.
# Usage: powershell -ExecutionPolicy Bypass -File scripts\start-middleware.ps1 [-TimeoutSeconds 240]
#
# The script waits for MySQL/Redis health, the SeaweedFS S3 port and the one-shot
# bucket-init container, so "started" really means "usable by the backend".

param(
    [int]$TimeoutSeconds = 240
)

$ErrorActionPreference = 'Stop'

$Root = Split-Path -Parent $PSScriptRoot
Set-Location $Root

$EnvFile = Join-Path $Root 'deploy\.env'
$EnvExample = Join-Path $Root 'deploy\.env.example'
$Compose = @('compose', '--env-file', $EnvFile, '-f', (Join-Path $Root 'deploy\docker-compose.yml'))

function Read-EnvLines {
    if (-not (Test-Path $EnvFile)) { return @() }
    return [IO.File]::ReadAllLines($EnvFile)
}

function Get-EnvValue {
    param([string[]]$Lines, [string]$Key)
    $pattern = '^\s*' + [regex]::Escape($Key) + '=(.*)$'
    foreach ($line in $Lines) {
        $match = [regex]::Match($line, $pattern)
        if ($match.Success) { return $match.Groups[1].Value.Trim() }
    }
    return $null
}

function Get-ContainerStatus {
    param([string]$Name)
    $status = & docker inspect --format '{{.State.Status}}' $Name 2>$null
    if ($LASTEXITCODE -ne 0) { return 'missing' }
    return ([string]$status).Trim()
}

function Get-ContainerHealth {
    param([string]$Name)
    $health = & docker inspect --format '{{if .State.Health}}{{.State.Health.Status}}{{else}}none{{end}}' $Name 2>$null
    if ($LASTEXITCODE -ne 0) { return 'missing' }
    return ([string]$health).Trim()
}

function Get-ContainerExitCode {
    param([string]$Name)
    $code = & docker inspect --format '{{.State.ExitCode}}' $Name 2>$null
    if ($LASTEXITCODE -ne 0) { return $null }
    return [int]([string]$code).Trim()
}

function Test-TcpPort {
    param([int]$Port)
    $client = New-Object System.Net.Sockets.TcpClient
    try {
        $client.Connect('127.0.0.1', $Port)
        return $true
    } catch {
        return $false
    } finally {
        $client.Close()
    }
}

function Show-Logs {
    param([string]$Service, [int]$Tail = 60)
    Write-Host "--- docker compose logs --tail=$Tail $Service ---" -ForegroundColor DarkGray
    & docker @Compose logs --tail $Tail $Service 2>&1 | ForEach-Object { Write-Host "  $_" }
}

& docker info 2>&1 | Out-Null
if ($LASTEXITCODE -ne 0) {
    throw 'Docker is not reachable. Start Docker Desktop, wait until it reports "Engine running", then run this script again.'
}

if (-not (Test-Path $EnvFile)) {
    if (-not (Test-Path $EnvExample)) { throw "Missing both $EnvFile and $EnvExample." }
    Copy-Item -LiteralPath $EnvExample -Destination $EnvFile
    Write-Host 'Created deploy\.env from deploy\.env.example' -ForegroundColor Yellow
}

$envLines = @(Read-EnvLines)
$s3Port = 8333
$value = Get-EnvValue $envLines 'SEAWEEDFS_S3_PORT'
if ($value -and $value -match '^\d+$') { $s3Port = [int]$value }

Write-Host '=== Starting middleware (Docker) ===' -ForegroundColor Cyan
& docker @Compose up -d mysql redis seaweedfs seaweedfs-init
if ($LASTEXITCODE -ne 0) { throw "docker compose up failed, exit code $LASTEXITCODE" }

Write-Host ''
Write-Host ("=== Waiting for middleware to become ready (timeout {0}s) ===" -f $TimeoutSeconds) -ForegroundColor Cyan
$deadline = (Get-Date).AddSeconds($TimeoutSeconds)
$mysqlReady = $false
$redisReady = $false
$s3Ready = $false
$initDone = $false
$initExitCode = $null

while ((Get-Date) -lt $deadline) {
    if (-not $mysqlReady -and (Get-ContainerHealth 'cloud-drive-mysql') -eq 'healthy') { $mysqlReady = $true }
    if (-not $redisReady -and (Get-ContainerHealth 'cloud-drive-redis') -eq 'healthy') { $redisReady = $true }
    if (-not $initDone) {
        $initExitCode = Get-ContainerExitCode 'cloud-drive-seaweedfs-init'
        if ($null -ne $initExitCode) {
            if ($initExitCode -eq 0) {
                $initDone = $true
            } else {
                Write-Host ''
                Write-Host "seaweedfs-init failed (exit code $initExitCode); the bucket was not created." -ForegroundColor Red
                Show-Logs 'seaweedfs-init'
                throw 'seaweedfs-init failed.'
            }
        }
    }
    if (-not $s3Ready -and (Get-ContainerStatus 'cloud-drive-seaweedfs') -eq 'running') {
        $s3Ready = Test-TcpPort $s3Port
    }
    if ($mysqlReady -and $redisReady -and $initDone -and $s3Ready) { break }
    Write-Host -NoNewline '.'
    Start-Sleep -Seconds 2
}
Write-Host ''

if (-not ($mysqlReady -and $redisReady -and $initDone -and $s3Ready)) {
    Write-Host ("Timed out after {0}s. Current container status:" -f $TimeoutSeconds) -ForegroundColor Red
    & docker @Compose ps -a --format 'table {{.Name}}\t{{.Status}}'
    if (-not $mysqlReady) { Show-Logs 'mysql' }
    if (-not $redisReady) { Show-Logs 'redis' }
    if (-not $s3Ready) { Show-Logs 'seaweedfs' }
    if (-not $initDone) { Show-Logs 'seaweedfs-init' }
    throw 'Middleware did not become ready in time.'
}

Write-Host ''
& docker @Compose ps -a --format 'table {{.Name}}\t{{.Status}}'
Write-Host ''
Write-Host '=== Middleware is ready ===' -ForegroundColor Green
Write-Host 'MySQL    : 127.0.0.1:3307  (db cloud_drive, user cloud; password from deploy/.env)'
Write-Host 'Redis    : 127.0.0.1:6379  (password from deploy/.env)'
Write-Host "SeaweedFS: S3 127.0.0.1:$s3Port, Filer http://127.0.0.1:8888"
