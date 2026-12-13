# Use a dedicated test device with Tokito installed and first-run setup complete.
param([Parameter(Mandatory)][string] $Serial, [int] $Iterations = 5)
$ErrorActionPreference = "Stop"
function Invoke-TokitoAdb {
    $result = & adb -s $Serial @args
    if ($LASTEXITCODE) { throw "ADB command failed" }
    $result
}
$pkg = "com.teamtokito.tokito"
$component = "$pkg/.MainActivity"
$size = (Invoke-TokitoAdb shell wm size | Select-Object -Last 1)
if ($size -notmatch '(\d+)x(\d+)') { throw "Unknown display size" }
$x = [int]([int]$Matches[1] * .5)
$top = [int]([int]$Matches[2] * .3)
$bottom = [int]([int]$Matches[2] * .7)
foreach ($i in 1..$Iterations) {
    Invoke-TokitoAdb shell am start -W -S -n $component
    Start-Sleep -Seconds 4
    Invoke-TokitoAdb shell input keyevent KEYCODE_HOME
    Start-Sleep -Seconds 1
    Invoke-TokitoAdb shell am start -W -n $component
    Start-Sleep -Seconds 1
}
Invoke-TokitoAdb shell dumpsys gfxinfo $pkg reset | Out-Null
foreach ($i in 1..$Iterations) {
    Invoke-TokitoAdb shell input swipe $x $bottom $x $top 450
    Invoke-TokitoAdb shell input swipe $x $top $x $bottom 450
}
Invoke-TokitoAdb shell dumpsys gfxinfo $pkg framestats
Invoke-TokitoAdb shell dumpsys meminfo $pkg
