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
npm test --silent
npm start
