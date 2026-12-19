# Lets the phone reach the Tokito agent. Windows blocks incoming connections on "Public" Wi-Fi until you allow them,
# and a closed firewall prompt is the most common reason the phone cannot connect. Run once, as administrator.
param([int] $Port = 8443)
if (-not ([Security.Principal.WindowsPrincipal][Security.Principal.WindowsIdentity]::GetCurrent()).IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) {
  Write-Error "Run this in a PowerShell window opened with 'Run as administrator'."; exit 1
}
Get-NetFirewallRule -DisplayName "Tokito agent" -ErrorAction SilentlyContinue | Remove-NetFirewallRule
New-NetFirewallRule -DisplayName "Tokito agent" -Direction Inbound -Protocol TCP -LocalPort $Port -Action Allow -Profile Any | Out-Null
Write-Host "Allowed incoming connections to the Tokito agent on port $Port."
