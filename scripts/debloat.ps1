<#
.SYNOPSIS
    Haqu H3 Ultra (Dangbei OS / CVTE MT9660) Debloat & OTA Lockdown Script (Windows PowerShell).
.DESCRIPTION
    Uses `pm uninstall --user 0` (persists across reboot; reversible via `-Restore`).
.EXAMPLE
    .\scripts\debloat.ps1 -TargetIp 192.168.1.100 -DryRun
    .\scripts\debloat.ps1 -TargetIp 192.168.1.100
    .\scripts\debloat.ps1 -TargetIp 192.168.1.100 -KeepLauncher
    .\scripts\debloat.ps1 -TargetIp 192.168.1.100 -RemoveScreencast
    .\scripts\debloat.ps1 -TargetIp 192.168.1.100 -Restore
#>

[CmdletBinding()]
param(
    [Parameter(Mandatory = $true, Position = 0)]
    [string]$TargetIp,

    [switch]$DryRun,
    [switch]$KeepLauncher,
    [switch]$RemoveScreencast,
    [switch]$Restore
)

$ErrorActionPreference = "Stop"

if (-not (Get-Command adb -ErrorAction SilentlyContinue)) {
    Write-Error "adb not found in PATH. Install with: winget install Google.PlatformTools"
    exit 1
}

$Serial = "${TargetIp}:5555"

$TargetPkgs = @(
    "com.zhixin.smarthw",
    "com.dangbei.lerad.etna.haqu",
    "com.android.dynsystem",
    "com.dangbei.lerad.rocky",
    "com.dangbei.lerad.videoposter",
    "com.dangbei.dbmusic.dbos.tab",
    "com.gitvvideo.dangbei",
    "com.dangbei.lerad.screensaver",
    "com.dangbei.lerad.leradwatcher",
    "com.dangbei.zhushou.os",
    "com.dangbei.hqguide",
    "com.cvte.salesservice"
)

$StockLauncher = "com.dangbei.leard.leradlauncher"

$ScreencastPkgs = @(
    "com.dangbei.screencast",
    "com.dangbei.miracast"
)

function Invoke-Adb {
    param([string[]]$AdbArgs)
    if ($DryRun) {
        Write-Host "[DRY-RUN] adb -s $Serial $($AdbArgs -join ' ')"
    } else {
        & adb -s $Serial @AdbArgs
    }
}

Write-Host "==> Connecting to $Serial ..."
& adb connect $Serial | Out-Null
$state = (& adb -s $Serial get-state 2>$null).Trim()
if ($state -ne "device") {
    Write-Error "Cannot reach ADB device at $Serial. Ensure ADB is enabled in Factory Menu."
    exit 1
}

if ($Restore) {
    Write-Host "==> Restoring system packages for user 0 ..."
    foreach ($pkg in ($TargetPkgs + $ScreencastPkgs + $StockLauncher)) {
        Write-Host "  + restore $pkg"
        Invoke-Adb @("shell", "cmd", "package", "install-existing", $pkg) | Out-Null
    }
    Invoke-Adb @("shell", "settings", "put", "global", "auto_update_system", "1") | Out-Null
    Invoke-Adb @("shell", "settings", "put", "global", "ota_disable_automatic_update", "0") | Out-Null
    Invoke-Adb @("shell", "settings", "put", "system", "screen_saver_time", "300") | Out-Null
    Write-Host "==> Restore complete. Reboot recommended."
    exit 0
}

$RemoveLauncher = $false
$AltHome = ""
if (-not $KeepLauncher) {
    $homes = & adb -s $Serial shell "cmd package query-activities -a android.intent.action.MAIN -c android.intent.category.HOME --brief"
    $AltHome = ($homes | Where-Object {
        $_ -match '/' -and $_ -notmatch [regex]::Escape($StockLauncher) -and $_ -notmatch 'FallbackHome'
    } | Select-Object -First 1)
    if ($AltHome) {
        $AltHome = $AltHome.Trim()
        Write-Host "==> Detected third-party HOME launcher: $AltHome"
        $RemoveLauncher = $true
    } else {
        Write-Warning "No third-party launcher detected. Keeping stock launcher ($StockLauncher)."
    }
}

Write-Host "==> Disabling global auto-update and screensaver timeout ..."
Invoke-Adb @("shell", "settings", "put", "global", "auto_update_system", "0") | Out-Null
Invoke-Adb @("shell", "settings", "put", "global", "ota_disable_automatic_update", "1") | Out-Null
# Use "00" (not "0"): TvApiService.onCreate() resets "0" back to 300 on reboot,
# while "00" bypasses the string check and parses as Integer.parseInt("00") == 0,
# preventing com.cvte.tv.api.impl from crashing every 5 min after screensaver removal.
Invoke-Adb @("shell", "settings", "put", "system", "screen_saver_time", "00") | Out-Null

Write-Host "==> Uninstalling target packages for user 0 ..."
foreach ($pkg in $TargetPkgs) {
    Write-Host "  - $pkg"
    if ($DryRun) {
        Write-Host "[DRY-RUN] adb -s $Serial shell pm clear $pkg"
        Write-Host "[DRY-RUN] adb -s $Serial shell pm uninstall --user 0 $pkg"
    } else {
        & adb -s $Serial shell pm clear $pkg 2>$null | Out-Null
        & adb -s $Serial shell pm uninstall --user 0 $pkg
    }
}

if ($RemoveScreencast) {
    Write-Host "==> Uninstalling optional screencast packages for user 0 ..."
    foreach ($pkg in $ScreencastPkgs) {
        Write-Host "  - $pkg"
        if ($DryRun) {
            Write-Host "[DRY-RUN] adb -s $Serial shell pm clear $pkg"
            Write-Host "[DRY-RUN] adb -s $Serial shell pm uninstall --user 0 $pkg"
        } else {
            & adb -s $Serial shell pm clear $pkg 2>$null | Out-Null
            & adb -s $Serial shell pm uninstall --user 0 $pkg
        }
    }
}

if ($RemoveLauncher) {
    Write-Host "==> Setting $AltHome as default HOME and removing stock launcher ..."
    Invoke-Adb @("shell", "cmd", "package", "set-home-activity", $AltHome)
    Invoke-Adb @("shell", "pm", "uninstall", "--user", "0", $StockLauncher)
}

if (-not $DryRun) {
    Write-Host "==> Flushing PackageManager state to disk (waiting 12s) ..."
    & adb -s $Serial shell sync
    Start-Sleep -Seconds 12
    & adb -s $Serial shell sync
    Write-Host "==> Complete. Run: adb -s $Serial reboot"
} else {
    Write-Host "==> Dry-run complete (no changes applied)."
}
