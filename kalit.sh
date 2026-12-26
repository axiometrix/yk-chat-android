# account0 uchun server kaliti (hisobsiz), so'ng to'qima hisob
adb shell cmd connectivity airplane-mode disable
for i in $(seq 1 25); do sleep 1; adb logcat -d | grep -q 'account0 dc2 handshake: completed.*type = 0' && adb logcat -d | grep -q 'account0 dc2 handshake: completed.*type = 1' && break; done; echo "kutildi $i"
sleep 2; adb shell cmd connectivity airplane-mode enable; sleep 1
