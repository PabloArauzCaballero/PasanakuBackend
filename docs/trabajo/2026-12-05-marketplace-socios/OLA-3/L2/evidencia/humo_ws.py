"""Humo del canal en vivo POR KONG: handshake (101 + subprotocolo) y cierre 4401 con un boleto invalido."""
import base64, json, os, socket, struct, sys

host, puerto, camino = "127.0.0.1", int(sys.argv[1]), "/api/v1/conversaciones/tiempo-real"
s = socket.create_connection((host, puerto), timeout=15)
clave = base64.b64encode(os.urandom(16)).decode()
s.sendall((f"GET {camino} HTTP/1.1\r\nHost: {host}:{puerto}\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n"
           f"Sec-WebSocket-Key: {clave}\r\nSec-WebSocket-Version: 13\r\nSec-WebSocket-Protocol: aportaya.chat.v1\r\n\r\n").encode())
cabecera = b""
while b"\r\n\r\n" not in cabecera:
    cabecera += s.recv(1)
lineas = cabecera.decode().split("\r\n")
print("HANDSHAKE:", lineas[0])
for l in lineas[1:]:
    if l.lower().startswith(("upgrade", "sec-websocket-protocol", "x-request-id", "ratelimit-limit", "x-ratelimit-limit-minute")):
        print("  ", l)
if " 101 " not in lineas[0]:
    sys.exit(1)
carga = json.dumps({"tipo": "autenticar", "boleto": "A" * 43}).encode()
mascara = os.urandom(4)
marco = bytes([0x81, 0x80 | len(carga)]) + mascara + bytes(b ^ mascara[i % 4] for i, b in enumerate(carga))
s.sendall(marco)
def leer(n):
    d = b""
    while len(d) < n:
        p = s.recv(n - len(d))
        if not p:
            raise EOFError
        d += p
    return d
while True:
    b1, b2 = leer(2)
    largo = b2 & 0x7F
    if largo == 126:
        largo = struct.unpack(">H", leer(2))[0]
    elif largo == 127:
        largo = struct.unpack(">Q", leer(8))[0]
    datos = leer(largo)
    if b1 & 0x0F == 0x8:
        print("CIERRE:", struct.unpack(">H", datos[:2])[0], datos[2:].decode())
        break
    print("MARCO:", datos[:200])
