r(){ python3 hi.py $1; }
adb shell input tap 540 600; sleep 4
adb shell 'input motionevent DOWN 1000 2245; sleep 1.5; input motionevent MOVE 1000 2150; input motionevent MOVE 1000 1900; input motionevent MOVE 1000 1600; input motionevent UP 1000 1600'; sleep 1.5; adb shell input tap 540 2245; sleep 5; r d1
for i in 1 2; do adb shell 'input motionevent DOWN 1000 2245; sleep 2; input motionevent UP 1000 2245'; sleep 5; done
adb shell 'input motionevent DOWN 1000 2245; sleep 1.5; input motionevent MOVE 1000 2150; input motionevent MOVE 1000 1900; input motionevent MOVE 1000 1600; input motionevent UP 1000 1600'; sleep 10; r d2; adb shell input tap 1000 2245; sleep 6; r d3
adb logcat -d -b crash | grep -c FATAL
