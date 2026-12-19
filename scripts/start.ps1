# One command to run the laptop agent on Windows: installs, creates agent\.env with random secrets on first run, tests, starts.
# Run PowerShell as Administrator if you want it to edit the real hosts file.
$ErrorActionPreference = "Stop"
Set-Location (Join-Path $PSScriptRoot "..\agent")
if (-not (Test-Path node_modules)) { npm install --no-audit --no-fund }
if (-not (Test-Path .env)) {
  function New-Secret { node -e "console.log(require('crypto').randomBytes(24).toString('hex'))" }
  (Get-Content .env.example) -replace '^JWT_SECRET=.*', "JWT_SECRET=$(New-Secret)" -replace '^HMAC_PEPPER=.*', "HMAC_PEPPER=$(New-Secret)" -replace '^ADMIN_PASSWORD=.*', "ADMIN_PASSWORD=$(New-Secret)" -replace '^OWNER_PASSWORD=.*', "OWNER_PASSWORD=$(New-Secret)" | Set-Content .env
  Write-Host "Created agent\.env. The first admin password is in that file."
}
# Windows blocks incoming connections on Public Wi-Fi until allowed; do it now when running as administrator.
if (([Security.Principal.WindowsPrincipal][Security.Principal.WindowsIdentity]::GetCurrent()).IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) { & (Join-Path $PSScriptRoot "allow-firewall.ps1") }
npm test --silent
npm start
