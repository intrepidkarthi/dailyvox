#!/bin/bash
# shoot.sh DEVICE OUTDIR NAME Day|Night WAIT args...   (fresh install each shot)
DEV="$1"; OUT="$2"; NAME="$3"; THEME="$4"; WAIT="$5"; shift 5
B=com.dailyvox.app; APP=/private/tmp/claude-501/-Users-karthikeyanng-CascadeProjects-voicetotext/e9bdd006-5e1d-49bc-bcdd-6fe246ac6fa8/scratchpad/dd-seal/Build/Products/Debug-iphonesimulator/solyn.app
xcrun simctl bootstatus "$DEV" -b >/dev/null
xcrun simctl terminate "$DEV" $B 2>/dev/null; xcrun simctl uninstall "$DEV" $B 2>/dev/null
xcrun simctl install "$DEV" "$APP"
xcrun simctl status_bar "$DEV" override --time "9:41" --batteryState charged --batteryLevel 100 --cellularMode active --cellularBars 4 --wifiBars 3 --dataNetwork wifi
if [ "$THEME" = Night ]; then xcrun simctl ui "$DEV" appearance dark; else xcrun simctl ui "$DEV" appearance light; fi
xcrun simctl launch "$DEV" $B -ScreenshotMode -selectedTheme "$THEME" "$@" >/dev/null
perl -e "select(undef,undef,undef,$WAIT)"
xcrun simctl io "$DEV" screenshot --type=png "$OUT/$NAME.png" >/dev/null 2>&1; echo "$NAME"
