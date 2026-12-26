#!/bin/bash
# YK Chat: emulyatorni tayyorlaydi (KVM bilan, 1080x2400, 440 dpi)
API=${API:-34}
export ANDROID_AVD_HOME="$HOME/.android/avd" PATH="$ANDROID_HOME/platform-tools:$PATH"
mkdir -p "$ANDROID_AVD_HOME"
echo "$ANDROID_HOME/platform-tools" >> "$GITHUB_PATH"
echo 'KERNEL=="kvm", GROUP="kvm", MODE="0666", OPTIONS+="static_node=kvm"' | sudo tee /etc/udev/rules.d/99-kvm4all.rules > /dev/null
sudo udevadm control --reload-rules; sudo udevadm trigger --name-match=kvm; ls -l /dev/kvm
SDKM=$(ls -d "$ANDROID_HOME"/cmdline-tools/*/bin/sdkmanager | tail -1); BIN=$(dirname "$SDKM")
yes 2>/dev/null | "$SDKM" --licenses > /dev/null
time "$SDKM" "platform-tools" "emulator" "system-images;android-$API;google_apis;x86_64" > /dev/null
echo no | "$BIN/avdmanager" create avd -n t -k "system-images;android-$API;google_apis;x86_64" --force > /dev/null
cat >> "$ANDROID_AVD_HOME/t.avd/config.ini" <<C
hw.lcd.width=1080
hw.lcd.height=2400
hw.lcd.density=440
hw.ramSize=6144
hw.cpu.ncore=4
hw.keyboard=no
hw.mainKeys=no
disk.dataPartition.size=6G
C
nohup "$ANDROID_HOME/emulator/emulator" -avd t -no-window -gpu swiftshader_indirect -noaudio -no-boot-anim -no-snapshot -camera-back none -camera-front none > emu.log 2>&1 &
timeout 90 adb wait-for-device || { tail -40 emu.log; exit 1; }
for i in $(seq 1 100); do [ "$(timeout 10 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && break; sleep 2; done
echo "boot: $i x 2s"; adb shell getprop ro.product.cpu.abilist; adb shell getprop ro.build.version.sdk
[ "$i" = 100 ] && { tail -40 emu.log; exit 1; }
adb shell settings put system screen_off_timeout 1800000
adb shell cmd uimode night yes > /dev/null
pip install -q pillow 2>/dev/null || pip install -q --break-system-packages pillow
