# Stop the local dev processes so that the Docker stack (scripts\start-all) can take over.
# Usage:
#   powershell -ExecutionPolicy Bypass -File scripts\stop-dev.ps1            # stop them
#   powershell -ExecutionPolicy Bypass -File scripts\stop-dev.ps1 -DryRun    # only list them
#
# What counts as "dev":
#   - java.exe running  -jar target/cloud-drive-0.1.0.jar  (dev backend, port 8080)
#   - node.exe running  node_modules/vite/bin/vite.js       (dev frontend, port 5173)
# The Vite match requires the node_modules\vite path, so unrelated Node programs
# (for example a tool installed under %USERPROFILE%\.vite-plus\) are not touched.
# Matching is done on the command line, never on the port alone, so unrelated
# Java/Node programs are left untouched.

param(
    [switch]$DryRun
)

$ErrorActionPreference = 'Stop'

$Root = Split-Path -Parent $PSScriptRoot
Set-Location $Root

function Get-DevProcesses {
    $found = @()
    $candidates = Get-CimInstance Win32_Process -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -eq 'java.exe' -or $_.Name -eq 'node.exe' }

    foreach ($p in $candidates) {
        $cmd = $p.CommandLine
        if (-not $cmd) { continue }

        if ($p.Name -eq 'java.exe' -and $cmd -match 'cloud-drive[^\\/]*\.jar') {
            $found += [pscustomobject]@{
                Id      = [int]$p.ProcessId
                Name    = $p.Name
                Kind    = 'dev backend (8080)'
                Command = $cmd
            }
        }
        elseif ($p.Name -eq 'node.exe' -and $cmd -match '(?i)[\\/]node_modules[\\/]vite[\\/]') {
            $found += [pscustomobject]@{
                Id      = [int]$p.ProcessId
                Name    = $p.Name
                Kind    = 'dev frontend (5173)'
                Command = $cmd
            }
        }
    }
    return $found
}

function Get-PortOwners {
    param([int[]]$Ports)
    $owners = @()
    foreach ($port in $Ports) {
        $conn = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1
        if ($conn) { $owners += [pscustomobject]@{ Port = $port; Pid = [int]$conn.OwningProcess } }
    }
    return $owners
}

Write-Host '=== Looking for local dev processes ===' -ForegroundColor Cyan
$dev = @(Get-DevProcesses)

if ($dev.Count -eq 0) {
    Write-Host 'No dev backend / Vite dev server is running.' -ForegroundColor Green
    foreach ($o in Get-PortOwners -Ports @(8080, 5173)) {
        $p = Get-Process -Id $o.Pid -ErrorAction SilentlyContinue
        if ($p) {
            Write-Host ("  port {0} is still held by PID {1} ({2}) - not a cloud-drive dev process, left untouched." -f $o.Port, $o.Pid, $p.ProcessName) -ForegroundColor Yellow
        }
    }
    exit 0
}

foreach ($d in $dev) {
    Write-Host ("  PID {0,-6} {1,-16} {2}" -f $d.Id, $d.Kind, $d.Command) -ForegroundColor Yellow
}

if ($DryRun) {
    Write-Host ''
    Write-Host 'Dry run: nothing was stopped. Re-run without -DryRun to stop them.' -ForegroundColor Cyan
    exit 0
}

Write-Host ''
Write-Host '=== Stopping ===' -ForegroundColor Cyan
foreach ($d in $dev) {
    try {
        Stop-Process -Id $d.Id -Force -ErrorAction Stop
        Write-Host ("  stopped PID {0} ({1})" -f $d.Id, $d.Kind) -ForegroundColor Green
    }
    catch {
        Write-Host ("  could not stop PID {0}: {1}" -f $d.Id, $_.Exception.Message) -ForegroundColor Red
    }
}

# Wait for the ports to be released (Stop-Process is asynchronous).
$deadline = (Get-Date).AddSeconds(15)
do {
    $busy = @(Get-PortOwners -Ports @(8080, 5173))
    if ($busy.Count -eq 0) { break }
    Start-Sleep -Milliseconds 300
} while ((Get-Date) -lt $deadline)

$busy = @(Get-PortOwners -Ports @(8080, 5173))
if ($busy.Count -eq 0) {
    Write-Host ''
    Write-Host 'Dev processes stopped; ports 8080 and 5173 are free.' -ForegroundColor Green
    Write-Host 'Now start the Docker stack: scripts\start-all.bat' -ForegroundColor Green
}
else {
    foreach ($o in $busy) {
        Write-Host ("  port {0} is still busy (PID {1})" -f $o.Port, $o.Pid) -ForegroundColor Yellow
    }
    Write-Host 'Some ports are still held; check the PIDs above before starting the stack.' -ForegroundColor Yellow
    exit 1
}
