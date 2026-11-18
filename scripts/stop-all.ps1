# Stop the whole stack (all containers). Data volumes are kept.
# Usage: powershell -ExecutionPolicy Bypass -File scripts\stop-all.ps1
$ErrorActionPreference = 'Stop'

$Root = Split-Path -Parent $PSScriptRoot
Set-Location $Root

$EnvFile = Join-Path $Root 'deploy\.env'
$Compose = @('compose', '--env-file', $EnvFile, '-f', (Join-Path $Root 'deploy\docker-compose.yml'))

if (-not (Test-Path $EnvFile)) {
    throw 'deploy\.env is missing. Run scripts\start-all.bat once (it creates the file), or copy deploy\.env.example to deploy\.env.'
}

Write-Host '=== Stopping all services (Docker) ==='
& docker @Compose stop
if ($LASTEXITCODE -ne 0) {
    throw "docker compose stop failed, exit code $LASTEXITCODE"
}

Write-Host ''
& docker @Compose ps -a --format 'table {{.Name}}\t{{.Status}}'
Write-Host ''
Write-Host 'Containers stopped, data volumes kept.'
Write-Host 'Start again : scripts\start-all.bat'
Write-Host 'Remove all  : docker compose --env-file deploy\.env -f deploy\docker-compose.yml down'
