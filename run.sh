#!/bin/bash
ls -la apk; time adb install -g apk/YKChat.apk
adb shell monkey -p uz.yk.chat.beta -c android.intent.category.LAUNCHER 1 > /dev/null
sleep 25; python3 shot.py birinchi
adb shell pidof uz.yk.chat.beta; adb shell dumpsys activity activities | grep -i 'ResumedActivity' | head -3
