#!/bin/bash
# Emulyatorni ishga tushiradi va yuklanishini kutadi: emu.sh [grafika]
export ANDROID_AVD_HOME="$HOME/.android/avd" PATH="$ANDROID_HOME/platform-tools:$PATH"
GPU=${1:-$(cat "$(dirname "$0")/gpu")}
echo "grafika: $GPU"
nohup "$ANDROID_HOME/emulator/emulator" -avd t -no-window -gpu "$GPU" -noaudio -no-boot-anim -no-snapshot -camera-back emulated -camera-front emulated > emu.log 2>&1 &
timeout 60 adb wait-for-device || { tail -40 emu.log; exit 1; }
for i in $(seq 1 70); do [ "$(timeout 10 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && break; sleep 2; done
echo "boot: $i x 2s"; adb shell getprop ro.product.cpu.abilist
[ "$i" = 70 ] && { tail -40 emu.log; exit 1; }
adb shell settings put system screen_off_timeout 1800000
adb shell cmd uimode night yes > /dev/null
adb shell cmd connectivity airplane-mode enable
exit 0
