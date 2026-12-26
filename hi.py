# To'liq o'lchamli rasm: hi.py nom
import os, subprocess, sys, io
from PIL import Image
im = Image.open(io.BytesIO(subprocess.run(['adb', 'exec-out', 'screencap', '-p'], capture_output=True).stdout)).convert('RGB')
im.save(os.path.join(os.environ['OUT'], sys.argv[1] + '.png')); print('rasm', sys.argv[1], im.size)
