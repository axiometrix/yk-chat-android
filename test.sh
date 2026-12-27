#!/bin/bash
P=uz.yk.chat.beta; BT=$ANDROID_HOME/build-tools/36.0.0; C=TMessagesProj/config
[ -d "$BT" ] || yes 2>/dev/null | $(ls -d "$ANDROID_HOME"/cmdline-tools/*/bin/sdkmanager | tail -1) "build-tools;36.0.0" > /dev/null
curl -sL -o a.apk https://github.com/$GITHUB_REPOSITORY/releases/download/b37/YKChat.apk
# without native code it installs on an x86 phone
zip -q -d a.apk 'lib/*'; "$BT/zipalign" -f 4 a.apk base.apk
sed -n 's/^RELEASE_STORE_PASSWORD=//p' gradle.properties | tr -d '\r\n' > oldpass
old() { "$BT/apksigner" sign --ks $C/release.keystore --ks-pass file:oldpass --v4-signing-enabled false --in base.apk --out "$1"; }
rot() { # name -> key and APK
  keytool -genkeypair -storetype PKCS12 -keystore $1.p12 -storepass sinov123 -alias yk -keyalg RSA -keysize 4096 -validity 36500 -dname "CN=$1" 2>/dev/null
  "$BT/apksigner" rotate --out $1.bin --old-signer --ks $C/release.keystore --ks-pass file:oldpass --new-signer --ks $1.p12 --ks-pass pass:sinov123
  YK_LINEAGE=$1.bin YK_SIGNING_KEY="sinov123.$(base64 -w0 $1.p12)" .github/scripts/sign-apk.sh base.apk $1.apk
}
old eski.apk; rot yangi; rot begona
bad=0
t() { # expected, title, apk
  r=$(adb install -r "$3" 2>&1 | grep -E 'Success|Failure' | head -1 | cut -c1-90)
  case "$r" in Success*) g=ok;; *) g=no;; esac
  [ $g = "$1" ] && m=PASS || { m=FAIL; bad=1; }
  echo "$m | $2 | $r"
}
echo "Android API $(adb shell getprop ro.build.version.sdk)"
first() { adb shell dumpsys package $P | grep -m1 firstInstallTime; }
t ok "eski kalit, toza telefon" eski.apk; f1=$(first); sleep 2
t ok "eski ustiga yangi kalit" yangi.apk; f2=$(first)
[ -n "$f1" ] && [ "$f1" = "$f2" ] && echo "PASS | oʻsha oʻrnatish, maʼlumot joyida" || { echo "FAIL | $f1 / $f2"; bad=1; }
t no "yangi ustiga ochiq kalitli soxta" eski.apk
t no "yangi ustiga begona kalit" begona.apk
t ok "yangi ustiga yangi" yangi.apk
adb uninstall $P
t ok "yangi kalit, toza telefon" yangi.apk
t no "toza yangi ustiga ochiq kalitli soxta" eski.apk
exit $bad
