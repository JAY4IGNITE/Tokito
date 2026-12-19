# Background battery use of Tokito on a real phone (an emulator has no battery model).
# Usage: .\benchmark\battery.ps1 -Serial <adb serial> -Minutes 60
# Unplug nothing: it asks Android's own batterystats how much of the battery Tokito used while the phone sat idle with
# notification capture on. Compare "Estimated power use (mAh)" with the phone's capacity; the target is under 3 % per hour.
param([Parameter(Mandatory)][string] $Serial, [int] $Minutes = 60)
$ErrorActionPreference = "Stop"
function Adb { & adb -s $Serial @args }
Adb shell dumpsys batterystats --reset | Out-Null
Adb shell dumpsys battery unplug | Out-Null
Write-Host "Idle for $Minutes minutes with the screen off..."
Adb shell input keyevent KEYCODE_SLEEP
Start-Sleep -Seconds ($Minutes * 60)
$uid = (Adb shell dumpsys package com.teamtokito.tokito | Select-String "userId=(\d+)").Matches[0].Groups[1].Value
$stats = Adb shell dumpsys batterystats --charged
$mah = ($stats | Select-String "Uid u0a$($uid - 10000):.*?([\d.]+)" | Select-Object -First 1)
Adb shell dumpsys battery reset | Out-Null
$cap = (Adb shell dumpsys batterystats | Select-String "Capacity: ([\d.]+)" | Select-Object -First 1).Matches[0].Groups[1].Value
Write-Host "Tokito line from batterystats: $mah"
Write-Host "Battery capacity: $cap mAh. Percent per hour = (mAh used / capacity) * 100 * (60 / $Minutes)"
