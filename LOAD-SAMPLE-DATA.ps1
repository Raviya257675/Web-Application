# Adds the invented Sri Lankan sample hospital to an empty database, once.
# Existing accounts stay. Nothing is added if the hospital already has departments.
$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot

if (Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue) {
    Write-Host 'The application is still running. Press Ctrl+C in its terminal, then run this again.' -ForegroundColor Red
    exit 1
}

# Use the newest build.
$built = 'backend\target\hospital-management-system.jar'
$jar = 'hospital-management-system.jar'
if ((Test-Path $built) -and (-not (Test-Path $jar) -or (Get-Item $built).LastWriteTime -gt (Get-Item $jar).LastWriteTime)) {
    Copy-Item $built $jar -Force
    Write-Host 'Updated the application to the newest build.'
}

if (Test-Path 'data') {
    $backup = 'backups\data-' + (Get-Date -Format 'yyyyMMdd-HHmmss')
    New-Item -ItemType Directory -Force $backup | Out-Null
    Copy-Item 'data\*' $backup -Recurse
    Write-Host "Your database was backed up to $backup"
}

$env:APP_SEED_ENABLED = 'true'
Write-Host 'Starting. When "Sample data added" appears, open http://localhost:8080 and keep this window open.' -ForegroundColor Green
try {
    & java -jar $jar
} finally {
    Remove-Item Env:APP_SEED_ENABLED -ErrorAction SilentlyContinue
}
