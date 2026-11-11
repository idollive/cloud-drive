# Start middleware via Docker: MySQL 3307 / Redis 6379 / SeaweedFS 8333+8888.
# Usage: powershell -ExecutionPolicy Bypass -File scripts\start-middleware.ps1
$ErrorActionPreference = 'Stop'

$Root = Split-Path -Parent $PSScriptRoot
Set-Location $Root

$compose = @('compose', '--env-file', 'deploy\.env', '-f', 'deploy\docker-compose.yml')

Write-Host '=== Starting middleware (Docker) ==='
docker @compose up -d mysql redis seaweedfs seaweedfs-init
if ($LASTEXITCODE -ne 0) { throw "docker compose up failed, exit code $LASTEXITCODE" }

Write-Host ''
Write-Host '=== Status ==='
docker @compose ps -a --format 'table {{.Name}}\t{{.Status}}'

Write-Host ''
Write-Host 'MySQL    : 127.0.0.1:3307  (db cloud_drive, user cloud / cloud123456)'
Write-Host 'Redis    : 127.0.0.1:6379  (password clouddrive123)'
Write-Host 'SeaweedFS: S3 127.0.0.1:8333, Filer http://127.0.0.1:8888'
