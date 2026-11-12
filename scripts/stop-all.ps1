# Stop the whole stack (all containers). Data volumes are kept.
# Usage: powershell -ExecutionPolicy Bypass -File scripts\stop-all.ps1
$ErrorActionPreference = 'Continue'

$Root = Split-Path -Parent $PSScriptRoot
Set-Location $Root

$compose = @('compose', '--env-file', 'deploy\.env', '-f', 'deploy\docker-compose.yml')

Write-Host '=== Stopping all services (Docker) ==='
docker @compose stop
if ($LASTEXITCODE -ne 0) {
    Write-Error "docker compose stop failed, exit code $LASTEXITCODE"
    exit 1
}

Write-Host ''
docker @compose ps -a --format 'table {{.Name}}\t{{.Status}}'
Write-Host ''
Write-Host 'Containers stopped, data volumes kept.'
Write-Host 'Start again : scripts\start-all.bat'
Write-Host 'Remove all  : docker compose --env-file deploy\.env -f deploy\docker-compose.yml down'
