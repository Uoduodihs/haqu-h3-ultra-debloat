#!/usr/bin/env bash
# Haqu H3 Ultra (Dangbei OS / CVTE MT9660) Debloat & OTA Lockdown Script
# Platforms: Linux, macOS, Windows (Git Bash / WSL)
# Mechanism: `pm uninstall --user 0` (persists across reboot; reversible via `--restore`).

set -euo pipefail

usage() {
  cat << 'EOF'
Usage:
  ./debloat.sh <PROJECTOR_IP> [OPTIONS]

Options:
  --dry-run            Print planned commands without modifying the device
  --keep-launcher      Keep stock launcher (com.dangbei.leard.leradlauncher)
  --remove-screencast  Also remove preinstalled casting apps (saves ~208 MB boot RSS)
  --restore            Re-install all listed system packages for user 0
  -h, --help           Show this help message

Examples:
  ./debloat.sh 192.168.1.100 --dry-run
  ./debloat.sh 192.168.1.100
  ./debloat.sh 192.168.1.100 --remove-screencast
  ./scripts/debloat.sh 192.168.1.100 --restore
EOF
}

if [[ $# -lt 1 ]] || [[ "$1" == "-h" ]] || [[ "$1" == "--help" ]]; then
  usage
  exit 0
fi

TARGET_IP="$1"
shift

DRY_RUN=0
KEEP_LAUNCHER=0
REMOVE_SCREENCAST=0
RESTORE=0

while [[ $# -gt 0 ]]; do
  case "$1" in
    --dry-run) DRY_RUN=1 ;;
    --keep-launcher) KEEP_LAUNCHER=1 ;;
    --remove-screencast) REMOVE_SCREENCAST=1 ;;
    --restore) RESTORE=1 ;;
    -h|--help) usage; exit 0 ;;
    *) echo "Unknown option: $1" >&2; usage; exit 1 ;;
  esac
  shift
done

if ! command -v adb >/dev/null 2>&1; then
  echo "ERROR: adb not found in PATH. Install Android Platform Tools first." >&2
  exit 1
fi

SERIAL="${TARGET_IP}:5555"

# Non-essential system packages (optical/hardware HAL packages are untouched)
TARGET_PKGS=(
  "com.zhixin.smarthw"                # Accessory mic service with bundled com.spctv PCDN module
  "com.dangbei.lerad.etna.haqu"       # System/launcher silent OTA updater
  "com.android.dynsystem"             # Dynamic System Updates installer
  "com.dangbei.lerad.rocky"           # Voice / recommendation service
  "com.dangbei.lerad.videoposter"     # Preinstalled player (bundles libjlibtorrent & umeng)
  "com.dangbei.dbmusic.dbos.tab"      # Preinstalled music client
  "com.gitvvideo.dangbei"             # Preinstalled GITV client
  "com.dangbei.lerad.screensaver"     # Networked screensaver
  "com.dangbei.lerad.leradwatcher"    # Feedback & log collector
  "com.dangbei.zhushou.os"            # Background steward service
  "com.dangbei.hqguide"               # First-boot setup wizard
  "com.cvte.salesservice"             # Retail demo service
)

STOCK_LAUNCHER="com.dangbei.leard.leradlauncher"

SCREENCAST_PKGS=(
  "com.dangbei.screencast"            # Preinstalled casting app (~208 MB boot RSS)
  "com.dangbei.miracast"              # Companion Miracast receiver plugin
)

run_adb() {
  if [[ "$DRY_RUN" -eq 1 ]]; then
    echo "[DRY-RUN] adb -s $SERIAL $*"
  else
    adb -s "$SERIAL" "$@"
  fi
}

echo "==> Connecting to $SERIAL ..."
adb connect "$SERIAL" >/dev/null
adb -s "$SERIAL" get-state | grep -q "^device$" || {
  echo "ERROR: Cannot reach ADB device at $SERIAL. Ensure ADB is enabled in Factory Menu." >&2
  exit 1
}

if [[ "$RESTORE" -eq 1 ]]; then
  echo "==> Restoring system packages for user 0 ..."
  for pkg in "${TARGET_PKGS[@]}" "${SCREENCAST_PKGS[@]}" "$STOCK_LAUNCHER"; do
    echo "  + restore $pkg"
    run_adb shell cmd package install-existing "$pkg" || true
  done
  run_adb shell settings put global auto_update_system 1 || true
  run_adb shell settings put global ota_disable_automatic_update 0 || true
  run_adb shell settings put system screen_saver_time 300 || true
  echo "==> Restore complete. Reboot recommended."
  exit 0
fi

# Verify a third-party HOME activity exists before removing stock launcher
REMOVE_LAUNCHER=0
if [[ "$KEEP_LAUNCHER" -eq 0 ]]; then
  ALT_HOME=$(adb -s "$SERIAL" shell "cmd package query-activities -a android.intent.action.MAIN -c android.intent.category.HOME --brief" \
    | grep -E '/' | grep -v "$STOCK_LAUNCHER" | grep -v "FallbackHome" | head -n 1 | tr -d '\r' || true)
  if [[ -n "$ALT_HOME" ]]; then
    echo "==> Detected third-party HOME launcher: $ALT_HOME"
    REMOVE_LAUNCHER=1
  else
    echo "WARN: No third-party launcher detected."
    echo "WARN: Keeping stock launcher ($STOCK_LAUNCHER) to avoid an empty Home state."
  fi
fi

echo "==> Disabling global auto-update and screensaver timeout ..."
run_adb shell settings put global auto_update_system 0
run_adb shell settings put global ota_disable_automatic_update 1
# Use "00" (not "0"): TvApiService.onCreate() resets "0" back to 300 on reboot,
# while "00" bypasses the string check and parses as Integer.parseInt("00") == 0,
# preventing com.cvte.tv.api.impl from crashing every 5 min after screensaver removal.
run_adb shell settings put system screen_saver_time 00

echo "==> Uninstalling target packages for user 0 ..."
for pkg in "${TARGET_PKGS[@]}"; do
  echo "  - $pkg"
  run_adb shell pm clear "$pkg" >/dev/null 2>&1 || true
  run_adb shell pm uninstall --user 0 "$pkg" || true
done

if [[ "$REMOVE_SCREENCAST" -eq 1 ]]; then
  echo "==> Uninstalling optional screencast packages for user 0 ..."
  for pkg in "${SCREENCAST_PKGS[@]}"; do
    echo "  - $pkg"
    run_adb shell pm clear "$pkg" >/dev/null 2>&1 || true
    run_adb shell pm uninstall --user 0 "$pkg" || true
  done
fi

if [[ "$REMOVE_LAUNCHER" -eq 1 ]]; then
  echo "==> Setting $ALT_HOME as default HOME and removing stock launcher ..."
  run_adb shell cmd package set-home-activity "$ALT_HOME" || true
  run_adb shell pm uninstall --user 0 "$STOCK_LAUNCHER" || true
fi

if [[ "$DRY_RUN" -eq 0 ]]; then
  echo "==> Flushing PackageManager state to disk (waiting 12s) ..."
  adb -s "$SERIAL" shell sync
  sleep 12
  adb -s "$SERIAL" shell sync
  echo "==> Complete. Run: adb -s $SERIAL reboot"
else
  echo "==> Dry-run complete (no changes applied)."
fi
