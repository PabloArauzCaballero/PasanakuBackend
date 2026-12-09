"""Ayudas del ensayo dec3: TOTP (RFC 6238) con las semillas sintéticas de /tmp/ensayo/operadores.json (fuera del repo)."""
import base64, hashlib, hmac, json, os, struct, time

_OP = json.load(open(os.path.join(os.environ.get("ENSAYO_DIR", "/tmp/ensayo"), "operadores.json")))
os.environ["CLAVE_DEV"] = _OP["clave"]  # la clave de los operadores sintéticos es la de todas las cuentas de prueba


def totp(cuenta="USR000008"):
    clave = base64.b32decode(_OP["semillas"][cuenta] + "=" * (-len(_OP["semillas"][cuenta]) % 8))
    n = struct.pack(">Q", int(time.time()) // 30)
    h = hmac.new(clave, n, hashlib.sha1).digest()
    o = h[-1] & 15
    return f"{(struct.unpack('>I', h[o:o+4])[0] & 0x7fffffff) % 10**6:06d}"
