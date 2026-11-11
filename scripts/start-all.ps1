# Start the whole stack with Docker: MySQL / Redis / SeaweedFS / backend / frontend.
# Usage: powershell -ExecutionPolicy Bypass -File scripts\start-all.ps1
$ErrorActionPreference = 'Stop'

$Root = Split-Path -Parent $PSScriptRoot
Set-Location $Root

$compose = @('compose', '--env-file', 'deploy\.env', '-f', 'deploy\docker-compose.yml')

Write-Host '=== Building and starting all services (Docker) ==='
docker @compose up -d --build
if ($LASTEXITCODE -ne 0) { throw "docker compose up failed, exit code $LASTEXITCODE" }

Write-Host ''
Write-Host '=== Status ==='
docker @compose ps -a --format 'table {{.Name}}\t{{.Status}}'

Write-Host ''
Write-Host 'Frontend : http://localhost/'
Write-Host 'Backend  : http://localhost:8080/api/v1/health'
Write-Host 'Knife4j  : http://localhost:8080/doc.html'
Write-Host 'Filer    : http://localhost:8888'
Write-Host ''
Write-Host 'First start takes several minutes (image build + MySQL init). Watch with:'
Write-Host '  docker compose --env-file deploy\.env -f deploy\docker-compose.yml logs -f --tail=50'
