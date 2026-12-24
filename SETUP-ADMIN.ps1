$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot
Write-Host 'Hospital administrator setup. Stop the running backend before continuing.'
Write-Host 'There can be only one administrator. Nothing changes if one already exists.'

if (Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue) {
    Write-Host 'Port 8080 is in use. Press Ctrl+C in the old backend terminal, then run this again.' -ForegroundColor Red
    exit 1
}

while ($true) {
    $email = "$(Read-Host 'Administrator email')".Trim()
    if ($email -match '^[^\s@]+@[^\s@]+\.[^\s@]+$') { break }
    Write-Host 'That is not a valid email address. Example: name@gmail.com' -ForegroundColor Yellow
}
while ($true) {
    $secret = Read-Host 'New password for this site, at least 12 characters (shown as *)' -AsSecureString
    $password = [System.Net.NetworkCredential]::new('', $secret).Password
    $secret.Dispose()
    if ($password.Length -lt 12) {
        Write-Host "Too short: $($password.Length) characters. Use at least 12." -ForegroundColor Yellow
    } elseif ([Text.Encoding]::UTF8.GetByteCount($password) -gt 72) {
        Write-Host 'Too long. Use at most 72 characters.' -ForegroundColor Yellow
    } else { break }
}

$env:APP_ADMIN_EMAIL = $email
$env:APP_ADMIN_PASSWORD = $password
Write-Host 'Starting. When "Started HmsApplication" appears, open http://localhost:8080 and keep this window open.' -ForegroundColor Green
try {
    & java -jar hospital-management-system.jar
} finally {
    Remove-Item Env:APP_ADMIN_EMAIL, Env:APP_ADMIN_PASSWORD -ErrorAction SilentlyContinue
}
