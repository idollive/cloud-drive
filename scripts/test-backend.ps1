param(
    [switch]$KeepInfra
)

# Phase G1: start isolated test middleware and run backend tests with one command.
# Prereq: Docker Desktop is running; Maven on PATH (falls back to .tmp/mvn17.bat).
# Usage:
#   powershell -ExecutionPolicy Bypass -File scripts/test-backend.ps1
#   powershell -ExecutionPolicy Bypass -File scripts/test-backend.ps1 -KeepInfra

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$compose = Join-Path $root 'deploy/docker-compose.test.yml'

# The test compose file requires these variables; set them before `compose up`
# so they are not taken from deploy/.env (which holds real deployment values).
$env:MYSQL_ROOT_PASSWORD = 'cd-test-root-2026'
$env:MYSQL_PASSWORD = 'cd-test-mysql-2026'
$env:REDIS_PASSWORD = 'cd-test-redis-2026'
$env:S3_SECRET_KEY = 'cd-test-s3-2026'

Write-Host '[test-backend] starting test middleware (MySQL 3407 / Redis 6380 / S3 9333)...'
docker compose -f $compose up -d --build

Write-Host '[test-backend] waiting for S3 bucket init...'
$deadline = (Get-Date).AddMinutes(3)
$ready = $false
while ((Get-Date) -lt $deadline) {
    $status = docker inspect --format '{{.State.Status}}' cloud-drive-test-seaweedfs-init 2>$null
    if ($status -eq 'exited') {
        $code = docker inspect --format '{{.State.ExitCode}}' cloud-drive-test-seaweedfs-init
        if ($code -eq '0') { $ready = $true; break }
        throw "[test-backend] S3 init failed, exit code=$code"
    }
    Start-Sleep -Seconds 2
}
if (-not $ready) { throw '[test-backend] timed out waiting for S3 init' }

$env:SPRING_PROFILES_ACTIVE = 'test'
$env:MYSQL_HOST = '127.0.0.1'
$env:MYSQL_PORT = '3407'
$env:MYSQL_DATABASE = 'cloud_drive'
$env:MYSQL_USERNAME = 'cloud'
$env:MYSQL_PASSWORD = 'cd-test-mysql-2026'
$env:REDIS_HOST = '127.0.0.1'
$env:REDIS_PORT = '6380'
$env:S3_ENDPOINT = 'http://127.0.0.1:9333'
$env:S3_PUBLIC_ENDPOINT = 'http://127.0.0.1:9333'
$env:S3_ACCESS_KEY = 'clouddrive'
$env:S3_BUCKET = 'cloud-drive'

$mvn = Get-Command mvn -ErrorAction SilentlyContinue
Push-Location (Join-Path $root 'backend')
try {
    if ($mvn) {
        & $mvn.Source -B test
    } elseif (Test-Path (Join-Path $root '.tmp/mvn17.bat')) {
        cmd.exe /c '..\.tmp\mvn17.bat -o test'
    } else {
        throw '[test-backend] mvn not found; install Maven or provide .tmp/mvn17.bat'
    }
    $code = $LASTEXITCODE
} finally {
    Pop-Location
    if (-not $KeepInfra) {
        Write-Host '[test-backend] cleaning up test middleware...'
        docker compose -f $compose down -v --remove-orphans
    }
}
exit $code
