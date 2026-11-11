# Start the whole dev stack: middleware (hidden) + backend + frontend (visible windows).
# Usage: powershell -ExecutionPolicy Bypass -File scripts\start-all.ps1
$ErrorActionPreference = 'Stop'

$Root = 'C:\Users\vesperlight\dev\cloud-drive'
$Tools = 'C:\Users\vesperlight\dev\tools'
$JavaHome = 'C:\Program Files\Java\jdk-17'

Write-Host '=== Starting middleware ==='
& "$Root\scripts\start-middleware.ps1"

Write-Host '=== Starting backend (8080) ==='
$env:JAVA_HOME = $JavaHome
$env:Path = "$JavaHome\bin;$env:Path"
$mvn = Join-Path $Tools 'apache-maven-3.9.9\bin\mvn.cmd'
Start-Process -FilePath 'cmd.exe' `
    -ArgumentList '/k', "cd /d `"$Root\backend`" && set JAVA_HOME=$JavaHome && `"$mvn`" spring-boot:run" `
    -WindowStyle Normal

Write-Host '=== Starting frontend (5173) ==='
Start-Process -FilePath 'cmd.exe' `
    -ArgumentList '/k', "cd /d `"$Root\frontend`" && pnpm dev" `
    -WindowStyle Normal

Write-Host ''
Write-Host 'Backend : http://127.0.0.1:8080/api/v1/health'
Write-Host 'Knife4j : http://127.0.0.1:8080/doc.html'
Write-Host 'Frontend: http://127.0.0.1:5173'
