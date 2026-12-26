# sinov uchun: ilova va server.apk ni bir martalik kalit bilan qayta imzolab o'rnatadi (shaxsiy kalit bilan imzolangan yig'ma uchun)
BT=$(ls -d $ANDROID_HOME/build-tools/* | sort -V | tail -1)
[ -f ../bir.jks ] || keytool -genkeypair -keystore ../bir.jks -storepass sinov12 -keypass sinov12 -alias a -keyalg RSA -validity 30 -dname CN=sinov 2>/dev/null
for f in "$APK:app" "server.apk:server"; do $BT/apksigner sign --ks ../bir.jks --ks-pass pass:sinov12 --min-sdk-version 28 --out ../${f##*:}-s.apk "${f%%:*}"; done
adb uninstall uz.yk.ekran >/dev/null 2>&1; [ "$1" = yangi ] && adb uninstall uz.yk.chat.beta >/dev/null 2>&1
adb install -r ../app-s.apk 2>&1 | tail -1; adb install -r ../server-s.apk 2>&1 | tail -1
