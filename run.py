# run.py Sinf [argument]: S.dex dagi sinfni ilova ichida ishga tushiradi
import socket, struct, subprocess, sys
subprocess.run(['adb', 'forward', 'tcp:8123', 'tcp:8123'], capture_output=True)
cls = sys.argv[1]; arg = sys.argv[2] if len(sys.argv) > 2 else ''; dex = open('S.dex', 'rb').read()
s = socket.create_connection(('127.0.0.1', 8123), 5); s.settimeout(120)
u = lambda t: struct.pack('>H', len(t.encode())) + t.encode()
s.sendall(u(cls) + u(arg) + struct.pack('>I', len(dex)) + dex)
b = b''
while True:
    d = s.recv(65536)
    if not d: break
    b += d
print(b.decode('utf-8', 'replace'))
