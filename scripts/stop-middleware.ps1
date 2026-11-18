# Stop middleware containers (data volumes are kept).
# Usage: powershell -ExecutionPolicy Bypass -File scripts\stop-middleware.ps1
$ErrorActionPreference = 'Stop'

$Root = Split-Path -Parent $PSScriptRoot
Set-Location $Root

$EnvFile = Join-Path $Root 'deploy\.env'
$Compose = @('compose', '--env-file', $EnvFile, '-f', (Join-Path $Root 'deploy\docker-compose.yml'))

if (-not (Test-Path $EnvFile)) {
    throw 'deploy\.env is missing. Run scripts\start-all.bat once (it creates the file), or copy deploy\.env.example to deploy\.env.'
}

Write-Host '=== Stopping middleware (Docker) ==='
& docker @Compose stop mysql redis seaweedfs
if ($LASTEXITCODE -ne 0) {
    throw "docker compose stop failed, exit code $LASTEXITCODE"
}

Write-Host ''
& docker @Compose ps -a --format 'table {{.Name}}\t{{.Status}}'
Write-Host ''
Write-Host 'Middleware stopped, data volumes kept.'
Write-Host 'Remove all : docker compose --env-file deploy\.env -f deploy\docker-compose.yml down'
