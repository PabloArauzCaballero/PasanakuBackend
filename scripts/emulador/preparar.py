#!/usr/bin/env python3
"""Datos SINTÉTICOS para las pruebas en emulador, contra la pila local (nunca contra un entorno compartido).

    preparar.py datos <carpeta>   # cuentas de dev, autenticador, QR de cobro y (si se puede) QR de invitación
    preparar.py saldo <carpeta>   # saldo de quien paga, para contar los débitos

`<carpeta>` vive fuera del repo: ahí quedan la contraseña, la semilla y las sesiones. Nunca se imprimen.
"""
import base64, datetime, hashlib, hmac, json, os, pathlib, secrets, struct, subprocess, sys, time, urllib.error, urllib.request, uuid

RAIZ = pathlib.Path(__file__).resolve().parents[2]
BASE = "http://127.0.0.1/api/v1"
QUIEN_PAGA, QUIEN_COBRA = "+59171000002", "+59171000003"


def http(metodo, ruta, token=None, cuerpo=None, idem=False):
    h = {"Accept": "application/json", "X-Request-Id": str(uuid.uuid4())}
    if token:
        h["Authorization"] = f"Bearer {token}"
    if idem:
        h["Idempotency-Key"] = str(uuid.uuid4())
    datos = None
    if cuerpo is not None:
        datos, h["Content-Type"] = json.dumps(cuerpo).encode(), "application/json"
    for _ in range(5):
        try:
            with urllib.request.urlopen(urllib.request.Request(BASE + ruta, datos, h, method=metodo), timeout=40) as r:
                crudo = r.read()
                return r.status, json.loads(crudo) if crudo else {}
        except urllib.error.HTTPError as e:
            if e.code == 429:  # contrato del limitador del borde
                time.sleep(float(e.headers.get("Retry-After") or 1))
                continue
            crudo = e.read()
            try:
                return e.code, json.loads(crudo)
            except ValueError:
                return e.code, {"texto": crudo[:200].decode(errors="replace")}
    return 429, {}


def exigir(paso, respuesta):
    estado, cuerpo = respuesta
    if estado >= 300:
        sys.exit(f"PREPARAR|FALLA|{paso}: HTTP {estado} {cuerpo.get('codigo', '')} {cuerpo.get('mensaje', '')}")
    print(f"PREPARAR|OK|{paso}: HTTP {estado}")
    return cuerpo


def totp(semilla):
    k = base64.b32decode(semilla + "=" * (-len(semilla) % 8))
    d = hmac.new(k, struct.pack(">Q", int(time.time()) // 30), hashlib.sha1).digest()
    o = d[-1] & 15
    return "%06d" % ((struct.unpack(">I", d[o:o + 4])[0] & 0x7FFFFFFF) % 1_000_000)


def ingresar(tel, clave, huella):
    cuerpo = {"telefonoE164": tel, "credencial": clave, "huellaDispositivo": huella, "plataforma": "IOS"}
    return exigir("ingreso de cuenta sintética", http("POST", "/sesiones", cuerpo=cuerpo))["tokenAcceso"]


def cuenta_de(token):
    return exigir("billetera propia", http("GET", "/billetera/cuentas/propia?moneda=BOB", token))["cuentaId"]


def png(texto, destino):
    import qrcode

    q = qrcode.QRCode(border=4, box_size=16, error_correction=qrcode.constants.ERROR_CORRECT_M)
    q.add_data(texto)
    q.make_image().get_image().convert("RGB").resize((1024, 1024)).save(destino)


def invitar(tok_organiza, carpeta):
    """Best-effort: si falla, el recorrido de la vista previa queda sin QR y se dice por qué."""
    inicio = (datetime.date.today() + datetime.timedelta(days=7)).isoformat()
    grupo = {"nombre": "Pasanaku de prueba emulador", "montoAporte": {"monto": "100.00", "moneda": "BOB"},
             "periodicidad": "SEMANAL", "cupos": 4, "diaCobro": 5, "fechaDeInicio": inicio}
    estado, g = http("POST", "/grupos", tok_organiza, grupo, idem=True)
    if estado >= 300:
        print(f"PREPARAR|AVISO|crear grupo: HTTP {estado} {g.get('codigo')} {g.get('mensaje')}")
        return
    gid = g.get("grupoId") or g.get("id")
    cuerpo = {"telefonoInvitado": QUIEN_PAGA, "canal": "ENLACE"}
    estado, i = http("POST", f"/grupos/{gid}/invitaciones", tok_organiza, cuerpo, idem=True)
    enlace = i.get("enlace") or ""
    if estado >= 300 or not enlace:
        print(f"PREPARAR|AVISO|invitar: HTTP {estado} {i.get('codigo')} {i.get('mensaje')}")
        return
    print(f"PREPARAR|OK|invitación emitida, enlace de esquema «{enlace.split(':')[0]}»")
    if not enlace.startswith("aportaya:"):
        enlace = "aportaya://unirse/" + enlace.rstrip("/").split("/")[-1]
    png(enlace, carpeta / "qr-invitacion.png")


def datos(carpeta):
    clave, huella = "Dev-" + secrets.token_urlsafe(12), secrets.token_hex(16)
    subprocess.run([sys.executable, str(RAIZ / "scripts/clave_dev.py"), "--huella", huella],
                   env={**os.environ, "CLAVE_DEV": clave}, check=True)
    tok = ingresar(QUIEN_PAGA, clave, huella)
    alta = exigir("enrolar autenticador", http("POST", "/sesion/factores/totp", tok))
    exigir("confirmar autenticador", http("POST", f"/sesion/factores/totp/{alta['factorId']}/confirmacion", tok,
                                          {"codigo": totp(alta["semilla"])}))
    mia = cuenta_de(tok)
    saldo = exigir("saldo de quien paga", http("GET", f"/billetera/{mia}/saldo", tok))
    print(f"PREPARAR|SALDO-ANTES|{json.dumps(saldo)}")
    tok_cobra = ingresar(QUIEN_COBRA, clave, huella)
    qr = exigir("QR de cobro dinámico de Bs 10", http("POST", "/billetera/qr", tok_cobra, {
        "cuentaBilleteraId": cuenta_de(tok_cobra), "modalidad": "DINAMICO",
        "monto": {"monto": "10.00", "moneda": "BOB"}, "concepto": "Compra de prueba"}, idem=True))
    png(qr["contenido"], carpeta / "qr-cobro.png")
    invitar(tok_cobra, carpeta)
    (carpeta / "cuenta").write_text(f"{QUIEN_PAGA[4:]}\n{clave}\n{alta['semilla']}\n")
    (carpeta / "sesion.json").write_text(json.dumps({"clave": clave, "huella": huella, "cuenta": mia}))
    for f in ("cuenta", "sesion.json"):
        (carpeta / f).chmod(0o600)


def saldo(carpeta):
    s = json.loads((carpeta / "sesion.json").read_text())
    tok = ingresar(QUIEN_PAGA, s["clave"], s["huella"])
    print(f"PREPARAR|SALDO|{json.dumps(exigir('saldo', http('GET', '/billetera/' + s['cuenta'] + '/saldo', tok)))}")


if __name__ == "__main__":
    destino = pathlib.Path(sys.argv[2])
    destino.mkdir(parents=True, exist_ok=True)
    {"datos": datos, "saldo": saldo}[sys.argv[1]](destino)
