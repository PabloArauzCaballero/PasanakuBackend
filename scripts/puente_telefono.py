#!/usr/bin/env python3
"""Puente local en memoria para `scripts/verificar_en_telefono.sh` (dec11 lote15).

Sirve a la app, en el teléfono, la cuenta SINTÉTICA de TEST y el TOTP (nunca los escribe en disco ni los imprime)
y toma capturas del dispositivo a una carpeta FUERA del repo (regla 40).

    puente_telefono.py <android|ios> <device-id> <carpeta-de-capturas> <host-de-escucha>

Las credenciales llegan por stdin (3 líneas: teléfono, clave, semilla TOTP) para que no pasen por argumentos ni entorno.
"""
import base64, hashlib, hmac, http.server, json, os, re, struct, subprocess, sys, time

plataforma, dispositivo, capturas, escucha = sys.argv[1:5]
os.makedirs(capturas, exist_ok=True)
tel, cla, sem = (sys.stdin.readline().strip() for _ in range(3))
clave_totp = base64.b32decode(sem + "=" * ((8 - len(sem) % 8) % 8)) if sem else b""


def totp() -> str:
    d = hmac.new(clave_totp, struct.pack(">Q", int(time.time()) // 30), hashlib.sha1).digest()
    o = d[-1] & 15
    return "%06d" % ((struct.unpack(">I", d[o:o + 4])[0] & 0x7FFFFFFF) % 1000000)


def capturar(nombre: str) -> bool:
    destino = os.path.join(capturas, nombre + ".png")
    if plataforma == "android":
        with open(destino, "wb") as f:
            return subprocess.run(["adb", "-s", dispositivo, "exec-out", "screencap", "-p"], stdout=f).returncode == 0
    # Teléfono por USB, o simulador de la Mac (D38) si el id es de un simulador.
    for orden in (["idevicescreenshot", "-u", dispositivo, destino], ["xcrun", "simctl", "io", dispositivo, "screenshot", destino]):
        try:
            if subprocess.run(orden, capture_output=True).returncode == 0:
                return True
        except FileNotFoundError:
            pass
    return False


class P(http.server.BaseHTTPRequestHandler):
    def log_message(self, *a):  # sin log de acceso: las rutas no llevan datos, pero tampoco hace falta
        pass

    def do_GET(self):
        m = re.fullmatch(r"/foto/([a-z0-9-]+)", self.path)
        cuerpo = b"ok"
        if self.path == "/cuenta":
            cuerpo = json.dumps({"telefono": tel, "clave": cla}).encode()
        elif self.path == "/totp":
            cuerpo = totp().encode()
        elif self.path == "/dato":
            # Dato sintético que la prueba no conoce al compilarse (p. ej. el código de un grupo de la pila local).
            cuerpo = os.environ.get("PUENTE_DATO", "").encode()
        elif self.path == "/manos":
            # Respuesta a un paso manual que deja quien opera (`echo listo > <capturas>/.manos`): se consume una vez.
            archivo = os.path.join(capturas, ".manos")
            cuerpo = b""
            if os.path.exists(archivo):
                with open(archivo, "rb") as f:
                    cuerpo = f.read().strip()
                os.remove(archivo)
        elif m:
            cuerpo = b"ok" if capturar(m[1]) else b"sin-captura"
        self.send_response(200)
        self.end_headers()
        self.wfile.write(cuerpo)


http.server.HTTPServer((escucha, 5099), P).serve_forever()
