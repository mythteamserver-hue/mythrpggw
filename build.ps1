param([string]$MavenExecutable = 'mvn', [switch]$Offline)
$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    $mavenArgs = @("-Dmaven.repo.local=$PSScriptRoot\.m2", '--batch-mode', '--no-transfer-progress')
    if ($Offline) { $mavenArgs += '--offline' }
    & $MavenExecutable @mavenArgs package
    if ($LASTEXITCODE -ne 0) { throw "Build failed: $LASTEXITCODE" }
} finally { Pop-Location }
