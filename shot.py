# Ekranni rasmga olib, kichraytirib saqlaydi: shot.py nom [eni] [x1,y1,x2,y2]
import io, os, subprocess, sys
from PIL import Image
name = sys.argv[1]; width = int(sys.argv[2]) if len(sys.argv) > 2 else 540; box = [int(x) for x in sys.argv[3].split(',')] if len(sys.argv) > 3 else None
im = Image.open(io.BytesIO(subprocess.run(['adb', 'exec-out', 'screencap', '-p'], capture_output=True).stdout)).convert('RGB')
if box: im = im.crop(box)
if im.width > width: im = im.resize((width, im.height * width // im.width), Image.LANCZOS)
im.save(os.path.join(os.environ['OUT'], name + '.jpg'), quality=88)
print('rasm', name, im.size)
