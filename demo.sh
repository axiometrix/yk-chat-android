# toza holat qatori: 12:00, to'liq signal va batareya
adb shell settings put global sysui_demo_allowed 1
d(){ adb shell am broadcast -a com.android.systemui.demo -e command "$@" > /dev/null; }
d enter; d clock -e hhmm 1200; d network -e wifi show -e level 4 -e fully true; d network -e airplane hide; d network -e mobile show -e datatype none -e level 4 -e fully true; d battery -e level 100 -e plugged false; d notifications -e visible false
