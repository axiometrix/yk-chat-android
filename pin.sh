P="python3 run.py"
k(){ for x in $1; do case $x in 1) adb shell input tap 282 1530;; 2) adb shell input tap 539 1530;; 3) adb shell input tap 798 1530;; esac; done; }
s(){ python3 ../shot.py $1 400; }
