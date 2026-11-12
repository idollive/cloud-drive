# Start the whole stack with Docker: MySQL / Redis / SeaweedFS / backend / frontend.
# Usage: powershell -ExecutionPolicy Bypass -File scripts\start-all.ps1
$ErrorActionPreference = 'Stop'

$Root = Split-Path -Parent $PSScriptRoot
Set-Location $Root

$compose = @('compose', '--env-file', 'deploy\.env', '-f', 'deploy\docker-compose.yml')

# Preflight: fail fast with a clear hint instead of docker's "ports are not available".
# (A stray `java -jar` from a manual test is the usual culprit for 8080.)
# Ports already published by this stack are fine; compose will reuse them.
$published = docker ps --filter 'name=cloud-drive-' --format '{{.Ports}}'
foreach ($port in 80, 8080) {
    if ($published -match ":$port->") { continue }
    $listener = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue |
        Select-Object -First 1
    if (-not $listener) { continue }
    $proc = Get-Process -Id $listener.OwningProcess -ErrorAction SilentlyContinue
    if ($proc -and $proc.ProcessName -notmatch 'docker|vpnkit|wslrelay') {
        Write-Host "Port $port is already in use by PID $($proc.Id) ($($proc.ProcessName))." -ForegroundColor Yellow
        Write-Host "Stop it first: Stop-Process -Id $($proc.Id) -Force   (or: taskkill /PID $($proc.Id) /F)" -ForegroundColor Yellow
        throw "Port $port is busy; compose would fail with 'ports are not available'."
    }
}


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
