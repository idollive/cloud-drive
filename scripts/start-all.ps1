# Start the whole stack with Docker and wait until it is actually ready.
# Usage:
#   powershell -ExecutionPolicy Bypass -File scripts\start-all.ps1
#   powershell -ExecutionPolicy Bypass -File scripts\start-all.ps1 -NoBuild
#   powershell -ExecutionPolicy Bypass -File scripts\start-all.ps1 -TimeoutSeconds 600
#   powershell -ExecutionPolicy Bypass -File scripts\start-all.ps1 -StopDev   # stop dev backend/Vite first
#
# This script does more than "docker compose up -d":
#   1. creates deploy\.env from deploy\.env.example when it is missing;
#   2. replaces an empty / placeholder / too-short JWT_SECRET with a random one
#      (the prod profile refuses to start with the built-in default secret);
#   3. builds and starts all containers;
#   4. waits for MySQL, Redis, SeaweedFS, backend (/api/v1/health) and frontend;
#   5. dumps container logs and exits with a non-zero code when startup fails,
#      instead of printing "started" while the backend is crash-looping.

param(
    [switch]$NoBuild,
    [switch]$StopDev,
    [int]$TimeoutSeconds = 420
)

$ErrorActionPreference = 'Stop'

$Root = Split-Path -Parent $PSScriptRoot
Set-Location $Root

if ($StopDev) {
    Write-Host '=== Stopping local dev processes (-StopDev) ===' -ForegroundColor Cyan
    & (Join-Path $PSScriptRoot 'stop-dev.ps1')
    if ($LASTEXITCODE -ne 0) {
        throw 'stop-dev.ps1 reports busy ports; free them and retry.'
    }
    Write-Host ''
}

$EnvFile = Join-Path $Root 'deploy\.env'
$EnvExample = Join-Path $Root 'deploy\.env.example'
$Compose = @('compose', '--env-file', $EnvFile, '-f', (Join-Path $Root 'deploy\docker-compose.yml'))
$Utf8NoBom = New-Object System.Text.UTF8Encoding($false)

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

function Set-EnvValue {
    param([string[]]$Lines, [string]$Key, [string]$Value)
    $pattern = '^\s*' + [regex]::Escape($Key) + '='
    $result = New-Object System.Collections.Generic.List[string]
    $replaced = $false
    foreach ($line in $Lines) {
        if (-not $replaced -and [regex]::IsMatch($line, $pattern)) {
            $result.Add(('{0}={1}' -f $Key, $Value))
            $replaced = $true
        } else {
            $result.Add($line)
        }
    }
    if (-not $replaced) { $result.Add(('{0}={1}' -f $Key, $Value)) }
    return $result.ToArray()
}

function New-RandomSecret {
    $bytes = New-Object byte[] 48
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    return [Convert]::ToBase64String($bytes)
}

function Get-ContainerState {
    param([string]$Name)
    $state = & docker inspect --format '{{.State.Status}}' $Name 2>$null
    if ($LASTEXITCODE -ne 0) { return 'missing' }
    return ([string]$state).Trim()
}

function Test-BackendHealthy {
    param([string]$Url)
    try {
        $response = Invoke-RestMethod -Uri $Url -TimeoutSec 5
        return ($response.code -eq 0)
    } catch {
        return $false
    }
}

function Test-FrontendUp {
    param([string]$Url)
    try {
        $response = Invoke-WebRequest -Uri $Url -UseBasicParsing -TimeoutSec 5
        return ($response.StatusCode -eq 200)
    } catch {
        return $false
    }
}

function Show-Logs {
    param([string]$Service, [int]$Tail = 60)
    Write-Host "--- docker compose logs --tail=$Tail $Service ---" -ForegroundColor DarkGray
    & docker @Compose logs --tail $Tail $Service 2>&1 | ForEach-Object { Write-Host "  $_" }
}

# ---------------------------------------------------------------- preflight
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

# The prod profile rejects the built-in default secret; fill in a random one automatically.
$jwt = Get-EnvValue $envLines 'JWT_SECRET'
$placeholders = @(
    '',
    'cloud-drive-prod-secret-key-change-me-2026-32bytes',
    'cloud-drive-dev-secret-key-please-change-in-production-2026',
    'change-me',
    'changeme',
    'your-secret'
)
if ($null -eq $jwt -or $placeholders -contains $jwt -or $jwt.Length -lt 32) {
    $secret = New-RandomSecret
    $envLines = @(Set-EnvValue $envLines 'JWT_SECRET' $secret)
    [IO.File]::WriteAllLines($EnvFile, [string[]]$envLines, $Utf8NoBom)
    Write-Host 'JWT_SECRET was empty, a placeholder or shorter than 32 chars.' -ForegroundColor Yellow
    Write-Host 'Generated a random one in deploy\.env; previously issued login tokens are invalid now.' -ForegroundColor Yellow
}

# Refuse to start with template passwords still in deploy\.env.
$requiredSecrets = @('MYSQL_ROOT_PASSWORD', 'MYSQL_PASSWORD', 'REDIS_PASSWORD', 'S3_SECRET_KEY')
$missingSecrets = @()
foreach ($key in $requiredSecrets) {
    $value = Get-EnvValue $envLines $key
    if ([string]::IsNullOrWhiteSpace($value) -or $value -eq 'CHANGE_ME') { $missingSecrets += $key }
}
if ($missingSecrets.Count -gt 0) {
    Write-Host ('deploy\.env still contains placeholder/empty values for: ' + ($missingSecrets -join ', ')) -ForegroundColor Red
    Write-Host 'Open deploy\.env and replace every CHANGE_ME with a strong password, then run this script again.' -ForegroundColor Yellow
    throw 'deploy\.env is not configured.'
}

