# toza ochilish, ro'yxat, chat, past batareya
o(){ adb shell am force-stop uz.yk.chat.beta; adb shell am start -n uz.yk.chat.beta/org.telegram.ui.LaunchActivity > /dev/null; sleep 7; adb shell input swipe 500 1500 500 1330 600; sleep 1; }
adb shell dumpsys battery reset; o; python3 hi.py a_royxat; adb shell input tap 500 1000; sleep 3; python3 hi.py b_chat; adb shell input keyevent 4; adb shell input keyevent 4; sleep 1
adb shell dumpsys battery unplug; adb shell dumpsys battery set level 8; o; python3 hi.py c_past; adb shell dumpsys battery set level 60; sleep 3; python3 hi.py d_60; adb shell dumpsys battery reset
adb logcat -d -b crash | grep -v '^---' | tail -4
