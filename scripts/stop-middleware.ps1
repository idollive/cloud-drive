# Stop middleware containers (data volumes are kept).
# Usage: powershell -ExecutionPolicy Bypass -File scripts\stop-middleware.ps1
$ErrorActionPreference = 'Continue'

$Root = Split-Path -Parent $PSScriptRoot
Set-Location $Root

$compose = @('compose', '--env-file', 'deploy\.env', '-f', 'deploy\docker-compose.yml')

Write-Host '=== Stopping middleware (Docker) ==='
docker @compose stop mysql redis seaweedfs
if ($LASTEXITCODE -ne 0) {
    Write-Error "docker compose stop failed, exit code $LASTEXITCODE"
    exit 1
}

Write-Host ''
docker @compose ps -a --format 'table {{.Name}}\t{{.Status}}'
Write-Host ''
Write-Host 'Middleware stopped, data volumes kept.'
Write-Host 'Remove all : docker compose --env-file deploy\.env -f deploy\docker-compose.yml down'
