# Stop middleware containers (data volumes are kept).
# Usage: powershell -ExecutionPolicy Bypass -File scripts\stop-middleware.ps1
$ErrorActionPreference = 'Continue'

$Root = Split-Path -Parent $PSScriptRoot
Set-Location $Root

$compose = @('compose', '--env-file', 'deploy\.env', '-f', 'deploy\docker-compose.yml')

Write-Host '=== Stopping middleware (Docker) ==='
docker @compose stop mysql redis seaweedfs
Write-Host ''
docker @compose ps -a --format 'table {{.Name}}\t{{.Status}}'
Write-Host ''
Write-Host 'Data volumes are kept. Use "docker @compose down" only if you really want to stop everything.'