$backendPort = 8080
$frontendPort = 8090
$filerPort = 8888
$value = Get-EnvValue $envLines 'BACKEND_HOST_PORT'
if ($value -and $value -match '^\d+$') { $backendPort = [int]$value }
$value = Get-EnvValue $envLines 'FRONTEND_HOST_PORT'
if ($value -and $value -match '^\d+$') { $frontendPort = [int]$value }
$value = Get-EnvValue $envLines 'SEAWEEDFS_FILER_PORT'
if ($value -and $value -match '^\d+$') { $filerPort = [int]$value }

# Fail fast with a clear hint instead of docker's "ports are not available".
$published = @(& docker ps --filter 'name=cloud-drive-' --format '{{.Ports}}')
$publishedText = ($published -join ' ')
foreach ($port in @($frontendPort, $backendPort)) {
    if ($publishedText -match (':' + $port + '->')) { continue }
    $listener = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1
    if (-not $listener) { continue }
    $process = Get-Process -Id $listener.OwningProcess -ErrorAction SilentlyContinue
    if ($process -and $process.ProcessName -notmatch 'docker|vpnkit|wslrelay') {
        Write-Host ("Port {0} is already in use by PID {1} ({2})." -f $port, $process.Id, $process.ProcessName) -ForegroundColor Yellow
        Write-Host ("Stop it first: Stop-Process -Id {0} -Force   (or: taskkill /PID {0} /F)" -f $process.Id) -ForegroundColor Yellow
        throw "Port $port is busy; docker compose would fail with 'ports are not available'."
    }
}

# ---------------------------------------------------------------- start
Write-Host ''
Write-Host '=== Building and starting all services (Docker) ===' -ForegroundColor Cyan
$upArgs = $Compose + @('up', '-d')
if (-not $NoBuild) { $upArgs += '--build' }
& docker @upArgs
if ($LASTEXITCODE -ne 0) { throw "docker compose up failed, exit code $LASTEXITCODE" }

# ---------------------------------------------------------------- wait until ready
$backendUrl = "http://127.0.0.1:$backendPort/api/v1/health"
$frontendUrl = if ($frontendPort -eq 80) { 'http://localhost/' } else { "http://localhost:$frontendPort/" }

Write-Host ''
Write-Host ("=== Waiting for the stack to become ready (timeout {0}s) ===" -f $TimeoutSeconds) -ForegroundColor Cyan
$deadline = (Get-Date).AddSeconds($TimeoutSeconds)
$backendReady = $false
$frontendReady = $false
$backendFailureSince = $null
$frontendFailureSince = $null

while ((Get-Date) -lt $deadline) {
    $state = Get-ContainerState 'cloud-drive-backend'
    if (@('restarting', 'exited', 'dead', 'missing') -contains $state) {
        if (-not $backendFailureSince) { $backendFailureSince = Get-Date }
        elseif (((Get-Date) - $backendFailureSince).TotalSeconds -gt 25) {
            Write-Host ''
            Write-Host "Backend container state is '$state' - it cannot become healthy." -ForegroundColor Red
            Show-Logs 'backend'
            throw 'Backend failed to start; see the log lines above.'
        }
    } else {
        $backendFailureSince = $null
        if (-not $backendReady) { $backendReady = Test-BackendHealthy $backendUrl }
    }

    if ($backendReady -and -not $frontendReady) {
        $frontendState = Get-ContainerState 'cloud-drive-frontend'
        if (@('restarting', 'exited', 'dead', 'missing') -contains $frontendState) {
            if (-not $frontendFailureSince) { $frontendFailureSince = Get-Date }
            elseif (((Get-Date) - $frontendFailureSince).TotalSeconds -gt 25) {
                Write-Host ''
                Write-Host "Frontend container state is '$frontendState' - it cannot become ready." -ForegroundColor Red
                Show-Logs 'frontend'
                throw 'Frontend failed to start; see the log lines above.'
            }
        } else {
            $frontendFailureSince = $null
            $frontendReady = Test-FrontendUp $frontendUrl
        }
    }

    if ($backendReady -and $frontendReady) { break }
    Write-Host -NoNewline '.'
    Start-Sleep -Seconds 3
}
Write-Host ''

if (-not $backendReady -or -not $frontendReady) {
    Write-Host ("Timed out after {0}s. Current container status:" -f $TimeoutSeconds) -ForegroundColor Red
    & docker @Compose ps -a --format 'table {{.Name}}\t{{.Status}}'
    Show-Logs 'backend'
    Show-Logs 'frontend'
    throw 'Stack did not become ready in time.'
}

# ---------------------------------------------------------------- report
Write-Host ''
& docker @Compose ps -a --format 'table {{.Name}}\t{{.Status}}'
Write-Host ''
Write-Host '=== All services are ready ===' -ForegroundColor Green
Write-Host "Frontend : $frontendUrl"
Write-Host "Backend  : http://localhost:$backendPort/api/v1/health"
Write-Host "Knife4j  : http://localhost:$backendPort/doc.html"
Write-Host "Filer    : http://localhost:$filerPort"
Write-Host ''
Write-Host 'Accounts : demo / Demo@123456 after "node scripts\seed-demo.mjs"; admin password is set at deployment; test is disabled'
