#!/bin/bash
# usage: shoot.sh DEVICE_ID OUTDIR NAME THEME(Day|Night) WAIT args...
DEV="$1"; OUT="$2"; NAME="$3"; THEME="$4"; WAIT="$5"; shift 5
BUNDLE=com.dailyvox.app
APP=/private/tmp/claude-501/-Users-karthikeyanng-CascadeProjects-voicetotext/bbeffa53-c5f5-40a6-bb38-bd7325733fce/scratchpad/dd-ios/Build/Products/Debug-iphonesimulator/solyn.app
xcrun simctl boot "$DEV" 2>/dev/null || true
xcrun simctl bootstatus "$DEV" -b >/dev/null
xcrun simctl terminate "$DEV" "$BUNDLE" 2>/dev/null || true
xcrun simctl uninstall "$DEV" "$BUNDLE" 2>/dev/null || true
xcrun simctl install "$DEV" "$APP"
xcrun simctl status_bar "$DEV" override --time "9:41" --batteryState charged --batteryLevel 100 --cellularMode active --cellularBars 4 --wifiBars 3 --dataNetwork wifi
if [ "$THEME" = "Night" ]; then xcrun simctl ui "$DEV" appearance dark; else xcrun simctl ui "$DEV" appearance light; fi
xcrun simctl launch "$DEV" "$BUNDLE" -ScreenshotMode -selectedTheme "$THEME" "$@" >/dev/null
sleep "$WAIT"
xcrun simctl io "$DEV" screenshot --type=png "$OUT/$NAME.png" >/dev/null 2>&1
echo "captured $NAME"
