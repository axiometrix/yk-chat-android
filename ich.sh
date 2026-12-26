# ich.sh nom "buyruqlar" [eni] [kesim]: chatni ochadi, rasmga oladi, yopadi
python3 run.py Do "$2" | grep -v '^$'; python3 ../shot.py "$1" ${3:-540} ${4:+$4}; python3 run.py Do back > /dev/null
