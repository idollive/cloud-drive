# Build/test the backend with JDK 17 (the same major version as the Docker image).
# Usage:
#   powershell -ExecutionPolicy Bypass -File scripts\build-backend.ps1            # mvn test
#   powershell -ExecutionPolicy Bypass -File scripts\build-backend.ps1 -Goal package -SkipTests
param(
    [string]$JdkHome = $env:JAVA_HOME,
    [string]$MavenHome = $env:MAVEN_HOME,
    [string]$Goal = 'test',
    [switch]$SkipTests
)
$ErrorActionPreference = 'Stop'

function Test-Jdk17([string]$JdkDir) {
    if (-not $JdkDir) { return $false }
    $javac = Join-Path $JdkDir 'bin\javac.exe'
    if (-not (Test-Path $javac)) { return $false }
    $version = (& $javac -version 2>&1) -join ' '
    return $version -match '^javac 17\.'
}

$candidates = @($JdkHome) + @(
    (Join-Path $env:ProgramFiles 'Java\jdk-17')
) + @(Get-ChildItem (Join-Path $env:ProgramFiles 'Java') -Directory -Filter 'jdk-17*' -ErrorAction SilentlyContinue |
    ForEach-Object { $_.FullName })
$JdkHome = $candidates | Where-Object { Test-Jdk17 $_ } | Select-Object -First 1
if (-not $JdkHome) {
    throw 'JDK 17 not found. Pass -JdkHome, or set JAVA_HOME to a JDK 17 directory.'
}

$mvn = if ($MavenHome) {
    Join-Path $MavenHome 'bin\mvn.cmd'
} else {
    (Get-Command mvn -ErrorAction SilentlyContinue).Source
}
if (-not $mvn -or -not (Test-Path $mvn)) {
    throw 'Maven not found. Pass -MavenHome (e.g. C:\tools\apache-maven-3.9.9), or add mvn to PATH.'
}

# Keep this session on JDK 17 exactly like the Docker build stage.
$env:JAVA_HOME = $JdkHome
$mvnArgs = @('-B', $Goal)
if ($SkipTests) { $mvnArgs += '-DskipTests' }

Push-Location (Join-Path $PSScriptRoot '..\backend')
try {
    & $mvn @mvnArgs
    exit $LASTEXITCODE
} finally {
    Pop-Location
}
