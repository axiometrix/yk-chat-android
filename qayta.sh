adb shell am force-stop uz.yk.chat.beta
adb shell am instrument uz.yk.ekran/.T; sleep 1
adb shell am start -n uz.yk.chat.beta/org.telegram.ui.LaunchActivity > /dev/null; sleep 4
