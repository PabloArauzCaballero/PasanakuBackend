#!/usr/bin/env python3
"""Cliente de ensayo contra los servicios REALES locales (sin gateway). Login de operador con TOTP real.

    from api import token, llamar
Los secretos salen de $ENSAYO_DIR/operadores.json (fuera del repo). Ninguna salida imprime tokens ni claves.
"""
import base64, hashlib, hmac, json, os, pathlib, struct, time, urllib.request, urllib.error, uuid

SP = pathlib.Path(os.environ.get('ENSAYO_DIR', '/tmp/ensayo-ejec4'))  # secretos y logs: FUERA del repo
SP.mkdir(parents=True, exist_ok=True)
SEC = json.loads((SP / 'operadores.json').read_text())
TELEFONO = {'USR000007': '+59171000007', 'USR000008': '+59171000008', 'USR000009': '+59171000009', 'USR000091': '+59171000091'}
PUERTO = {'identidad': 8081, 'entregas': 8082, 'aportes': 8083, 'cumplimiento': 8084, 'organizador': 8085, 'grupos': 8086,
          'nucleo-financiero': 8087, 'auditoria': 8088, 'garantia': 8089}
_PASOS = SP / 'pasos.json'


def totp(semilla: str, paso: int) -> str:
    k = base64.b32decode(semilla + '=' * (-len(semilla) % 8))
    h = hmac.new(k, struct.pack('>Q', paso), hashlib.sha1).digest()
    o = h[-1] & 15
    return str((struct.unpack('>I', h[o:o + 4])[0] & 0x7fffffff) % 1_000_000).zfill(6)


def codigo(cuenta: str) -> str:
    usados = json.loads(_PASOS.read_text()) if _PASOS.exists() else {}
    while True:
        paso = int(time.time() // 30)
        if paso > usados.get(cuenta, 0):
            usados[cuenta] = paso
            _PASOS.write_text(json.dumps(usados))
            return totp(SEC['semillas'][cuenta], paso)
        time.sleep(1)


def llamar(servicio, metodo, ruta, cuerpo=None, tok=None, cabeceras=None):
    datos = None if cuerpo is None else json.dumps(cuerpo).encode()
    req = urllib.request.Request(f'http://127.0.0.1:{PUERTO[servicio]}{ruta}', data=datos, method=metodo)
    req.add_header('Content-Type', 'application/json')
    if tok:
        req.add_header('Authorization', f'Bearer {tok}')
    for k, v in (cabeceras or {}).items():
        req.add_header(k, v)
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            t = r.read().decode()
            return r.status, (json.loads(t) if t else None)
    except urllib.error.HTTPError as e:
        t = e.read().decode()
        try:
            return e.code, json.loads(t)
        except Exception:
            return e.code, t[:300]


def token(cuenta: str) -> str:
    cache = SP / f'token-{cuenta}.json'
    if cache.exists():
        c = json.loads(cache.read_text())
        if time.time() - c['t'] < 600:
            return c['v']
    v = _token(cuenta)
    cache.write_text(json.dumps({'t': time.time(), 'v': v}))
    return v


def _token(cuenta: str) -> str:
    huella = hashlib.md5(cuenta.encode()).hexdigest()
    base = {'telefonoE164': TELEFONO[cuenta], 'credencial': SEC['clave'], 'huellaDispositivo': huella, 'plataforma': 'WEB'}
    s, r = llamar('identidad', 'POST', '/sesiones', base)
    if s in (200, 201) and r.get('tokenAcceso'):
        return r['tokenAcceso']
    s, r = llamar('identidad', 'POST', '/sesiones', {**base, 'factor': {'tipo': 'TOTP', 'valor': codigo(cuenta)}})
    if s not in (200, 201):
        raise SystemExit(f'login {cuenta}: {s} {r if isinstance(r, str) else r.get("codigo")}')
    return r['tokenAcceso']


def nueva_clave() -> str:
    return str(uuid.uuid4())
