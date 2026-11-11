# 启动后端（本机进程方式，开发环境）
# 用法: powershell -ExecutionPolicy Bypass -File scripts\start-backend.ps1
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$jar  = Join-Path $root 'backend\target\cloud-drive-0.1.0.jar'
$logDir = Join-Path $root 'logs'
if (-not (Test-Path $logDir)) { New-Item -ItemType Directory -Path $logDir | Out-Null }

if (-not (Test-Path $jar)) { throw "未找到 $jar，请先执行: cd backend; mvn package -DskipTests" }

$env:JAVA_HOME = 'C:\Program Files\Java\jdk-17'
$java = Join-Path $env:JAVA_HOME 'bin\java.exe'

# 后台启动，日志写入 logs\backend-dev.log
$p = Start-Process -FilePath $java `
    -ArgumentList @('-jar', $jar, '--spring.profiles.active=dev') `
    -WorkingDirectory $root -WindowStyle Hidden -PassThru `
    -RedirectStandardOutput (Join-Path $logDir 'backend-dev.out.log') `
    -RedirectStandardError  (Join-Path $logDir 'backend-dev.err.log')

"后端已启动 PID=$($p.Id)，日志: $logDir\backend-dev.out.log"
"健康检查: http://127.0.0.1:8080/api/v1/health"
"接口文档: http://127.0.0.1:8080/doc.html"
