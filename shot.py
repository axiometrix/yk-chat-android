# Rasmni kichraytirib, jurnalga yozadi (artefaktlarni tashqaridan olib bo'lmaydi)
import base64, io, subprocess, sys
from PIL import Image
name = sys.argv[1]; width = int(sys.argv[2]) if len(sys.argv) > 2 else 540; box = [int(x) for x in sys.argv[3].split(',')] if len(sys.argv) > 3 else None
raw = subprocess.run(['adb', 'exec-out', 'screencap', '-p'], capture_output=True).stdout
im = Image.open(io.BytesIO(raw)).convert('RGB')
if box: im = im.crop(box)
if im.width > width: im = im.resize((width, im.height * width // im.width), Image.LANCZOS)
b = io.BytesIO(); im.save(b, 'JPEG', quality=80)
s = base64.b64encode(b.getvalue()).decode()
print('@@IMG', name, im.size, len(s))
for i in range(0, len(s), 4000): print('@@' + s[i:i + 4000])
print('@@END', name)
