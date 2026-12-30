#!/usr/bin/env python3
"""Recorrido de PUNTA A PUNTA del ciclo central del MVP, por API, contra el stack local REAL.

    bash despliegue/ensayos/ciclo_central_stack.sh          # una vez: stack real arriba
    python3 scripts/ciclo_central_recorrido.py              # el recorrido completo
    python3 scripts/ciclo_central_recorrido.py --hasta 3    # hasta el paso 3

Habla SIEMPRE con la entrada publica (NGINX -> gateway -> servicio), con las rutas del OpenAPI
de cada servicio. Cada paso ejercita su camino valido, un caso invalido (rechazo esperado) y, en
el aporte, la prueba de duplicado. Lo que el guion lee de la base es SOLO lectura, para comprobar
(asientos del mayor, estados) o para hacer de doble de un canal que en perfil `local` no sale del
servicio (el buzon de correo: el OTP del alta se guarda solo como HMAC con la pimienta LOCAL).

Lo unico que el guion ESCRIBE fuera de la API son las precondiciones de prueba, igual que los
guiones que ya existen (clave_dev.py, aprovisionar_cuentas_servicio_test.sh, sembrar_usuarios.sh):
  * la contrasena de desarrollo y un dispositivo confiable para las cuentas sembradas (clave_dev.py);
  * cuatro OPERADORES sinteticos (codigo OPCICLO*, telefonos +5910000910x, no asignables) con TOTP
    real, porque los TOTP sembrados de los operadores de dev son marcadores `enc:v1:demo-` que no se
    pueden descifrar y ningun operador sembrado puede iniciar sesion.
Los secretos quedan FUERA del repo ($CICLO_SECRETOS, por omision /tmp/ciclo_central/secretos, 600).

Evidencia: docs/trabajo/2026-12-01-ejec5-punta-a-punta/evidencia/recorrido-<marca>.txt, con los
datos personales enmascarados (telefono, nombre, correo, documento, cuenta, tokens).
Solo dev: aborta si la base no esta marcada `app.entorno = 'dev'`.
"""

from __future__ import annotations

import argparse
import base64
import datetime as dt
import hashlib
import hmac
import json
import os
import pathlib
import secrets
import struct
import subprocess
import sys
import time
import urllib.error
import urllib.request
import uuid
import zlib
from decimal import Decimal

RAIZ = pathlib.Path(__file__).resolve().parent.parent
EVID = RAIZ / "docs/trabajo/2026-12-01-ejec5-punta-a-punta/evidencia"
SECRETOS = pathlib.Path(os.environ.get("CICLO_SECRETOS", "/tmp/ciclo_central/secretos"))
PYLIB = pathlib.Path(os.environ.get("CICLO_PYLIB", "/tmp/ciclo_central/pylib"))
BASE_URL = os.environ.get("CICLO_URL", "http://127.0.0.1") + "/api/v1"
PG = ["docker", "exec", "-i", "aportaya-postgres", "psql", "-U", "pasanaku", "-d", "pasanaku", "-X", "-q", "-tA", "-v", "ON_ERROR_STOP=1"]
PIMIENTA_LOCAL = "pimienta-local-no-es-la-de-produccion"   # la del compose local (servicios.yml), no un secreto real

# Operadores sinteticos: codigo publico (<=12), telefono NO asignable (+5910...), rol.
OPERADORES = {
    "cumplimiento": ("OPCICLOCUM", "+59100009101", "OFICIAL_CUMPLIMIENTO"),
    "admin": ("OPCICLOADM", "+59100009102", "ADMIN_PLATAFORMA"),
    "riesgos": ("OPCICLORIE", "+59100009103", "RESPONSABLE_RIESGOS"),
    "tesoreria": ("OPCICLOTES", "+59100009104", "TESORERIA"),
    "riesgos2": ("OPCICLORI2", "+59100009105", "RESPONSABLE_RIESGOS"),   # segunda persona para el reverso (cuatro ojos)
    "admin2": ("OPCICLOAD2", "+59100009106", "ADMIN_PLATAFORMA"),        # segunda persona para aprobar un parametro (cuatro ojos, R-TAR-14)
}
CLAVES_SENSIBLES = ("evidencia", "semilla", "urioptauth", "uriotpauth", "telefono", "correo", "nombre", "apellido", "documento", "numerocuenta", "numero", "titular",
                    "token", "contrasena", "credencial", "huella", "valor", "codigo_otp", "otp", "cobroqr", "contenido", "destino")


# ---------------------------------------------------------------------------------------- evidencia --
class Bitacora:
    def __init__(self, ruta: pathlib.Path):
        self.ruta = ruta
        self.f = ruta.open("w", encoding="utf-8")
        self.resultados: list[tuple[str, str, str]] = []
        self.firmas: dict[str, str] = {}

    def linea(self, texto: str = "") -> None:
        print(texto)
        self.f.write(texto + "\n")
        self.f.flush()

    def veredicto(self, paso: str, estado: str, detalle: str, firma: str | None = None) -> None:
        """`firma`: lo que identifica EXACTAMENTE el resultado (ruta, HTTP, codigo, sub-resultados), sin ids. Es lo que se compara
        con ESPERADOS: un fallo conocido solo pasa si falla igual."""
        self.resultados.append((paso, estado, detalle))
        if firma is not None:
            self.firmas[paso] = firma
            self.linea(f"    firma: {firma}")
        self.linea(f"==> {paso}: {estado} — {detalle}")


def enmascarar(obj, clave_padre: str = ""):
    if isinstance(obj, dict):
        return {k: enmascarar(v, k) for k, v in obj.items()}
    if isinstance(obj, list):
        return [enmascarar(v, clave_padre) for v in obj]
    k = clave_padre.lower()
    if k == "codigo" and isinstance(obj, str) and "." in obj and len(obj) > 40:
        return "<enmascarado>"
    if isinstance(obj, str) and any(s in k for s in CLAVES_SENSIBLES) and k not in ("codigo",):
        return "<enmascarado>"
    return obj


B: Bitacora  # se asigna en main


# ---------------------------------------------------------------------------------------- http -------
class Respuesta:
    def __init__(self, estado: int, cuerpo, traza: str):
        self.estado, self.cuerpo, self.traza = estado, cuerpo, traza

    def __getitem__(self, k):
        return self.cuerpo[k]

    def get(self, k, d=None):
        return self.cuerpo.get(k, d) if isinstance(self.cuerpo, dict) else d


def http(metodo: str, ruta: str, token: str | None = None, cuerpo=None, idem: str | bool | None = None,
         cabeceras: dict | None = None, multipart: tuple | None = None, etiqueta: str = "", texto: bool = False) -> Respuesta:
    traza = str(uuid.uuid4())
    h = {"Accept": "application/json", "X-Request-Id": traza}
    if token:
        h["Authorization"] = f"Bearer {token}"
    if idem:
        h["Idempotency-Key"] = idem if isinstance(idem, str) else str(uuid.uuid4())
    if cabeceras:
        h.update(cabeceras)
        traza = h["X-Request-Id"]   # la que de verdad viaja (un caso de prueba puede mandar una invalida a proposito)
    datos = None
    if multipart:
        limite = "----ciclo" + secrets.token_hex(8)
        campos, (nombre_archivo, contenido, tipo) = multipart
        partes = b""
        for n, v in campos.items():
            partes += f"--{limite}\r\nContent-Disposition: form-data; name=\"{n}\"\r\n\r\n{v}\r\n".encode()
        partes += (f"--{limite}\r\nContent-Disposition: form-data; name=\"archivo\"; filename=\"{nombre_archivo}\"\r\n"
                   f"Content-Type: {tipo}\r\n\r\n").encode() + contenido + f"\r\n--{limite}--\r\n".encode()
        datos, h["Content-Type"] = partes, f"multipart/form-data; boundary={limite}"
    elif cuerpo is not None:
        datos = (cuerpo if texto else json.dumps(cuerpo)).encode()
        h["Content-Type"] = "text/plain" if texto else "application/json"
    # 429 = el limitador del gateway (plataforma/gateway/src/main/resources/rutas.yml: /usuarios/** 5/s, rafaga 10 por
    # IP+usuario). Es el contrato del borde, no un fallo: se respeta Retry-After (o 1 s) y se deja escrito en la evidencia.
    for intento in range(1, 7):
        req = urllib.request.Request(BASE_URL + ruta, data=datos, headers=h, method=metodo)
        try:
            with urllib.request.urlopen(req, timeout=40) as r:
                estado, crudo, espera = r.status, r.read(), None
        except urllib.error.HTTPError as e:
            estado, crudo, espera = e.code, e.read(), e.headers.get("Retry-After")
        if estado != 429 or intento == 6:
            break
        B.linea(f"  (429 del limitador en {metodo} {ruta}: espero {espera or 1} s y repito, intento {intento})")
        time.sleep(float(espera or 1))
    try:
        cuerpo_resp = json.loads(crudo) if crudo else None
    except ValueError:
        cuerpo_resp = crudo.decode(errors="replace")[:300]
    pedido = enmascarar(cuerpo) if (cuerpo is not None and not texto) else ("<multipart>" if multipart else None)
    if isinstance(pedido, dict) and "codigo" in pedido and "correo" in pedido:
        pedido["codigo"] = "<enmascarado>"
    B.linea(f"  {etiqueta or ''} {metodo} {ruta} X-Request-Id={traza}"
            + (f" Idempotency-Key={h['Idempotency-Key']}" if "Idempotency-Key" in h else ""))
    if pedido is not None:
        B.linea(f"    pedido: {json.dumps(pedido, ensure_ascii=False)[:700]}")
    B.linea(f"    -> {estado} {json.dumps(enmascarar(cuerpo_resp), ensure_ascii=False)[:900]}")
    return Respuesta(estado, cuerpo_resp, traza)


# ---------------------------------------------------------------------------------------- base -------
def sql(consulta: str) -> list[list[str]]:
    p = subprocess.run(PG, input=consulta, capture_output=True, text=True)
    if p.returncode != 0:
        raise RuntimeError("psql: " + p.stderr.strip()[:400])
    return [l.split("|") for l in p.stdout.strip().splitlines() if l.strip()]


def uno(consulta: str) -> str | None:
    filas = sql(consulta)
    return filas[0][0] if filas else None


def esperar_log(contenedor: str, texto: str, tope_s: float = 60.0) -> bool:
    """Espera por CONDICION a que el log del contenedor contenga `texto` (solo ids: el log no lleva datos de personas)."""
    fin = time.time() + tope_s
    while time.time() < fin:
        p = subprocess.run(["docker", "logs", contenedor], capture_output=True, text=True)
        salida = p.stdout + p.stderr
        if texto in salida:
            return True
        time.sleep(2)
    return False


def esperar(consulta: str, condicion=lambda v: v not in (None, "", "0"), tope_s: float = 60.0, cada: float = 1.0):
    """Espera por CONDICION (no por tiempo fijo): la consistencia eventual entre servicios va por Kafka."""
    fin = time.time() + tope_s
    v = None
    while time.time() < fin:
        v = uno(consulta)
        if condicion(v):
            return v
        time.sleep(cada)
    return v


# ---------------------------------------------------------------------------------------- dobles -----
def otp_de_alta(correo: str, verificacion_id: str) -> str:
    """Doble del BUZON: el codigo de alta se guarda solo como HMAC-SHA256(pimienta local). Se recupera por
    fuerza bruta sobre 10^6 candidatos, sin escribir nada. Fuera de perfil local la pimienta no es esta."""
    h = uno(f"SELECT hash_token FROM identidad.token_verificacion WHERE id = '{verificacion_id}'")
    clave = PIMIENTA_LOCAL.encode()
    pref = b"codigo\0" + correo.strip().lower().encode() + b"\0"
    base = hmac.new(clave, pref, hashlib.sha256)
    for n in range(1_000_000):
        c = f"{n:06d}"
        m = base.copy()
        m.update(c.encode())
        if m.hexdigest() == h:
            return c
    raise RuntimeError("el HMAC del codigo no corresponde a la pimienta local")


def totp(semilla_b32: str, paso: int | None = None) -> str:
    k = base64.b32decode(semilla_b32 + "=" * (-len(semilla_b32) % 8))
    t = int(time.time() // 30) if paso is None else paso
    d = hmac.new(k, struct.pack(">Q", t), hashlib.sha1).digest()
    o = d[-1] & 0x0F
    return f"{(struct.unpack('>I', d[o:o + 4])[0] & 0x7FFFFFFF) % 1_000_000:06d}"


def png_sintetico(semilla: int) -> bytes:
    """Imagen PNG valida y SINTETICA (un degradado), para las caras del expediente."""
    ancho = alto = 64
    crudo = b"".join(b"\x00" + b"".join(bytes(((x * 4 + semilla * 37) % 256, (y * 4) % 256, (semilla * 53) % 256))
                                         for x in range(ancho)) for y in range(alto))

    def trozo(tipo, datos):
        return struct.pack(">I", len(datos)) + tipo + datos + struct.pack(">I", zlib.crc32(tipo + datos) & 0xFFFFFFFF)
    return (b"\x89PNG\r\n\x1a\n" + trozo(b"IHDR", struct.pack(">IIBBBBB", ancho, alto, 8, 2, 0, 0, 0))
            + trozo(b"IDAT", zlib.compress(crudo)) + trozo(b"IEND", b""))


# ---------------------------------------------------------------------------------------- preparacion -
def leer_o_crear(nombre: str, generador) -> str:
    SECRETOS.mkdir(parents=True, exist_ok=True)
    os.chmod(SECRETOS, 0o700)
    f = SECRETOS / nombre
    if not f.exists():
        f.write_text(generador())
        os.chmod(f, 0o600)
    return f.read_text().strip()


def preparar() -> dict:
    if uno("SELECT current_setting('app.entorno', true)") != "dev":
        sys.exit("ABORTA: la base no esta marcada app.entorno = 'dev'")
    sys.path.insert(0, str(PYLIB))
    clave = leer_o_crear("clave_dev", lambda: "Dev-" + secrets.token_urlsafe(18))
    huella = leer_o_crear("huella", lambda: secrets.token_hex(16))
    env = {**os.environ, "CLAVE_DEV": clave, "PYTHONPATH": str(PYLIB)}
    p = subprocess.run([sys.executable, str(RAIZ / "scripts/clave_dev.py"), "--huella", huella], env=env,
                       capture_output=True, text=True)
    B.linea(f"  clave_dev.py rc={p.returncode}: {p.stdout.strip().splitlines()[-1] if p.stdout.strip() else p.stderr[-200:]}")
    from argon2 import PasswordHasher
    from cryptography.hazmat.primitives.ciphers.aead import AESGCM
    llaves = subprocess.run(["docker", "exec", "aportaya-identidad", "printenv", "MFA_LLAVES"], capture_output=True, text=True).stdout.strip()
    vigente = subprocess.run(["docker", "exec", "aportaya-identidad", "printenv", "MFA_LLAVE_VIGENTE"], capture_output=True, text=True).stdout.strip()
    llave = dict(x.split(":", 1) for x in llaves.split(","))[vigente]
    ops = {}
    for alias, (cod, tel, rol) in OPERADORES.items():
        semilla = leer_o_crear(f"op-{alias}-totp", lambda: base64.b32encode(secrets.token_bytes(20)).decode().rstrip("="))
        hash_ = PasswordHasher(time_cost=3, memory_cost=65536, parallelism=2).hash(clave + PIMIENTA_LOCAL)
        iv = secrets.token_bytes(12)
        cifrado = "enc:v1:" + base64.urlsafe_b64encode(
            iv + AESGCM(hashlib.sha256(llave.encode()).digest()).encrypt(iv, semilla.encode(), None)).decode().rstrip("=")
        sql(f"""BEGIN;
INSERT INTO identidad.usuario (codigo_publico, nombres, apellidos, telefono_e164, fecha_nacimiento, estado, nivel_kyc, idioma, zona_horaria, fecha_registro)
VALUES ('{cod}', 'Operador', 'Sintetico {alias}', '{tel}', '1990-01-01', 'ACTIVO', 'COMPLETO', 'es', 'America/La_Paz', now())
ON CONFLICT (codigo_publico) DO NOTHING;
INSERT INTO identidad.credencial_acceso (usuario_id, hash_contrasena, algoritmo, parametros_kdf, requiere_cambio, cambiada_en)
SELECT id, '{hash_}', 'argon2id', '{{"m": 65536, "t": 3, "p": 2}}'::jsonb, FALSE, now() FROM identidad.usuario WHERE codigo_publico = '{cod}'
ON CONFLICT (usuario_id) DO UPDATE SET hash_contrasena = EXCLUDED.hash_contrasena;
INSERT INTO identidad.asignacion_rol (usuario_id, rol_id, ambito, ambito_id, otorgada_por, otorgada_en)
SELECT u.id, r.id, 'GLOBAL', NULL, o.id, now() FROM identidad.usuario u, identidad.rol r, identidad.usuario o
 WHERE u.codigo_publico = '{cod}' AND r.codigo = '{rol}' AND o.codigo_publico = 'SVCAPROVISIO'
   AND NOT EXISTS (SELECT 1 FROM identidad.asignacion_rol a WHERE a.usuario_id = u.id AND a.rol_id = r.id AND a.revocada_en IS NULL);
INSERT INTO identidad.factor_mfa (usuario_id, tipo, secreto_cifrado, version_llave, activo, es_principal, confirmado_en)
SELECT u.id, 'TOTP', '{cifrado}', {vigente}, TRUE, TRUE, now() FROM identidad.usuario u
 WHERE u.codigo_publico = '{cod}'
   AND NOT EXISTS (SELECT 1 FROM identidad.factor_mfa f WHERE f.usuario_id = u.id AND f.tipo = 'TOTP' AND f.activo AND f.confirmado_en IS NOT NULL);
COMMIT;""")
        ops[alias] = (tel, semilla)
    B.linea(f"  operadores sinteticos listos: {', '.join(c for c, _, _ in OPERADORES.values())}")
    return {"clave": clave, "huella": huella, "ops": ops}


# ---------------------------------------------------------------------------------------- sesiones ---
def totp_sin_usar(semilla: str) -> str:
    """Un TOTP no se acepta dos veces (anti-repeticion por ultimo uso): se recuerda el ultimo paso usado de cada semilla
    (fuera del repo) y, si hace falta, se espera a que el reloj pase al paso siguiente."""
    marca = SECRETOS / ("paso-" + hashlib.sha256(semilla.encode()).hexdigest()[:12])
    ultimo = int(marca.read_text()) if marca.exists() else 0
    while int(time.time() // 30) <= ultimo:
        time.sleep(0.5)
    paso = int(time.time() // 30)
    marca.write_text(str(paso))
    return totp(semilla, paso)


def cuenta_confirmada(tk: str, ruta: str, cuerpo: dict | None) -> str | None:
    """CU-18 (entregas 6.0.0): decir donde se cobra pide el segundo factor. Lo mismo que hace la app: preguntar que se va a
    confirmar, abrir el desafio con esa ligadura y presentar el codigo. Quien no tiene autenticador lo enrola primero."""
    acto = http("POST", ruta, token=tk, cuerpo=cuerpo, etiqueta="CU-18 preparar la confirmacion")
    if acto.estado != 200 or not acto.get("hayQueConfirmar"):
        return None
    semillas = CTX.setdefault("semillas_totp", {})
    if tk not in semillas:
        alta_factor = http("POST", "/sesion/factores/totp", token=tk, etiqueta="enrolar autenticador")
        semillas[tk] = alta_factor["semilla"]
        http("POST", f"/sesion/factores/totp/{alta_factor['factorId']}/confirmacion", token=tk,
             cuerpo={"codigo": totp_sin_usar(semillas[tk])}, etiqueta="confirmar autenticador")
    d = http("POST", "/sesiones/desafios", token=tk, idem=True, etiqueta="CU-04 desafio de la cuenta de cobro",
             cuerpo={"proposito": acto["proposito"], "ligadura": acto["ligadura"]})
    v = http("POST", f"/sesiones/desafios/{d['desafioId']}/verificacion", token=tk, idem=True,
             cuerpo={"factor": {"tipo": "TOTP", "valor": totp_sin_usar(semillas[tk])}}, etiqueta="CU-04 presentar el codigo")
    return v.get("evidencia")


def ingresar(tel: str, clave: str, huella: str, semilla: str | None = None, etiqueta: str = "") -> tuple[str, str]:
    cuerpo = {"telefonoE164": tel, "credencial": clave, "huellaDispositivo": huella, "plataforma": "IOS"}
    if semilla:
        cuerpo["factor"] = {"tipo": "TOTP", "valor": totp_sin_usar(semilla)}
        cuerpo["plataforma"] = "WEB"
    r = http("POST", "/sesiones", cuerpo=cuerpo, etiqueta=etiqueta)
    if r.estado != 200 or not r.get("tokenAcceso"):
        raise RuntimeError(f"no pude iniciar sesion ({etiqueta}): {r.estado} {r.cuerpo}")
    sub = json.loads(base64.urlsafe_b64decode(r["tokenAcceso"].split(".")[1] + "=="))["sub"]
    return r["tokenAcceso"], sub


# ---------------------------------------------------------------------------------------- pasos ------
CTX: dict = {}
MUTAR: str | None = None


def alta(prep: dict, quien: str) -> dict:
    """CU-01: OTP de correo (doble del buzon) + alta con documento + las cinco fotos. Devuelve tel, uid, verificacion."""
    marca = secrets.token_hex(3)
    tel = "+591001" + f"{secrets.randbelow(10**5):05d}"   # rango NO asignable (+5910...), como los operadores
    correo = f"ciclo.{marca}@ejemplo.invalid"
    r = http("POST", "/usuarios/verificaciones/correo", cuerpo={"correo": correo}, idem=True, etiqueta=f"CU-01 pedir OTP ({quien})")
    vid = r["verificacionId"]
    codigo = otp_de_alta(correo, vid)
    B.linea("  (doble del buzon: OTP recuperado del HMAC local, no se imprime)")
    if "otp_invalido" not in CTX:
        # Nivel INVALIDO del doble del buzon: un codigo que no es el emitido no confirma el correo.
        malo = f"{(int(codigo) + 1) % 1_000_000:06d}"
        CTX["otp_invalido"] = http("POST", f"/usuarios/verificaciones/correo/{vid}/confirmacion", cuerpo={"correo": correo, "codigo": malo},
                                   etiqueta="INVALIDO OTP equivocado (doble del buzon)")
    conf = http("POST", f"/usuarios/verificaciones/correo/{vid}/confirmacion", cuerpo={"correo": correo, "codigo": codigo}, etiqueta="CU-01 confirmar OTP")
    if "otp_limite" not in CTX:
        # Nivel LIMITE: el mismo codigo, ya consumido, no confirma dos veces.
        CTX["otp_limite"] = http("POST", f"/usuarios/verificaciones/correo/{vid}/confirmacion", cuerpo={"correo": correo, "codigo": codigo},
                                 etiqueta="LIMITE OTP ya consumido (doble del buzon)")
    CTX.setdefault("otp_ok", conf)
    vence = (dt.date.today() + dt.timedelta(days=3 * 365)).isoformat()
    cuerpo = {"telefonoE164": tel, "nombres": "Ciclo", "apellidos": f"Sintetico {marca}", "fechaNacimiento": "1994-05-20",
              "contrasena": prep["clave"], "correo": correo, "verificacionCorreoId": vid, "canalVerificacion": "CORREO",
              "documento": {"tipo": "CI", "numero": f"9{secrets.randbelow(10**6):06d}", "lugarExpedicion": "SC", "fechaExpiracion": vence},
              "aceptaContratos": [str(uuid.uuid4())]}
    r = http("POST", "/usuarios", cuerpo=cuerpo, idem=True, etiqueta=f"CU-01 alta ({quien})")
    if r.estado not in (200, 201, 202):
        B.veredicto("P1", "FAIL", f"el alta respondio {r.estado} (X-Request-Id={r.traza})")
        raise Detener()
    uid, token_alta = r["usuarioId"], r.get("tokenDeAlta")
    cab = {"Token-De-Alta": token_alta} if token_alta else {}
    est = http("GET", f"/usuarios/{uid}/verificacion", cabeceras=cab, etiqueta="estado KYC")
    return {"tel": tel, "uid": uid, "correo": correo, "ver": est.get("verificacionId"), "cab": cab,
            "nombre": f"{cuerpo['nombres']} {cuerpo['apellidos']}", "doc": cuerpo["documento"]["numero"]}


def pago_acreditado(pg) -> bool:
    """aportes 3.0.0: el pago con saldo responde EN_PROCESO y la cuota queda pagada recien cuando el saldo se debito."""
    if pg.estado not in (200, 201) or pg.get("estadoPago") not in ("EN_PROCESO", "ACREDITADO"):
        return False
    # `pago` es de solo agregar: su estado vigente esta en el historial.
    return esperar(f"SELECT estado_nuevo FROM aportes.historial_estado_pago WHERE pago_id = '{pg.get('pagoId')}' AND estado_nuevo IN ('ACREDITADO', 'RECHAZADO')",
                   tope_s=60) == "ACREDITADO"


def esperar_s3(tope_s: float = 120) -> None:
    """Condicion real de 'el almacen volvio': el bucket responde por HTTP en la IP del contenedor (no un tiempo fijo)."""
    ip = subprocess.run(["docker", "inspect", "-f", "{{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}", "aportaya-s3-doble"],
                        capture_output=True, text=True).stdout.strip()
    fin = time.time() + tope_s
    while time.time() < fin:
        try:
            with urllib.request.build_opener(urllib.request.ProxyHandler({})).open(f"http://{ip}:9000/aportaya-archivos", timeout=3) as r:
                if r.status == 200:
                    B.linea(f"  almacen S3 de vuelta (bucket responde 200 en {ip}:9000)")
                    return
        except (urllib.error.URLError, OSError):
            pass
        time.sleep(1)
    raise RuntimeError("el doble S3 no volvio a responder")


def subir_fotos(p: dict) -> None:
    for i, cara in enumerate(["ANVERSO", "REVERSO", "SELFIE", "PERFIL_IZQUIERDO", "PERFIL_DERECHO"]):
        http("POST", f"/usuarios/{p['uid']}/documentos", cabeceras=p["cab"], idem=True,
             multipart=({"cara": cara}, (f"{cara.lower()}.png", png_sintetico(i + 1), "image/png")), etiqueta=f"foto {cara}")


def aprobar(p: dict) -> Respuesta:
    r = http("POST", f"/identidad/verificaciones/{p['ver']}/decision", token=CTX["tok_cum"], cuerpo={"decision": "APROBAR"}, idem=True,
             etiqueta="CU-02 aprobar")
    # La activacion de la cuenta y la asignacion del rol PARTICIPANTE llegan por evento (Kafka): se espera por CONDICION antes de
    # iniciar sesion, porque el token lleva los permisos vigentes al emitirse (sin esto el primer ingreso sale sin GRUPO_CREAR).
    esperar(f"SELECT count(*) FROM asignacion_rol a JOIN rol r ON r.id = a.rol_id WHERE a.usuario_id = '{p['uid']}' "
            f"AND r.codigo = 'PARTICIPANTE' AND a.revocada_en IS NULL", lambda v: v not in (None, "", "0"), 60)
    return r


def paso1_alta_y_kyc(prep: dict) -> None:
    """P1 · CU-01 alta (con OTP de correo) + documento + fotos + KYC aprobado por backoffice."""
    B.linea("\n## P1 · alta + KYC aprobado por backoffice")
    tel_cum, sem_cum = prep["ops"]["cumplimiento"]
    CTX["tok_cum"], _ = ingresar(tel_cum, prep["clave"], prep["huella"], sem_cum, etiqueta="sesion OFICIAL_CUMPLIMIENTO")
    n = alta(prep, "futura organizadora")
    CTX["nuevo"] = n
    CTX.setdefault("personas", {})[n["uid"]] = n
    # INVALIDO 1: aprobar ANTES de subir las fotos (AP-CU01-09 «faltan fotos»).
    inv = http("POST", f"/identidad/verificaciones/{n['ver']}/decision", token=CTX["tok_cum"], cuerpo={"decision": "APROBAR"}, idem=True,
               etiqueta="INVALIDO aprobar sin fotos")
    # Nivel INVALIDO del doble S3 = caida del dependido: con el almacen apagado la foto no se guarda y no hay 500 ni traza.
    # Se DESCONECTA de la red (no se detiene): el doble guarda en memoria y detenerlo borraria los buckets que identidad crea al
    # arrancar; un MinIO real con volumen no los pierde. Para el servicio, el almacen deja de existir igual.
    subprocess.run(["docker", "network", "disconnect", "aportaya-interna", "aportaya-s3-doble"], capture_output=True)
    caido = http("POST", f"/usuarios/{n['uid']}/documentos", cabeceras=n["cab"], idem=True,
                 multipart=({"cara": "ANVERSO"}, ("anverso.png", png_sintetico(1), "image/png")), etiqueta="INVALIDO almacen S3 fuera de la red (caida del dependido)")
    subprocess.run(["docker", "network", "connect", "--alias", "minio", "aportaya-interna", "aportaya-s3-doble"], capture_output=True)
    esperar_s3()
    # Recuperacion medida con la operacion real: la misma cara hasta que identidad la guarde (la JVM cachea el fallo de DNS ~10 s).
    t0, rec = time.time(), None
    while time.time() - t0 < 90:
        rec = http("POST", f"/usuarios/{n['uid']}/documentos", cabeceras=n["cab"], idem=True,
                   multipart=({"cara": "ANVERSO"}, ("anverso.png", png_sintetico(1), "image/png")), etiqueta="recuperacion tras volver el almacen")
        if rec.estado == 201:
            break
        time.sleep(2)
    CTX["s3_recuperacion_s"] = round(time.time() - t0, 1) if rec and rec.estado == 201 else None
    B.linea(f"  identidad vuelve a guardar fotos {CTX['s3_recuperacion_s']} s despues de volver el almacen")
    subir_fotos(n)
    # INVALIDO 2: decide una PARTICIPANTE (sin VERIFICACION_RESOLVER) -> 403.
    tok_p, _ = ingresar("+59171000002", prep["clave"], prep["huella"], etiqueta="sesion participante sembrada")
    inv2 = http("POST", f"/identidad/verificaciones/{n['ver']}/decision", token=tok_p, cuerpo={"decision": "APROBAR"}, idem=True,
                etiqueta="INVALIDO decide una participante")
    ok = aprobar(n)
    fila = sql(f"SELECT estado, revisada_por IS NOT NULL FROM kyc.verificacion_kyc WHERE id = '{n['ver']}'")
    nivel = uno(f"SELECT nivel_kyc || '/' || estado FROM identidad.usuario WHERE id = '{n['uid']}'")
    B.linea(f"  base: verificacion_kyc(estado, revisada_por)={fila} usuario(nivel_kyc/estado)={nivel}")
    oi, ol = CTX["otp_invalido"], CTX["otp_limite"]
    # El codigo reusado responde 200 «verificada» (idempotente: no hay un segundo efecto) -> se registra, no decide el veredicto.
    # Con el almacen fuera de la red la respuesta es 422 AP-DOM-01 o 504 del gateway segun cuanto tarde la resolucion: lo que se exige
    # es que NO guarde, que no sea 500 y que no filtre detalle; el codigo exacto queda en la evidencia.
    caida_ok = caido.estado in (422, 503, 504) and "detalle" not in str(caido.cuerpo).lower().replace("\"detalle\": {}", "")
    inval_ok = (inv.estado == 422 and inv.get("codigo") == "AP-CU01-09" and inv2.estado == 403 and oi.estado == 422 and caida_ok)
    if ok.estado == 200 and ok.get("estado") == "APROBADA" and inval_ok:
        B.veredicto("P1", "PASS", f"[real; buzon y S3 contra doble] alta {n['uid'][:8]}… APROBADA ({nivel}); invalidos: sin fotos {inv.estado} "
                    f"{inv.get('codigo')}, participante {inv2.estado}; buzon: OTP equivocado {oi.estado} {oi.get('codigo')}, OTP reusado "
                    f"{ol.estado} (idempotente); S3 fuera de la red -> no guarda, sin 500 (ver evidencia), recupera al volver")
    else:
        B.veredicto("P1", "FAIL", f"aprobar={ok.estado} {ok.get('estado')} · sin fotos={inv.estado} {inv.get('codigo')} · participante={inv2.estado}"
                    f" · OTP equivocado={oi.estado} · OTP reusado={ol.estado} · S3 apagado={caido.estado}")
        if ok.estado != 200:
            raise Detener()


def paso2_organizador_y_grupo(prep: dict) -> None:
    """P2 · la persona recien aprobada (KYC) crea el grupo y lo administra sin custodia (CU-20, D25: ya no hay habilitacion)."""
    B.linea("\n## P2 · creador con KYC aprobado + POST /grupos (CU-20)")
    n = CTX["nuevo"]
    tok, sub = ingresar(n["tel"], prep["clave"], prep["huella"], etiqueta="sesion de la persona nueva")
    CTX["tok_org"] = tok
    inicio = (dt.date.today() + dt.timedelta(days=7)).isoformat()
    grupo = {"nombre": f"Ciclo central {secrets.token_hex(2)}", "montoAporte": {"monto": "100.00", "moneda": "BOB"},
             "periodicidad": "SEMANAL", "cupos": 4, "diaCobro": 5, "fechaDeInicio": inicio}
    inv = http("POST", "/grupos", token=tok, idem=True, cuerpo={**grupo, "cupos": 2}, etiqueta="INVALIDO cupos=2 (minimo 3)")
    r = http("POST", "/grupos", token=tok, idem=True, cuerpo=grupo, etiqueta="CU-20 crear grupo")
    if r.estado not in (200, 201, 202):
        B.veredicto("P2", "FAIL", f"crear grupo {r.estado} {r.get('codigo')} (X-Request-Id={r.traza})")
        raise Detener()
    gid = r["grupoId"]
    CTX["grupo"] = gid
    CTX["monto_aporte"] = grupo["montoAporte"]["monto"]
    estado = esperar(f"SELECT estado FROM grupos.grupo WHERE id = '{gid}'", lambda v: v == "ABIERTO_A_INSCRIPCION", 60)
    det = http("GET", f"/grupos/{gid}/detalle", token=tok, etiqueta="detalle del grupo")
    CTX["reglamento"] = (det.get("reglamento") or {}).get("hash")
    B.linea(f"  base: grupo.estado={estado}")
    if estado == "ABIERTO_A_INSCRIPCION" and inv.estado == 400:
        B.veredicto("P2", "PASS", f"[real; la persona viene de P1] creador con KYC aprobado, grupo {gid[:8]}… ABIERTO_A_INSCRIPCION; invalido cupos=2 -> {inv.estado}")
    else:
        B.veredicto("P2", "FAIL", f"grupo.estado={estado} (esperado ABIERTO_A_INSCRIPCION tras la saga grupo_creado->tarifas); "
                    f"invalido={inv.estado}")
        if estado != "ABIERTO_A_INSCRIPCION":
            raise Detener()


def paso3_participantes(prep: dict) -> None:
    """P3 · CU-68/69: enlace del grupo, solicitudes, aceptacion, firma del reglamento, hasta >= 75 % de los cupos."""
    B.linea("\n## P3 · participantes se unen hasta >= 75 %")
    gid, tok_org = CTX["grupo"], CTX["tok_org"]
    det = http("GET", f"/grupos/{gid}/detalle", token=tok_org, etiqueta="detalle (organizador)")
    hash_reg = (det.get("reglamento") or {}).get("hash") or CTX.get("reglamento")
    if det.get("debeFirmar"):
        http("POST", f"/grupos/{gid}/reglamento/firma", token=tok_org, cuerpo={"hashReglamento": hash_reg, "aceptaReglamento": True},
             etiqueta="CU-69 firma del organizador")
    en = http("POST", f"/grupos/{gid}/enlace-del-grupo", token=tok_org, etiqueta="CU-68 enlace del grupo")
    CTX["participantes"] = {}
    for k in (1, 2):
        nueva = alta(prep, f"participante {k}")
        subir_fotos(nueva)
        aprobar(nueva)
        tel = nueva["tel"]
        tok_p, uid_p = ingresar(tel, prep["clave"], prep["huella"], etiqueta=f"sesion participante {k}")
        http("POST", "/grupos/enlace-del-grupo/consultar", token=tok_p, cuerpo={"codigo": en.get("codigo")}, etiqueta="CU-68 ver grupo del enlace")
        so = http("POST", "/grupos/enlace-del-grupo/solicitudes", token=tok_p, cuerpo={"codigo": en.get("codigo"), "mensaje": "Quiero participar"},
                  etiqueta="CU-68 solicitar ingreso")
        sol = so.get("solicitudId")
        if not sol:
            lst = http("GET", f"/grupos/{gid}/solicitudes", token=tok_org, etiqueta="solicitudes pendientes")
            sol = next((x["solicitudId"] for x in (lst.cuerpo or []) if x.get("usuarioId") == uid_p), None)
        http("POST", f"/grupos/solicitudes/{sol}/decision", token=tok_org, idem=True, cuerpo={"decision": "ACEPTAR"}, etiqueta="CU-68 aceptar")
        dp = http("GET", f"/grupos/{gid}/detalle", token=tok_p, etiqueta="detalle (participante)")
        hp = (dp.get("reglamento") or {}).get("hash") or hash_reg
        http("POST", f"/grupos/{gid}/reglamento/firma", token=tok_p, cuerpo={"hashReglamento": hp, "aceptaReglamento": True}, etiqueta="CU-69 firma")
        if not CTX.get("invalido_inicio"):
            # INVALIDO: iniciar con 2 de 4 cupos OCUPADOS (50 %, nadie reservado) -> 422 AP-CU69-16 con el conteo.
            CTX["invalido_inicio"] = http("POST", f"/grupos/{gid}/inicio", token=tok_org, idem=True, etiqueta="INVALIDO iniciar con 50 %")
        CTX["participantes"][tel] = (tok_p, uid_p)
        CTX.setdefault("personas", {})[uid_p] = nueva
    ocup = uno(f"SELECT count(*) FILTER (WHERE estado = 'OCUPADO') || '/' || count(*) FROM grupos.cupo WHERE grupo_id = '{gid}'")
    B.linea(f"  base: cupos ocupados/total = {ocup}")
    oc, tot = (int(x) for x in ocup.split("/"))
    inv = CTX["invalido_inicio"]
    if tot and oc * 4 >= tot * 3 and inv.estado == 422 and inv.get("codigo") == "AP-CU69-16":
        B.veredicto("P3", "PASS", f"[real; altas con buzon y S3 contra doble] cupos ocupados {ocup} (>= 75 %); invalido iniciar con menos -> {inv.estado} {inv.get('codigo')}")
    else:
        B.veredicto("P3", "FAIL", f"cupos ocupados {ocup}; invalido inicio -> {inv.estado} {inv.get('codigo')}")
        if not (tot and oc * 4 >= tot * 3):
            raise Detener()


def paso4_inicio(prep: dict) -> None:
    """P4a · POST /grupos/{id}/inicio con >= 75 % (el grupo se achica a los cupos ocupados) y re-aceptacion del reglamento N+1."""
    B.linea("\n## P4a · inicio del grupo")
    gid, tok = CTX["grupo"], CTX["tok_org"]
    ini = http("POST", f"/grupos/{gid}/inicio", token=tok, idem=True, etiqueta="CU-69 iniciar")
    # Al achicar (4 -> 3) nace la version N+1 del reglamento y nadie la tiene aceptada: cada integrante la firma.
    CTX["miembros"] = [("organizadora", tok, CTX["nuevo"]["uid"])] + [(f"participante {i}", tk, u)
                                                                        for i, (tk, u) in enumerate(CTX["participantes"].values(), 1)]
    for _, tk, _ in CTX["miembros"]:
        d = http("GET", f"/grupos/{gid}/detalle", token=tk, etiqueta="detalle tras iniciar")
        if d.get("reglamentoPendienteDeAceptar") or d.get("debeFirmar"):
            http("POST", f"/grupos/{gid}/reglamento/firma", token=tk, cuerpo={"hashReglamento": (d.get("reglamento") or {}).get("hash"),
                 "aceptaReglamento": True}, etiqueta="CU-69 acepta la version N+1")
    CTX["cupos_ini"] = ini.get("cuposTotales")
    periodos = sql(f"SELECT id, numero, estado FROM grupos.periodo WHERE grupo_id = '{gid}' ORDER BY numero")
    CTX["periodos"] = [f[0] for f in periodos]
    B.linea(f"  base: periodos={[(f[1], f[2]) for f in periodos]}")
    inv = http("POST", f"/grupos/{gid}/sorteo", token=tok, idem=True, cuerpo={"entropias": ["antes-de-la-primera-cuota"]},
               etiqueta="INVALIDO sorteo antes de la primera cuota")
    CTX["inv_sorteo"] = inv
    if ini.estado == 200 and ini.get("estado") == "CONFORMADO" and periodos:
        B.veredicto("P4a", "PASS", f"CONFORMADO con {ini.get('cuposTotales')} cupos y {ini.get('numPeriodos')} periodos; sorteo antes de la "
                    f"primera cuota -> {inv.estado} {inv.get('codigo')}")
    else:
        B.veredicto("P4a", "FAIL", f"inicio {ini.estado} {ini.get('codigo')} · periodos={len(periodos)}")
        raise Detener()


def paso5_aportes(prep: dict) -> None:
    """P5 · CU-21: obligaciones del periodo 1, saldo por recarga de prueba, pago de TODOS los cupos con Idempotency-Key,
    duplicado, invalidos, aviso de la pasarela QR_INTEROP (doble de dev) y cuadre del mayor."""
    B.linea("\n## P5 · aportes del periodo 1 (CU-21) + duplicado + mayor")
    gid, per = CTX["grupo"], CTX["periodos"][0]
    tok_adm, _ = ingresar(prep["ops"]["admin"][0], prep["clave"], prep["huella"], prep["ops"]["admin"][1], etiqueta="sesion ADMIN_PLATAFORMA")
    CTX["tok_adm"] = tok_adm
    # La cuota 1 la crea aportes al consumir grupos.grupo_iniciado (CU21AbrirPrimeraCuota, R-GRP-20) y se paga con el periodo
    # tal como lo deja el producto (PROGRAMADO admite pago: ConsultasRepositorio.periodoAdmitePago). Sin dobles.
    est_per = uno(f"SELECT estado FROM grupos.periodo WHERE id = '{per}'")
    # EJEC8 (B-15): grupos abre el periodo 1 al iniciar; el 2 (fecha futura) sigue PROGRAMADO y aportes se niega a generarlo.
    est_per2 = uno(f"SELECT estado FROM grupos.periodo WHERE id = '{CTX['periodos'][1]}'")
    inv_per2 = http("POST", f"/aportes/periodos/{CTX['periodos'][1]}/obligaciones", token=tok_adm, idem=True, cuerpo={"motivo": "Recorrido de prueba"},
                    etiqueta="INVALIDO real: periodo 2 sigue PROGRAMADO hasta su fecha")
    ok_ap = est_per == "ABIERTO" and est_per2 == "PROGRAMADO" and inv_per2.estado == 422 and inv_per2.get("codigo") == "AP-CU21-04"
    B.veredicto("P5·apertura", "PASS" if ok_ap else "FAIL",
                f"periodo 1 {est_per} tras el inicio, sin doble; invalido: periodo 2 {est_per2} -> {inv_per2.estado} {inv_per2.get('codigo')}",
                f"periodo1={est_per} periodo2={est_per2} POST /aportes/periodos/{{id}}/obligaciones {inv_per2.estado} {inv_per2.get('codigo')}")
    # Consistencia eventual: la cuota 1 nace cuando aportes consume grupos.grupo_iniciado. Se espera por condicion, no por tiempo.
    t0 = time.time()
    esperar(f"SELECT count(*) FROM aportes.obligacion_aporte WHERE grupo_id = '{gid}' AND periodo_id = '{per}' AND tipo = 'APORTE_PERIODICO'",
            lambda v: v is not None and int(v) >= int(CTX["cupos_ini"]), 60)
    B.linea(f"  la cuota 1 aparece en aportes {time.time() - t0:.1f} s despues del inicio (consumo de grupo_iniciado)")
    filas_obl = sql(f"SELECT o.participante_id, o.id FROM aportes.obligacion_aporte o WHERE o.grupo_id = '{gid}' AND o.periodo_id = '{per}' "
                    f"AND o.tipo = 'APORTE_PERIODICO'")
    obls = {pid: {"obligacionId": oid} for pid, oid in filas_obl}
    B.linea(f"  base (solo lectura): periodo 1 = {est_per}; obligaciones de la cuota 1 ya creadas por grupo_iniciado = {len(obls)}; "
            "(GET /aportes/grupos/{id}/primera-cuota es solo para SERVICIO_GRUPOS: se lee la base)")
    part_por_usuario = dict(sql(f"SELECT usuario_id, id FROM grupos.participante WHERE grupo_id = '{gid}'"))
    marca_asientos = uno("SELECT coalesce(max(numero), 0) FROM nucleo_financiero.asiento_contable")
    pagos, dup, inv_canal, inv_sin_clave = [], None, None, None
    for nombre, tk, uid in CTX["miembros"]:
        o = obls.get(part_por_usuario.get(uid))
        if not o:
            B.linea(f"  {nombre}: sin obligacion en la respuesta"); continue
        oid = o["obligacionId"]
        pend = uno(f"SELECT saldo_pendiente FROM aportes.obligacion_aporte WHERE id = '{oid}'") or o.get("monto", {}).get("monto")
        cta = http("GET", "/billetera/cuentas/propia?moneda=BOB", token=tk, etiqueta=f"billetera de {nombre}")
        cid = cta.get("cuentaId")
        k = str(uuid.uuid4())
        monto = {"monto": "150.00", "moneda": "BOB"}
        cot = http("POST", "/billetera/cotizaciones", token=tk, idem=k, cuerpo={"operacion": "RECARGA", "cuentaBilleteraId": cid, "monto": monto},
                   etiqueta="cotizar recarga")
        rec = http("POST", "/billetera/recargas", token=tk, idem=k, cuerpo={"cuentaBilleteraId": cid, "monto": monto, "medio": "QR",
                   **({"cotizacionId": cot.get("cotizacionId")} if cot.get("cotizacionId") else {})}, etiqueta="CU-11 recarga")
        http("POST", f"/recargas-de-prueba/{rec.get('ordenRecargaId')}/pago", token=tk, idem=True, etiqueta="pagar QR de prueba (doble)")
        if inv_canal is None:
            # INVALIDO (D28): el cliente no dicta el cobro; `canal`/`monto` son campos no declarados -> 400. El 410 de /pagos esta cubierto aparte.
            inv_canal = http("POST", f"/aportes/obligaciones/{oid}/pago-con-saldo", token=tk, idem=True,
                             cuerpo={"monto": {"monto": pend, "moneda": "BOB"}, "canal": "QR_INTEROPERABLE"},
                             etiqueta="INVALIDO el cliente dicta monto y canal (campos no declarados)")
            inv_sin_clave = http("POST", f"/aportes/obligaciones/{oid}/pago-con-saldo", token=tk, cuerpo={},
                                 etiqueta="INVALIDO sin Idempotency-Key")
            retirada = http("POST", f"/aportes/obligaciones/{oid}/pagos", token=tk, idem=True, cuerpo={}, etiqueta="LIMITE ruta retirada /pagos -> 410")
            CTX["pago_retirado"] = retirada.estado
        kp = str(uuid.uuid4())
        cuerpo = None
        pg = http("POST", f"/aportes/obligaciones/{oid}/pago-con-saldo", token=tk, idem=kp, cuerpo={}, etiqueta=f"CU-21 aporte de {nombre}")
        pagos.append((nombre, oid, pg))
        if dup is None:
            dup = (pg, http("POST", f"/aportes/obligaciones/{oid}/pago-con-saldo", token=tk, idem=kp, cuerpo={}, etiqueta="DUPLICADO misma clave"),
                   oid)
    # Pasarela QR_INTEROP (doble de dev, #549): el aviso firmado entra por el camino real de CU-100 y concilia.
    avisos = []
    # La orden simulada la abre el propio cobro: su referencia queda en el pago (SIM-...), no la inventa el cliente.
    refs = [uno(f"SELECT referencia_proveedor FROM aportes.pago WHERE id = '{pg.get('pagoId')}'") for _, _, pg in pagos]
    for ref in refs:
        if ref:
            avisos.append(http("POST", "/qr/simulador/avisos-de-pago", token=tok_adm, cuerpo={"referenciaProveedor": ref},
                               etiqueta="aviso QR_INTEROP (doble de la pasarela)"))
    if refs and refs[0]:
        avisos.append(http("POST", "/qr/simulador/avisos-de-pago", token=tok_adm, cuerpo={"referenciaProveedor": refs[0]},
                           etiqueta="DUPLICADO del aviso"))
        avisos.append(http("POST", "/qr/simulador/avisos-de-pago", token=tok_adm, cuerpo={"referenciaProveedor": "SIM-NO-EXISTE"},
                           etiqueta="INVALIDO aviso de una orden desconocida"))
        CTX["webhooks"] = sql("SELECT estado, count(*) FROM aportes.webhook_recibido WHERE recibido_en > now() - interval '5 minutes' GROUP BY 1") \
            if uno("SELECT to_regclass('aportes.webhook_recibido')") else []
    acreditados = [pago_acreditado(pg) for _, _, pg in pagos]
    estados = sql(f"SELECT o.id, o.estado, o.saldo_pendiente FROM aportes.obligacion_aporte o WHERE o.periodo_id = '{per}' ORDER BY o.id")
    B.linea(f"  base: obligaciones (estado, pendiente) = {[(e[1], e[2]) for e in estados]}")
    CTX["traza_pago"] = pagos[0][2].traza if pagos else None
    CTX["pago0"] = pagos[0][2].get("pagoId") if pagos else None
    CTX["traza_rechazo"] = (inv_canal.traza, inv_canal.get("trazaId"))   # id enviado y trazaId que devolvio aportes en el rechazo
    # Mayor: los asientos nuevos (numero > marca) con debe/haber, y el cuadre por asiento.
    esperar(f"""SELECT count(*) FROM nucleo_financiero.asiento_contable a WHERE a.numero > {marca_asientos} AND a.glosa IN
                  (SELECT 'Aporte cobrado, pago ' || p.id FROM aportes.pago p JOIN aportes.obligacion_aporte o ON o.id = p.obligacion_id
                    WHERE o.periodo_id = '{per}')""",
            lambda v: v is not None and int(v) >= len(pagos), 60)
    CTX["marca_asientos_p5"] = marca_asientos
    asientos = mayor_desde(marca_asientos, "asientos generados por P5")
    if dup is None:
        B.veredicto("P5", "FAIL", f"no habia obligaciones de la cuota 1 que pagar (esperadas {CTX['cupos_ini']}) tras 60 s")
        raise Detener()
    p0, pdup, oid0 = dup
    filas_pago = uno(f"SELECT count(*) FROM aportes.pago WHERE obligacion_id = '{oid0}'")
    B.linea(f"  duplicado: 1er pagoId={p0.get('pagoId')} 2do pagoId={pdup.get('pagoId')} esNuevo={pdup.get('esNuevo')} · filas aportes.pago de esa obligacion={filas_pago}")
    todos_ok = pagos and all(acreditados)
    dup_ok = pdup.estado in (200, 201) and pdup.get("pagoId") == p0.get("pagoId") and pdup.get("esNuevo") is False and filas_pago == "1"
    cuadra = asientos and all(d == h for _, _, _, d, h in asientos)
    inval_ok = inv_canal.estado == 400 and inv_sin_clave.estado == 400 and CTX.get("pago_retirado") == 410
    limite_ok = len(estados) == len(pagos) and all(e[1] == "PAGADO" and e[2] == "0.00" for e in estados)
    det = (f"[real, sin dobles salvo las pasarelas de dev del producto] periodo 1 {est_per}; cuota 1 creada por grupo_iniciado, "
           f"{sum(1 for e in estados if e[1] == 'PAGADO')}/{len(estados)} obligaciones PAGADO en base; "
           f"{sum(acreditados)}/{len(CTX['miembros'])} pagos ACREDITADO; duplicado mismo pagoId "
           f"esNuevo={pdup.get('esNuevo')} filas={filas_pago}; {len(asientos)} asientos, cuadran={bool(cuadra)}; invalidos: monto/canal dictados por el cliente "
           f"{inv_canal.estado} {inv_canal.get('codigo')}, sin clave {inv_sin_clave.estado}; avisos QR_INTEROP={[a.get('estado') or a.estado for a in avisos]}")
    B.veredicto("P5", "PASS" if (todos_ok and dup_ok and cuadra and inval_ok and limite_ok) else "FAIL", det)
    if not todos_ok:
        raise Detener()


def mayor_desde(marca: str, titulo: str) -> list:
    filas = sql(f"""SELECT a.numero, a.origen_tipo, a.glosa, sum(m.debe), sum(m.haber)
                      FROM nucleo_financiero.asiento_contable a JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id = a.id
                     WHERE a.numero > {marca} GROUP BY a.numero, a.origen_tipo, a.glosa ORDER BY a.numero""")
    B.linea(f"  mayor · {titulo} (numero, origen, glosa, Σdebe, Σhaber):")
    for f in filas:
        B.linea(f"    {f[0]} | {f[1]} | {f[2][:70]} | {f[3]} | {f[4]} | {'CUADRA' if f[3] == f[4] else 'DESCUADRA'}")
    det = sql(f"""SELECT a.numero, c.codigo, c.nombre, m.debe, m.haber, m.moneda FROM nucleo_financiero.asiento_contable a
                    JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id = a.id JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                   WHERE a.numero > {marca} ORDER BY a.numero, m.debe DESC""")
    for f in det:
        B.linea(f"      asiento {f[0]}: {f[1]} {f[2][:40]:40} debe {f[3]:>10} haber {f[4]:>10} {f[5]}")
    tot = sql(f"""SELECT coalesce(sum(m.debe),0), coalesce(sum(m.haber),0) FROM nucleo_financiero.asiento_contable a
                    JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id = a.id WHERE a.numero > {marca}""")
    B.linea(f"    total del tramo: Σdebe={tot[0][0]} Σhaber={tot[0][1]}")
    return filas


def paso4b_sorteo(prep: dict) -> None:
    """P4b · sorteo verificable del inicio (P-19, ADR-059): ya NO hay compromiso/revelacion manuales (rutas retiradas, 404): el inicio
    deja el sorteo REVELADO y el detalle lo trae; se verifica con el paquete (grupos) y la verificacion publica (transparencia)."""
    B.linea("\n## P4b · sorteo verificable que deja el inicio (P-19)")
    gid, tok = CTX["grupo"], CTX["tok_org"]
    retirada = http("POST", f"/grupos/{gid}/sorteo", token=tok, idem=True, cuerpo={"entropias": ["ciclo-central-" + secrets.token_hex(4)]},
                    etiqueta="LIMITE ruta manual retirada (compromiso) -> 404")
    det = http("GET", f"/grupos/{gid}/detalle", token=tok, etiqueta="detalle del grupo iniciado (sorteo y orden de cobro)")
    sorteo_id = (det.get("sorteo") or {}).get("sorteoId")
    orden = det.get("ordenDeCobro")
    inv = http("GET", f"/grupos/sorteos/{uuid.uuid4()}/paquete", token=tok, etiqueta="INVALIDO paquete de un sorteo inexistente")
    if MUTAR == "transparencia":
        # Mutacion de prueba del propio guion (--mutar transparencia): el dependido cae justo antes; el veredicto TIENE que cambiar.
        subprocess.run(["docker", "stop", "aportaya-transparencia"], capture_output=True)
        B.linea("  MUTACION: transparencia apagada antes de la verificacion publica")
    ver = http("GET", f"/publico/sorteos/{sorteo_id}/verificacion", etiqueta="verificacion publica (sin sesion)")
    if MUTAR == "transparencia":
        subprocess.run(["docker", "start", "aportaya-transparencia"], capture_output=True)
    turnos = sql(f"SELECT t.id, t.orden_asignado, t.cupo_id, t.periodo_id FROM grupos.turno t WHERE t.grupo_id = '{gid}' ORDER BY t.orden_asignado")
    est_g = uno(f"SELECT estado FROM grupos.grupo WHERE id = '{gid}'")
    B.linea(f"  base: turnos={len(turnos)} · grupo.estado={est_g} · sorteo del detalle={'si' if sorteo_id else 'no'}")
    CTX["turnos"] = turnos
    previo = CTX.get("inv_sorteo")
    paq = http("GET", f"/grupos/sorteos/{sorteo_id}/paquete", token=tok, etiqueta="paquete del sorteo (lo que transparencia pide a grupos)")
    firma_pub = (f"GET /publico/sorteos/{{id}}/verificacion {ver.estado} verifica={ver.get('verifica')} "
                 f"metodo={((ver.get('paquete') or {}).get('metodo'))} ordenCoincide={ver.get('ordenCoincide')}; "
                 f"GET /grupos/sorteos/{{id}}/paquete {paq.estado} {paq.get('codigo')}")
    if ver.estado == 200 and ver.get("verifica") and ver.get("ordenCoincide"):
        B.veredicto("P4b·verificacion publica", "PASS", "verifica=true, ordenCoincide=true", firma_pub)
    else:
        B.veredicto("P4b·verificacion publica", "FAIL", f"GET /publico/sorteos/{{id}}/verificacion -> {ver.estado} verifica="
                    f"{ver.get('verifica')} metodo={((ver.get('paquete') or {}).get('metodo'))}; GET /grupos/sorteos/{{id}}/paquete -> "
                    f"{paq.estado} {paq.get('codigo')} (trazaId={paq.get('trazaId')})", firma_pub)
    if sorteo_id and orden and paq.estado == 200 and inv.estado == 422 and retirada.estado == 404 and turnos:
        B.veredicto("P4b", "PASS", f"el inicio dejo el sorteo REVELADO en el detalle, paquete 200, {len(turnos)} turnos; "
                    f"invalidos: sorteo inexistente {inv.estado} (AP-CU60-01), ruta manual retirada {retirada.estado}, antes de la 1a cuota "
                    f"{previo.estado if previo else '-'} {previo.get('codigo') if previo else ''}")
    else:
        B.veredicto("P4b", "FAIL", f"sorteo del detalle={sorteo_id} orden={bool(orden)} paquete {paq.estado} · turnos={len(turnos)} · "
                    f"inexistente {inv.estado} · retirada {retirada.estado} · publica {ver.estado}")
        if not turnos:
            raise Detener()


def paso6_entrega_y_desembolso(prep: dict) -> None:
    """P6 · CU-18 cuenta verificada, CU-22 pozo completo -> autorizacion -> ejecucion, CU-28 orden de desembolso."""
    B.linea("\n## P6 · entrega del turno 1 + desembolso")
    gid = CTX["grupo"]
    turno = CTX["turnos"][0]
    turno_id, _, cupo_id, periodo_id = turno
    part_id, uid_b = sql(f"SELECT p.id, p.usuario_id FROM grupos.cupo c JOIN grupos.participante p ON p.id = c.participante_id WHERE c.id = '{cupo_id}'")[0]
    tok_b = next(tk for _, tk, u in CTX["miembros"] if u == uid_b)
    persona = CTX["personas"][uid_b]
    B.linea(f"  beneficiario del turno 1: participante {part_id[:8]}… (usuario {uid_b[:8]}…)")
    marca = uno("SELECT coalesce(max(numero), 0) FROM nucleo_financiero.asiento_contable")
    # --- CU-18: cuenta de destino a nombre de la persona -------------------------------------------
    cuenta = {"tipoCuenta": "AHORRO", "entidadFinanciera": "BANCO SINTETICO", "numeroCuenta": "10" + persona["doc"] + "99",
              "titularNombre": persona["nombre"], "titularDocumento": persona["doc"], "moneda": "BOB"}
    ajena = http("POST", "/cuentas-bancarias", token=tok_b, cuerpo={**cuenta, "titularNombre": "Otra Persona Sintetica", "numeroCuenta": "10" + persona["doc"] + "98"},
                 etiqueta="INVALIDO cuenta a nombre de OTRA persona (R-SEG-02)")
    sin_factor = http("POST", "/cuentas-bancarias", token=tok_b, cuerpo=cuenta, etiqueta="INVALIDO registrar la cuenta sin segundo factor")
    evidencia = cuenta_confirmada(tok_b, "/cuentas-bancarias/confirmacion", cuenta)
    reg = http("POST", "/cuentas-bancarias", token=tok_b, etiqueta="CU-18 registrar cuenta de destino",
               cuerpo={**cuenta, **({"evidenciaMfa": evidencia} if evidencia else {})})
    B.linea(f"  sin segundo factor -> {sin_factor.estado} {sin_factor.get('codigo')}")
    exige_factor = sin_factor.estado == 422 and sin_factor.get("codigo") == "AP-CU18-17"
    if not exige_factor:
        B.veredicto("P6·cuenta·factor", "FAIL", f"registrar sin segundo factor -> {sin_factor.estado} {sin_factor.get('codigo')} (se esperaba 422 AP-CU18-17)")
    cid = reg.get("cuentaId")
    ok_cuenta = reg.estado in (200, 201) and cid
    if not ok_cuenta:
        B.veredicto("P6·cuenta", "FAIL", f"registrar cuenta -> {reg.estado} {reg.get('codigo')} «{str(reg.get('mensaje'))[:90]}» (X-Request-Id={reg.traza})")
    ver = http("POST", f"/cuentas-bancarias/{cid}/verificacion", token=tok_b, cuerpo={"metodo": "MICRODEPOSITO"}, etiqueta="CU-18 verificar titularidad") \
        if cid else None
    confirmar_principal(tok_b, cid) if cid else None
    disp = http("GET", f"/cuentas-bancarias/{cid}/disponibilidad", token=tok_b, etiqueta="disponibilidad (enfriamiento)") if cid else None
    # --- precondicion SINTETICA del ensayo (97.5.4): el enfriamiento de la cuenta destino es un parametro financiero SIN valor de
    # negocio cargado (lo fijan Pablo y Cumplimiento). Para que el desembolso automatico pueda correr en este stack DESCARTABLE se
    # carga, por la API real (propuesta + aprobacion de OTRA persona), un valor sintetico de ~1 s declarado como tal en su procedencia.
    tok_ad1, _ = ingresar(prep["ops"]["admin"][0], prep["clave"], prep["huella"], prep["ops"]["admin"][1], etiqueta="sesion ADMIN_PLATAFORMA (propone)")
    tok_ad2, _ = ingresar(prep["ops"]["admin2"][0], prep["clave"], prep["huella"], prep["ops"]["admin2"][1], etiqueta="sesion ADMIN_PLATAFORMA 2 (aprueba)")
    desde = (dt.datetime.now(dt.timezone.utc) - dt.timedelta(minutes=5)).strftime("%Y-%m-%dT%H:%M:%SZ")
    prop = http("POST", "/tarifas/parametros/ENFRIAMIENTO_DE_CUENTA_DESTINO/versiones", token=tok_ad1, idem=True,
                cuerpo={"valor": "0.00001", "vigenteDesde": desde,
                        "procedencia": {"fuente": "SINTETICO: ensayo local del ciclo central (NO es un valor de negocio)",
                                        "referencia": "scripts/ciclo_central_recorrido.py", "fecha": dt.date.today().isoformat()}},
                etiqueta="CU-132 proponer enfriamiento SINTETICO (~1 s) para el ensayo")
    mismo = http("POST", f"/tarifas/parametros/versiones/{prop.get('versionId') or prop.get('id')}/aprobacion", token=tok_ad1, idem=True,
                 etiqueta="INVALIDO aprobar la propia propuesta (cuatro ojos)")
    apr = http("POST", f"/tarifas/parametros/versiones/{prop.get('versionId') or prop.get('id')}/aprobacion", token=tok_ad2, idem=True,
               etiqueta="CU-132 aprobar (otra persona)")
    CTX["param_enfriamiento"] = (prop.estado, mismo.estado, mismo.get("codigo"), apr.estado)
    vp = http("POST", f"/cuentas-bancarias/{cid}/verificacion-de-prueba", token=tok_b, idem=True, etiqueta="CU-18 validacion SIMULADA de la cuenta (solo ambiente de prueba)") if cid else None
    # --- operadores ---------------------------------------------------------------------------------------
    tok_tes, _ = ingresar(prep["ops"]["tesoreria"][0], prep["clave"], prep["huella"], prep["ops"]["tesoreria"][1], etiqueta="sesion TESORERIA")
    tok_rie, _ = ingresar(prep["ops"]["riesgos"][0], prep["clave"], prep["huella"], prep["ops"]["riesgos"][1], etiqueta="sesion RESPONSABLE_RIESGOS")
    # --- D35: fondear, refondear, autorizar y emitir a mano estan RETIRADOS (410); el camino es la saga -------------------
    # SUPUESTO a confirmar con Pablo: con `ENTREGAS_ENTREGA_AUTOMATICA_HABILITADA=true` el sistema mide el pozo, autoriza y emite la
    # orden por ACH (ACH_INTERBANCARIA simulado en TEST) y el banco simulado contesta con un aviso FIRMADO. Este recorrido
    # comprueba (a) que las rutas manuales responden 410 y (b) que la entrega del turno llega sola a ENTREGADA. NO se corrio
    # contra TEST en esta sesion (ver el reporte): sin el stack vivo, el resultado de P6 sigue sin observarse.
    fon = {"grupoId": gid, "periodoId": periodo_id, "turnoId": turno_id, "cupoId": cupo_id, "beneficiarioId": part_id,
           "metodoDesembolso": "ACH_INTERBANCARIA", "fechaProgramada": (dt.date.today() + dt.timedelta(days=14)).isoformat()}
    ninguna = str(uuid.uuid4())
    r_fon = http("POST", "/entregas/pozo-completo", token=tok_tes, idem=True, cuerpo=fon, etiqueta="RETIRADA fondear a mano (410 AP-CU22-24)")
    r_ref = http("POST", f"/entregas/{ninguna}/refondeo", token=tok_tes, idem=True, etiqueta="RETIRADA refondear a mano (410 AP-CU22-25)")
    r_aut = http("POST", f"/entregas/{ninguna}/autorizacion", token=tok_rie, etiqueta="RETIRADA autorizar a mano (410 AP-CU22-23)")
    r_eje = http("POST", f"/entregas/{ninguna}/ejecucion", token=tok_tes, cuerpo={"montoEntregado": {"monto": "1.00", "moneda": "BOB"}},
                 etiqueta="RETIRADA ejecutar a mano (410 AP-CU22-11)")
    r_des = http("POST", "/desembolsos", token=tok_tes, idem=True, cuerpo={"entregaId": ninguna, "proveedorId": ninguna, "cuentaDestinoId": cid,
                 "glosa": "retirada"}, etiqueta="RETIRADA emitir orden a mano (410 AP-CU28-25)")
    # El camino automatico: se espera a que la saga y el banco simulado cierren la entrega del turno (hasta 10 minutos: el barrido de sagas corre cada minuto y espera 5 entre intentos).
    estado_entrega = ""
    for _ in range(120):
        estado_entrega = uno(f"SELECT estado FROM entregas.entrega_fondo WHERE turno_id = '{turno_id}'")
        if estado_entrega == "ENTREGADA":
            break
        time.sleep(5)
    ordenes = uno(f"SELECT count(*) FROM entregas.orden_desembolso o JOIN entregas.entrega_fondo e ON e.id = o.entrega_id WHERE e.turno_id = '{turno_id}'")
    B.linea(f"  base: entrega.estado={estado_entrega} · ordenes de desembolso de la entrega={ordenes}")
    mayor_desde(marca, "asientos generados por P6")
    B.veredicto("P6·cuenta", "PASS" if exige_factor and ok_cuenta and ver and ver.estado == 200 and ajena.estado == 422 else "FAIL",
                f"registro {reg.estado}, verificacion {ver.estado if ver else '-'} {ver.get('estado') if ver else ''}, disponible={disp.get('disponible') if disp else '-'}"
                f" (enfriamiento); invalido cuenta ajena -> {ajena.estado} {ajena.get('codigo')}")
    retiradas = all(r.estado == 410 for r in (r_fon, r_ref, r_aut, r_eje, r_des))
    B.veredicto("P6", "PASS" if (retiradas and estado_entrega == "ENTREGADA" and ordenes == "1") else "FAIL",
                f"manuales retiradas (410): fondear {r_fon.estado} {r_fon.get('codigo')}, refondear {r_ref.estado} {r_ref.get('codigo')}, "
                f"autorizar {r_aut.estado} {r_aut.get('codigo')}, ejecutar {r_eje.estado} {r_eje.get('codigo')}, emitir {r_des.estado} {r_des.get('codigo')}; "
                f"entrega del turno {estado_entrega} con {ordenes} orden(es) [CONTRA el ACH_INTERBANCARIA SIMULADO, no contra un banco]")
    f1 = {}
    CTX["pozo"] = uno(f"SELECT monto_bolsa_bruto::text FROM entregas.entrega_fondo WHERE turno_id = '{turno_id}'")


def cuadre_final(prep: dict) -> None:
    """Cuadre (91.1.5): todo asiento balanceado, y lo que el MAYOR registra como cobrado para el periodo 1 == lo que el contrato del
    grupo dice que se cobra (montoAporte x cupos al iniciar). El pozo de entregas se compara contra el mayor, no al reves."""
    B.linea("\n## Cuadre del mayor")
    consulta_descuadre = ("SELECT count(*) FROM (SELECT a.id FROM nucleo_financiero.asiento_contable a JOIN nucleo_financiero.movimiento_contable m "
                          "ON m.asiento_id = a.id GROUP BY a.id HAVING sum(m.debe) <> sum(m.haber)) x")
    desc = uno(consulta_descuadre)
    B.linea(f"  consulta: {consulta_descuadre}\n    -> asientos descuadrados en todo el mayor = {desc}")
    gid = CTX["grupo"]
    # Solo el MAYOR: asientos PAGO del grupo (asiento_contable.grupo_id) en la cuenta del grupo. No se cruza con aportes ni por glosa.
    consulta = (f"SELECT coalesce(sum(m.haber) - sum(m.debe), 0) FROM nucleo_financiero.asiento_contable a "
                f"JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id = a.id JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id "
                f"WHERE a.origen_tipo = 'PAGO' AND a.grupo_id = '{gid}' AND c.codigo = '2.1.02'")
    mayor = uno(consulta)
    esperado = str((Decimal(CTX["monto_aporte"]) * int(CTX["cupos_ini"])).quantize(Decimal("0.01")))   # 91.1.1: nunca float
    B.linea(f"  consulta: {consulta}\n    -> cobrado segun el MAYOR (2.1.02, asientos PAGO del grupo; solo se pago el periodo 1) = {mayor}")
    B.linea(f"    esperado por contrato = montoAporte {CTX['monto_aporte']} x cupos {CTX['cupos_ini']} = {esperado}")
    B.linea(f"    pozo que afirmo entregas (lo calcula aportes desde obligacion_aporte, no desde el mayor) = {CTX.get('pozo')}")
    ok = desc == "0" and mayor == esperado and CTX.get("pozo") == mayor
    B.veredicto("Cuadre", "PASS" if ok else "FAIL", f"descuadrados={desc}; mayor {mayor} == contrato {esperado} == pozo de entregas {CTX.get('pozo')}")


def traza_de_punta_a_punta(prep: dict) -> None:
    """98.5: el X-Request-Id del cliente (1) es la traza con la que aportes atiende el pedido (lo prueba el trazaId de su rechazo, que
    es determinista; el log no lo es mientras el patron escriba %n literal, B6), (2) viaja como trace_id del evento aporte_cobrado y
    (3) es la traza con la que nucleo-financiero registra el consumo de ESE pago."""
    B.linea("\n## Traza del pago (X-Request-Id del cliente de punta a punta)")
    t, pago = CTX.get("traza_pago"), CTX.get("pago0")
    enviado, devuelto = CTX.get("traza_rechazo", (None, None))
    ok1 = bool(enviado) and enviado == devuelto
    log_aportes = subprocess.run(["docker", "logs", "--since", "30m", "aportaya-aportes"], capture_output=True, text=True)
    en_log = (log_aportes.stdout + log_aportes.stderr).count(t) if t else 0
    k = subprocess.run(["docker", "exec", "aportaya-kafka", "bash", "-c",
                        "timeout 40 kafka-console-consumer --bootstrap-server kafka:9092 --topic aportaya.aportes.aporte_cobrado --from-beginning "
                        "--property print.headers=true --timeout-ms 20000 2>/dev/null"], capture_output=True, text=True).stdout
    linea_k = next((l for l in k.splitlines() if pago and pago in l), "")
    trace_kafka = (linea_k.split("trace_id:")[1].split(",")[0] if "trace_id:" in linea_k else None)
    ok2 = trace_kafka == t
    # (3) espera por condicion a que la linea del consumo salga del buffer del log (el %n literal la retiene, B6).
    consumo, fin = "", time.time() + 90
    while not consumo and time.time() < fin:
        log_nucleo = subprocess.run(["docker", "logs", "--since", "30m", "aportaya-nucleo-financiero"], capture_output=True, text=True)
        texto = (log_nucleo.stdout + log_nucleo.stderr)
        pos = texto.find(f"(pago {pago})") if pago else -1
        if pos >= 0:
            consumo = texto[max(0, pos - 400):pos + 60]
        else:
            time.sleep(2)
    traza_nucleo = consumo[consumo.rfind("traza="):].split("traza=")[1].split(" ")[0] if "traza=" in consumo else None
    n3 = "si" if traza_nucleo == t else ("no-observado" if traza_nucleo is None else ("sin-traza" if traza_nucleo == "sin-traza" else "otra"))
    B.linea(f"  X-Request-Id del pago = {t} · pagoId = {pago}")
    B.linea(f"  (1) aportes: rechazo del mismo endpoint con X-Request-Id={enviado} devolvio trazaId={devuelto}; lineas de log con la traza "
            f"del pago = {en_log} (informativo: no determinista por B6)")
    B.linea(f"  (2) kafka aportaya.aportes.aporte_cobrado de ese pago: trace_id = {trace_kafka}")
    B.linea(f"  (3) nucleo-financiero, consumo de ese pago: traza = {traza_nucleo}")
    firma = f"aportes={'si' if ok1 else 'no'} kafka={'si' if ok2 else 'no'} nucleo={n3}"
    det = firma + ("; B5: el evento trae trace_id pero el consumidor de nucleo-financiero registra sin-traza" if n3 == "sin-traza" else "")
    B.veredicto("Traza", "PASS" if ok1 and ok2 and n3 == "si" else "FAIL", det, firma)


def traza_invalida(prep: dict) -> None:
    """R5-12: un X-Request-Id que no es UUID no puede tirar 500 ni volver reflejado: NGINX lo reemplaza por uno propio."""
    B.linea("\n## X-Request-Id invalido desde el cliente")
    malo = "rev5-no-es-uuid"
    a = http("POST", "/usuarios/verificaciones/correo", cuerpo={"correo": f"ciclo.{secrets.token_hex(3)}@ejemplo.invalid"}, idem=True,
             cabeceras={"X-Request-Id": malo}, etiqueta=f"alta publica con X-Request-Id={malo}")
    b = http("POST", "/usuarios/verificaciones/correo", cuerpo={"correo": "no-es-un-correo"}, idem=True,
             cabeceras={"X-Request-Id": malo}, etiqueta=f"cuerpo invalido con X-Request-Id={malo} (para leer el trazaId)")
    hexa = secrets.token_hex(16)
    c = http("POST", "/usuarios/verificaciones/correo", cuerpo={"correo": "no-es-un-correo"}, idem=True,
             cabeceras={"X-Request-Id": hexa}, etiqueta="cuerpo invalido con X-Request-Id de 32 hex (valido)")
    firma = f"invalido: {a.estado}, rechazo {b.estado} trazaId_reflejado={b.get('trazaId') == malo}; 32hex: rechazo {c.estado}"
    ok = a.estado == 202 and b.estado == 400 and b.get("trazaId") not in (None, malo) and c.estado == 400
    B.veredicto("Traza·id invalido", "PASS" if ok else "FAIL",
                f"X-Request-Id={malo}: alta {a.estado} (sin 500), rechazo {b.estado} con trazaId propio de NGINX; 32 hex aceptado ({c.estado} "
                f"trazaId={'el enviado (normalizado)' if c.get('trazaId') and c.get('trazaId').replace('-', '') == hexa else c.get('trazaId')})", firma)


def espejo_exacto(tx: str) -> tuple:
    """R8-22: el contra-asiento de la transaccion `tx` es el espejo exacto de su asiento «Aporte cobrado»: (ok, detalle)."""
    def lineas(glosa: str) -> tuple:
        filas = sql(f"""SELECT a.id, c.codigo, m.moneda, m.debe, m.haber FROM nucleo_financiero.asiento_contable a
                          JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id = a.id
                          JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                         WHERE a.origen_id = '{tx}' AND a.glosa LIKE '{glosa}' ORDER BY c.codigo""")
        asientos = {f[0] for f in filas}
        por_cuenta = {}
        for _, codigo, moneda, debe, haber in filas:
            d, h = por_cuenta.get((codigo, moneda), (Decimal("0"), Decimal("0")))
            por_cuenta[(codigo, moneda)] = (d + Decimal(debe), h + Decimal(haber))
        return len(asientos), por_cuenta
    n_orig, orig = lineas("Aporte cobrado,%")
    n_rev, rev = lineas("Reversa:%")
    invertido = {k: (h, d) for k, (d, h) in orig.items()}
    ok = n_orig == 1 and n_rev == 1 and bool(orig) and rev == invertido
    neto = ", ".join(f"{c} {m} neto {orig.get((c, m), (0, 0))[0] - orig.get((c, m), (0, 0))[1] + rev.get((c, m), (0, 0))[0] - rev.get((c, m), (0, 0))[1]}"
                     for c, m in sorted(set(orig) | set(rev)))
    return ok, f"original={n_orig} asiento, contra-asiento={n_rev}; {neto}; {'ESPEJO' if ok else 'NO ES ESPEJO'}"


def reversa_del_aporte(prep: dict) -> None:
    """91.6.4: reversar la transaccion de un aporte por la API de cuatro ojos y ver el contra-asiento en el mayor (el original no se toca)."""
    B.linea("\n## Reversa de un aporte (cuatro ojos)")
    gid = CTX["grupo"]
    tx = uno(f"SELECT a.origen_id FROM nucleo_financiero.asiento_contable a WHERE a.origen_tipo = 'PAGO' AND a.grupo_id = '{gid}' ORDER BY a.numero LIMIT 1")
    marca = uno("SELECT coalesce(max(numero), 0) FROM nucleo_financiero.asiento_contable")
    tok_r1, _ = ingresar(prep["ops"]["tesoreria"][0], prep["clave"], prep["huella"], prep["ops"]["tesoreria"][1], etiqueta="sesion TESORERIA (pide el reverso)")
    tok_r2, _ = ingresar(prep["ops"]["riesgos2"][0], prep["clave"], prep["huella"], prep["ops"]["riesgos2"][1], etiqueta="sesion RESPONSABLE_RIESGOS 2 (lo autoriza)")
    sol = http("POST", "/billetera/reversos", token=tok_r1, idem=True, cuerpo={"transaccionOriginalId": tx, "tipo": "ERROR_OPERATIVO",
               "motivo": "Prueba de reversa del recorrido de punta a punta (datos sinteticos)"}, etiqueta="solicitar reverso")
    sid = sol.get("solicitudId") or sol.get("id")
    misma = http("POST", f"/billetera/reversos/{sid}/autorizacion", token=tok_r1, etiqueta="INVALIDO autoriza quien lo pidio (su cargo no autoriza)")
    aut = http("POST", f"/billetera/reversos/{sid}/autorizacion", token=tok_r2, etiqueta="autoriza OTRA persona")
    otra = http("POST", f"/billetera/reversos/{sid}/autorizacion", token=tok_r2, etiqueta="LIMITE autorizar otra vez")
    txr = aut.get("transaccionReversoId")
    # El asiento puede llegar por evento: se espera por condicion. Desde B-47 el contra-asiento lleva origen_id = la
    # transaccion REVERSADA (tx) y glosa «Reversa: ...»; esperar por origen_id = txr no se cumplia nunca (R8-22 a).
    esperar(f"SELECT count(*) FROM nucleo_financiero.asiento_contable WHERE origen_id = '{tx}' AND glosa LIKE 'Reversa:%'",
            lambda v: v not in (None, "0"), 45)
    en_billetera = uno(f"SELECT count(*) FROM nucleo_financiero.transaccion_billetera WHERE id = '{txr}'") if txr else "0"
    estado_rev = uno(f"SELECT estado FROM nucleo_financiero.reverso_transaccion WHERE transaccion_reverso_id = '{txr}'") if txr else None
    B.linea(f"  reverso {estado_rev}; transaccion espejo en la billetera = {en_billetera}")
    nuevos = mayor_desde(marca, "asientos generados por la reversa")
    # El original es el asiento «Aporte cobrado» de esa transaccion. Desde B-47 el contra-asiento comparte el origen_id (la
    # transaccion reversada), asi que contar por origen_id a secas cuenta tambien el contra-asiento (EJEC8, TEST_BUG del guion).
    original = uno(f"SELECT count(*) FROM nucleo_financiero.asiento_contable WHERE origen_id = '{tx}' AND origen_tipo = 'PAGO' "
                   f"AND glosa LIKE 'Aporte cobrado,%'")
    # R8-22 b: no alcanza con que el asiento nuevo cuadre. Tiene que ser el ESPEJO EXACTO del original: un solo
    # contra-asiento, mismas cuentas y moneda, y el debe de uno es el haber del otro (neto 0 por cuenta).
    espejo, detalle_espejo = espejo_exacto(tx)
    B.linea(f"  espejo exacto del asiento original: {detalle_espejo}")
    firma = (f"solicitar {sol.estado}; misma persona {misma.estado} {misma.get('codigo')}; otra persona {aut.estado}; otra vez {otra.estado} "
             f"{otra.get('codigo')}; reverso={estado_rev}; espejo en billetera={en_billetera}; contra-asientos en el mayor={len(nuevos)}; "
             f"espejo exacto={espejo}")
    ok = sol.estado in (200, 201, 202) and misma.estado == 403 and aut.estado in (200, 201) and otra.estado == 422 and espejo and original == "1"
    B.veredicto("Reversa", "PASS" if ok else "FAIL",
                f"{firma}; el asiento original sigue ({original})" + ("" if nuevos else
                "; B7: reverso EJECUTADO en la billetera SIN contra-asiento en el mayor"), firma)
    cuota_tras_reversa(tx, txr)


def cuota_tras_reversa(tx: str, txr) -> None:
    """P-22 (Pablo, 2026-12-02): la cuota PAGADA cuyo aporte se reversa vuelve a PENDIENTE (EN_MORA si ya vencio).
    aportes lo hace al consumir nucleo_financiero.transaccion_reversada; se espera por condicion (Kafka)."""
    oid = uno(f"SELECT origen_id FROM nucleo_financiero.transaccion_billetera WHERE id = '{tx}' AND origen_tipo = 'OBLIGACION_APORTE'")
    if not oid:
        B.veredicto("P-22·cuota", "FAIL", f"la transaccion reversada {tx} no es de una obligacion de aportes", "sin obligacion")
        return
    estado = esperar(f"SELECT estado FROM aportes.obligacion_aporte WHERE id = '{oid}'",
                     lambda v: v in ("PENDIENTE", "EN_MORA"), 60)
    reversados = uno(f"""SELECT count(*) FROM aportes.historial_estado_pago h JOIN aportes.pago p ON p.id = h.pago_id
                          WHERE p.obligacion_id = '{oid}' AND h.estado_nuevo = 'REVERSADO'""")
    pagado = uno(f"SELECT monto_pagado FROM aportes.obligacion_aporte WHERE id = '{oid}'")
    marca = uno("SELECT count(*) FROM aportes.evento_consumido WHERE consumidor = 'aportes.transacciones-reversadas.original'")
    firma = f"cuota={estado}; pagos REVERSADO={reversados}; monto_pagado={pagado}; marcas por original={marca}"
    B.linea(f"  P-22: {firma}")
    ok = estado in ("PENDIENTE", "EN_MORA") and reversados == "1" and Decimal(pagado or "0") == 0
    B.veredicto("P-22·cuota", "PASS" if ok else "FAIL", firma, firma)

class Detener(Exception):
    """Un paso del que dependen los siguientes no cerro: el resto queda BLOCKED con esta causa."""


def paso7_periodo2(prep: dict) -> None:
    """P7 · EJEC8 (B-15, R8-01): el periodo 2 lo abre el TRABAJO PROGRAMADO real de grupos (AperturaDePeriodosDiaria), que
    publica grupos.periodo_abierto; aportes lo consume y crea las cuotas SOLO (sin POST /aportes/periodos/{id}/obligaciones),
    y los tres cupos pagan la cuota 2 con Idempotency-Key, con duplicado, invalido y mayor.

    DOBLE DECLARADO (regla 65), solo del reloj: el calendario ENTERO del grupo se corre hacia atras lo justo para que el
    periodo 2 empiece hoy (America/La_Paz), sin romper el orden de las fechas (R8-11). El trabajo corre con el cron que fija
    el guion del stack para el ensayo (cada minuto); la transicion y el evento los hace el servicio, no el guion."""
    B.linea("\n## P7 · periodo 2: apertura por el trabajo programado real + cuotas por evento + aportes de la cuota 2")
    gid, per2, per3 = CTX["grupo"], CTX["periodos"][1], CTX["periodos"][2]
    antes = uno(f"SELECT estado FROM grupos.periodo WHERE id = '{per2}'")
    sql(f"""UPDATE grupos.periodo p SET fecha_inicio = p.fecha_inicio - d.dias, fecha_limite_pago = p.fecha_limite_pago - d.dias,
                   fecha_fin_gracia = p.fecha_fin_gracia - d.dias, fecha_entrega_prevista = p.fecha_entrega_prevista - d.dias
              FROM (SELECT fecha_inicio - (now() AT TIME ZONE 'America/La_Paz')::date AS dias
                      FROM grupos.periodo WHERE id = '{per2}' AND estado = 'PROGRAMADO') d
             WHERE p.grupo_id = '{gid}'""")
    fechas = sql(f"SELECT numero, fecha_inicio FROM grupos.periodo WHERE grupo_id = '{gid}' ORDER BY numero")
    B.linea(f"  DOBLE del reloj: calendario corrido entero, periodo 2 ({antes}) empieza hoy: {fechas}; se espera al trabajo real")
    est2 = esperar(f"SELECT estado FROM grupos.periodo WHERE id = '{per2}'", lambda v: v == "ABIERTO", 150)
    B.linea(f"  periodo 2 tras el trabajo: {est2}")
    if est2 != "ABIERTO":
        B.veredicto("P7·periodo 2", "FAIL", f"el trabajo programado no abrio el periodo 2 en 150 s (estado {est2})", f"periodo2={est2}")
        raise Detener()
    # El aviso sale por outbox: se espera POR CONDICION a que el relevo lo publique (es el primero del periodo).
    evento = esperar(f"SELECT estado FROM grupos.evento_dominio WHERE agregado_id = '{per2}' AND tipo = 'grupos.periodo_abierto' "
                     f"ORDER BY ocurrido_en LIMIT 1", lambda v: v == "PUBLICADO", 30)
    cuantas = esperar(f"SELECT count(*) FROM aportes.obligacion_aporte WHERE periodo_id = '{per2}'",
                      lambda v: v is not None and int(v) >= len(CTX["miembros"]), 90)
    consumido = uno("SELECT count(*) FROM aportes.evento_consumido WHERE consumidor = 'aportes.periodo-abierto' AND id_evento = "
                    f"(SELECT id FROM grupos.evento_dominio WHERE agregado_id = '{per2}' AND tipo = 'grupos.periodo_abierto' "
                    f"ORDER BY ocurrido_en LIMIT 1)")
    B.linea(f"  grupos.periodo_abierto del periodo 2: {evento}; cuotas creadas por el consumidor: {cuantas}; marca de consumido: {consumido}")
    # DUPLICADO REAL (regla 98.8.3): el relevo vuelve a publicar la MISMA fila del outbox (mismo event_id) por Kafka; aportes
    # tiene que reconocerla y no crear nada. Se espera a que el relevo la marque publicada otra vez.
    sql(f"""UPDATE grupos.evento_dominio SET estado = 'PENDIENTE', publicado_en = NULL, proximo_intento_en = now()
             WHERE id = (SELECT id FROM grupos.evento_dominio WHERE agregado_id = '{per2}' AND tipo = 'grupos.periodo_abierto'
                          ORDER BY ocurrido_en LIMIT 1)""")
    republicado = esperar(f"""SELECT estado FROM grupos.evento_dominio
                               WHERE agregado_id = '{per2}' AND tipo = 'grupos.periodo_abierto' AND publicado_en IS NOT NULL
                               ORDER BY ocurrido_en LIMIT 1""",
                          lambda v: v == "PUBLICADO", 60)
    dup_log = esperar_log("aportaya-aportes", f"periodo {per2}) -> DUPLICADO", 60)
    cuantas_dup = uno(f"SELECT count(*) FROM aportes.obligacion_aporte WHERE periodo_id = '{per2}'")
    generaciones = uno(f"SELECT count(*) FROM aportes.evento_dominio WHERE agregado_id = '{per2}' AND tipo = 'aportes.obligaciones_generadas'")
    B.linea(f"  re-entrega del mismo mensaje: relevo {republicado}; aportes lo vio DUPLICADO={dup_log}; cuotas={cuantas_dup}; "
            f"aportes.obligaciones_generadas del periodo 2={generaciones}")
    duplicado_real_ok = republicado == "PUBLICADO" and dup_log and cuantas_dup == cuantas and generaciones == "1"
    tok_adm = CTX["tok_adm"]
    inv3 = http("POST", f"/aportes/periodos/{per3}/obligaciones", token=tok_adm, idem=True, cuerpo={"motivo": "Recorrido de prueba"}, etiqueta="INVALIDO periodo 3 (PROGRAMADO)")
    filas_obl = sql(f"""SELECT o.id, o.participante_id FROM aportes.obligacion_aporte o
                         WHERE o.periodo_id = '{per2}' AND o.tipo = 'APORTE_PERIODICO'""")
    obls = {f[1]: {"obligacionId": f[0]} for f in filas_obl}
    part_por_usuario = dict(sql(f"SELECT usuario_id, id FROM grupos.participante WHERE grupo_id = '{gid}'"))
    marca = uno("SELECT coalesce(max(numero), 0) FROM nucleo_financiero.asiento_contable")
    pagos, dup = [], None
    for nombre, tk, uid in CTX["miembros"]:
        o = obls.get(part_por_usuario.get(uid))
        if not o:
            B.linea(f"  {nombre}: sin obligacion del periodo 2"); continue
        oid = o["obligacionId"]
        pend = uno(f"SELECT saldo_pendiente FROM aportes.obligacion_aporte WHERE id = '{oid}'")
        cid = http("GET", "/billetera/cuentas/propia?moneda=BOB", token=tk, etiqueta=f"billetera de {nombre}").get("cuentaId")
        k = str(uuid.uuid4())
        monto = {"monto": "100.00", "moneda": "BOB"}
        cot = http("POST", "/billetera/cotizaciones", token=tk, idem=k, cuerpo={"operacion": "RECARGA", "cuentaBilleteraId": cid, "monto": monto},
                   etiqueta="cotizar recarga")
        rec = http("POST", "/billetera/recargas", token=tk, idem=k, cuerpo={"cuentaBilleteraId": cid, "monto": monto, "medio": "QR",
                   **({"cotizacionId": cot.get("cotizacionId")} if cot.get("cotizacionId") else {})}, etiqueta="CU-11 recarga")
        http("POST", f"/recargas-de-prueba/{rec.get('ordenRecargaId')}/pago", token=tk, idem=True, etiqueta="pagar QR de prueba (doble)")
        kp = str(uuid.uuid4())
        pg = http("POST", f"/aportes/obligaciones/{oid}/pago-con-saldo", token=tk, idem=kp, cuerpo={}, etiqueta=f"CU-21 aporte cuota 2 de {nombre}")
        pagos.append((nombre, oid, pg))
        if dup is None:
            dup = (pg, http("POST", f"/aportes/obligaciones/{oid}/pago-con-saldo", token=tk, idem=kp, cuerpo={}, etiqueta="DUPLICADO misma clave"), oid)
    # Se espera por la CONDICION real (un asiento «Aporte cobrado» por cada pago de la cuota 2), no por «hay N asientos nuevos»:
    # las recargas del propio guion tambien generan asientos y cumplirian esa cuenta antes de que se asienten los aportes.
    esperar(f"""SELECT count(*) FROM nucleo_financiero.asiento_contable a WHERE a.numero > {marca} AND a.glosa IN
                  (SELECT 'Aporte cobrado, pago ' || p.id FROM aportes.pago p JOIN aportes.obligacion_aporte o ON o.id = p.obligacion_id
                    WHERE o.periodo_id = '{per2}')""",
            lambda v: v is not None and int(v) >= len(pagos), 60)
    acreditados = [pago_acreditado(pg) for _, _, pg in pagos]
    asientos = mayor_desde(marca, "asientos generados por P7 (cuota 2)")
    cobrado = uno(f"""SELECT coalesce(sum(m.haber),0) FROM nucleo_financiero.asiento_contable a
                        JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id = a.id
                        JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                       WHERE c.codigo = '2.1.02' AND a.glosa IN (SELECT 'Aporte cobrado, pago ' || p.id FROM aportes.pago p
                             JOIN aportes.obligacion_aporte o ON o.id = p.obligacion_id WHERE o.periodo_id = '{per2}')""")
    objetivo = uno(f"SELECT coalesce(sum(monto_esperado),0) FROM aportes.obligacion_aporte WHERE periodo_id = '{per2}'")
    p0, pdup, oid0 = dup if dup else (None, None, None)
    filas = uno(f"SELECT count(*) FROM aportes.pago WHERE obligacion_id = '{oid0}'") if oid0 else None
    est3 = uno(f"SELECT estado FROM grupos.periodo WHERE id = '{per3}'")
    pagados = sum(acreditados)
    ok = (evento == "PUBLICADO" and duplicado_real_ok and cuantas is not None and int(cuantas) == len(CTX["miembros"]) and consumido == "1"
          and pagados == len(CTX["miembros"]) and pdup is not None and pdup.get("pagoId") == p0.get("pagoId")
          and pdup.get("esNuevo") is False and filas == "1" and asientos and all(f[3] == f[4] for f in asientos)
          and cobrado == objetivo and inv3.estado == 422 and inv3.get("codigo") == "AP-CU21-04" and est3 == "PROGRAMADO")
    B.veredicto("P7·periodo 2", "PASS" if ok else "FAIL",
                f"periodo 2 ABIERTO por el trabajo programado real; grupos.periodo_abierto {evento} -> aportes creo {cuantas} cuotas "
                f"SIN el endpoint manual (marca de consumido={consumido}); mismo mensaje re-entregado por Kafka -> DUPLICADO, cuotas "
                f"{cuantas_dup}, generaciones {generaciones}; {pagados}/{len(CTX['miembros'])} cuota 2 PAGADO; duplicado mismo pagoId esNuevo="
                f"{pdup.get('esNuevo') if pdup else None} filas={filas}; {len(asientos)} asientos cuadran; cobrado 2.1.02 periodo 2="
                f"{cobrado} == esperado {objetivo}; invalido periodo 3 {est3} -> {inv3.estado} {inv3.get('codigo')} "
                f"[CONTRA DOBLE solo del reloj: calendario corrido entero]")


def renovar_sesiones(prep: dict) -> None:
    """El token dura 15 minutos y una entrega puede tardar mas: cada persona vuelve a ingresar, como lo haria la app."""
    CTX["miembros"] = [(nombre, ingresar(CTX["personas"][uid]["tel"], prep["clave"], prep["huella"], etiqueta=f"vuelve a ingresar {nombre}")[0], uid)
                       for nombre, _, uid in CTX["miembros"]]


def confirmar_principal(tk: str, cid: str) -> None:
    evidencia = cuenta_confirmada(tk, f"/cuentas-bancarias/{cid}/principal/confirmacion", None)
    http("POST", f"/cuentas-bancarias/{cid}/principal", token=tk, etiqueta="cuenta principal",
         **({"cuerpo": {"evidenciaMfa": evidencia}} if evidencia else {}))


def cuenta_de_destino(uid: str, tk: str) -> bool:
    """CU-18: la cuenta de la persona, registrada y validada (validacion SIMULADA, solo de prueba)."""
    persona = CTX["personas"][uid]
    if uno(f"SELECT count(*) FROM entregas.cuenta_bancaria_beneficiario WHERE usuario_id = '{uid}'") != "0":
        return True
    datos = {"tipoCuenta": "AHORRO", "entidadFinanciera": "BANCO SINTETICO", "numeroCuenta": "10" + persona["doc"] + "99",
             "titularNombre": persona["nombre"], "titularDocumento": persona["doc"], "moneda": "BOB"}
    evidencia = cuenta_confirmada(tk, "/cuentas-bancarias/confirmacion", datos)
    reg = http("POST", "/cuentas-bancarias", token=tk, etiqueta="CU-18 registrar cuenta de destino",
               cuerpo={**datos, **({"evidenciaMfa": evidencia} if evidencia else {})})
    cid = reg.get("cuentaId")
    if not cid:
        return False
    confirmar_principal(tk, cid)
    vp = http("POST", f"/cuentas-bancarias/{cid}/verificacion-de-prueba", token=tk, idem=True, etiqueta="CU-18 validacion SIMULADA de la cuenta")
    return vp.estado in (200, 201)


def pagar_cuota(nombre: str, tk: str, oid: str) -> bool:
    cid = http("GET", "/billetera/cuentas/propia?moneda=BOB", token=tk, etiqueta=f"billetera de {nombre}").get("cuentaId")
    k, monto = str(uuid.uuid4()), {"monto": "100.00", "moneda": "BOB"}
    cot = http("POST", "/billetera/cotizaciones", token=tk, idem=k, cuerpo={"operacion": "RECARGA", "cuentaBilleteraId": cid, "monto": monto},
               etiqueta="cotizar recarga")
    rec = http("POST", "/billetera/recargas", token=tk, idem=k, cuerpo={"cuentaBilleteraId": cid, "monto": monto, "medio": "QR",
               **({"cotizacionId": cot.get("cotizacionId")} if cot.get("cotizacionId") else {})}, etiqueta="recarga")
    http("POST", f"/recargas-de-prueba/{rec.get('ordenRecargaId')}/pago", token=tk, idem=True, etiqueta="pagar QR de prueba (doble)")
    pg = http("POST", f"/aportes/obligaciones/{oid}/pago-con-saldo", token=tk, idem=True, cuerpo={}, etiqueta=f"CU-21 cuota de {nombre}")
    return pg.estado in (200, 201)


def esperar_cuotas_confirmadas(gid: str) -> None:
    """AP-CU65-05: con un periodo abierto sin sus cuotas confirmadas el retiro espera. El stack las confirma cada minuto."""
    esperar(f"SELECT count(*) = 0 FROM grupos.periodo WHERE grupo_id = '{gid}' AND estado = 'ABIERTO' AND cuotas_confirmadas IS NULL",
            lambda v: v in ("t", "true", "True"), 240, 3)


def paso8_ciclo_completo(prep: dict) -> None:
    """P8 · E11: los turnos 2 y 3 se entregan y el grupo TERMINA. Lo que se comprueba es de `grupos`: cada turno COBRADO, cada
    periodo LIQUIDADO, el grupo FINALIZADO y UN solo `grupos.ciclo_cerrado`; y que quien ya cobro no se retira como acreedor.

    DOBLE DECLARADO (regla 65), solo del reloj, como en P7. El trabajo del cierre corre con el cron que fija el stack."""
    B.linea("\n## P8 · los turnos 2 y 3, y el cierre del ciclo")
    gid = CTX["grupo"]
    renovar_sesiones(prep)
    for nombre, tk, uid in CTX["miembros"]:
        if not cuenta_de_destino(uid, tk):
            B.veredicto("P8·cuentas", "FAIL", f"{nombre} no tiene cuenta de destino")
            raise Detener()
    part_por_usuario = dict(sql(f"SELECT usuario_id, id FROM grupos.participante WHERE grupo_id = '{gid}'"))
    # Quien ya cobro el turno 1 pide irse: debe las cuotas que faltan, tambien las de los periodos sin abrir.
    t1 = CTX["turnos"][0][0]
    cobrado = esperar(f"SELECT estado FROM grupos.turno WHERE id = '{t1}'", lambda v: v == "COBRADO", 60, 3)
    uid1 = uno(f"SELECT p.usuario_id FROM grupos.turno t JOIN grupos.cupo c ON c.id = t.cupo_id JOIN grupos.participante p "
               f"ON p.id = c.participante_id WHERE t.id = '{t1}'")
    tk1 = next(tk for _, tk, u in CTX["miembros"] if u == uid1)
    esperar_cuotas_confirmadas(gid)
    ret = http("POST", f"/grupos/{gid}/retiros", token=tk1, idem=True, cuerpo={"motivo": "me mudo de ciudad"}, etiqueta="CU-65 quien ya cobro pide irse")
    sigue = uno(f"SELECT estado FROM grupos.participante WHERE id = '{part_por_usuario[uid1]}'")
    B.veredicto("P8·ya cobro", "PASS" if cobrado == "COBRADO" and ret.estado == 422 and ret.get("codigo") == "AP-CU65-02" and sigue == "ACTIVO" else "FAIL",
                f"turno 1 {cobrado}; retiro -> {ret.estado} {ret.get('codigo')} {ret.get('detalle')}; participante {sigue}")
    entregas = []
    for turno_id, _, _, periodo_id in CTX["turnos"][1:]:
        if uno(f"SELECT estado FROM grupos.periodo WHERE id = '{periodo_id}'") == "PROGRAMADO":
            sql(f"""UPDATE grupos.periodo p SET fecha_inicio = p.fecha_inicio - d.dias, fecha_limite_pago = p.fecha_limite_pago - d.dias,
                           fecha_fin_gracia = p.fecha_fin_gracia - d.dias, fecha_entrega_prevista = p.fecha_entrega_prevista - d.dias
                      FROM (SELECT fecha_inicio - (now() AT TIME ZONE 'America/La_Paz')::date AS dias
                              FROM grupos.periodo WHERE id = '{periodo_id}') d
                     WHERE p.grupo_id = '{gid}'""")
            esperar(f"SELECT estado FROM grupos.periodo WHERE id = '{periodo_id}'", lambda v: v == "ABIERTO", 150)
        esperar(f"SELECT count(*) FROM aportes.obligacion_aporte WHERE periodo_id = '{periodo_id}'",
                lambda v: v is not None and int(v) >= len(CTX["miembros"]), 90)
        renovar_sesiones(prep)
        obls = dict(sql(f"SELECT participante_id, id FROM aportes.obligacion_aporte WHERE periodo_id = '{periodo_id}' "
                        "AND tipo = 'APORTE_PERIODICO' AND estado <> 'PAGADO'"))
        for nombre, tk, uid in CTX["miembros"]:
            oid = obls.get(part_por_usuario.get(uid))
            if oid and not pagar_cuota(nombre, tk, oid):
                B.veredicto("P8·cuotas", "FAIL", f"{nombre} no pudo pagar la cuota del periodo {periodo_id}")
                raise Detener()
        entregas.append(esperar(f"SELECT estado FROM entregas.entrega_fondo WHERE turno_id = '{turno_id}'", lambda v: v == "ENTREGADA", 600, 5))
    final = esperar(f"SELECT estado FROM grupos.grupo WHERE id = '{gid}'", lambda v: v == "FINALIZADO", 180, 5)
    turnos = sql(f"SELECT orden_asignado, estado FROM grupos.turno WHERE grupo_id = '{gid}' ORDER BY orden_asignado")
    periodos = sql(f"SELECT numero, estado FROM grupos.periodo WHERE grupo_id = '{gid}' ORDER BY numero")
    cierres = uno(f"SELECT count(*) FROM grupos.evento_dominio WHERE agregado_id = '{gid}' AND tipo = 'grupos.ciclo_cerrado'")
    B.linea(f"  entregas de los turnos 2 y 3: {entregas}; turnos={turnos}; periodos={periodos}; grupo={final}; ciclo_cerrado={cierres}")
    ok = (entregas == ["ENTREGADA"] * len(entregas) and all(t[1] == "COBRADO" for t in turnos)
          and all(p[1] == "LIQUIDADO" for p in periodos) and final == "FINALIZADO" and cierres == "1")
    B.veredicto("P8·ciclo", "PASS" if ok else "FAIL",
                f"entregas {entregas}; turnos {[t[1] for t in turnos]}; periodos {[p[1] for p in periodos]}; grupo {final}; ciclo_cerrado={cierres}")


def rotulo_del_cobro(prep: dict) -> None:
    """B-58: cada aportes.aporte_cobrado del grupo lleva grupoNombre y periodoNumero, y son los de grupos (nombre del grupo
    y numero del periodo de la obligacion cobrada). Se lee el evento real del outbox de aportes; el cruce con grupos es del
    guion (verificacion), no del servicio."""
    B.linea("\n## B-58 · rotulo del periodo en aporte_cobrado")
    gid = CTX["grupo"]
    filas = sql(f"""SELECT p.numero, count(*),
                           count(*) FILTER (WHERE e.payload->>'grupoNombre' = g.nombre
                                              AND (e.payload->>'periodoNumero')::int = p.numero),
                           count(*) FILTER (WHERE e.payload ? 'grupoNombre')
                      FROM aportes.evento_dominio e
                      JOIN aportes.obligacion_aporte o ON o.id = e.agregado_id
                      JOIN grupos.periodo p ON p.id = o.periodo_id
                      JOIN grupos.grupo g ON g.id = p.grupo_id
                     WHERE e.tipo = 'aportes.aporte_cobrado' AND o.grupo_id = '{gid}'
                     GROUP BY p.numero ORDER BY p.numero""")
    for f in filas:
        B.linea(f"  periodo {f[0]}: {f[1]} avisos de cobro, {f[2]} con el rotulo de grupos, {f[3]} con grupoNombre")
    periodos = [int(f[0]) for f in filas]
    total = sum(int(f[1]) for f in filas)
    coinciden = sum(int(f[2]) for f in filas)
    firma = f"periodos {periodos}: {coinciden}/{total} avisos de cobro con grupoNombre y periodoNumero de grupos"
    ok = total > 0 and coinciden == total and {1, 2} <= set(periodos)
    B.veredicto("B-58·rotulo", "PASS" if ok else "FAIL", firma, firma)


PASOS = [("P1", paso1_alta_y_kyc), ("P2", paso2_organizador_y_grupo), ("P3", paso3_participantes), ("P4a", paso4_inicio),
         ("P5", paso5_aportes), ("P4b", paso4b_sorteo), ("P6", paso6_entrega_y_desembolso),
         ("Cuadre", cuadre_final), ("P7", paso7_periodo2), ("Traza", traza_de_punta_a_punta),
         ("Traza·id invalido", traza_invalida), ("Reversa", reversa_del_aporte), ("B-58", rotulo_del_cobro)]

def nadie_sale_debiendo(gid: str, tk: str, periodo: str, participante: str) -> None:
    """E11 · la persona ve como quedaria sin pedirlo; con la cuota vencida, aunque este en gracia, ni la previa ni el pedido la dejan
    salir. DOBLE DECLARADO del reloj: su cuota vence ayer y despues vuelve a su fecha."""
    previa = http("GET", f"/grupos/{gid}/retiros/previa", token=tk, etiqueta="CU-65 como quedaria si me voy")
    suya = f"periodo_id = '{periodo}' AND participante_id = '{participante}'"
    fecha = uno(f"SELECT fecha_vencimiento FROM aportes.obligacion_aporte WHERE {suya}")
    sql(f"UPDATE aportes.obligacion_aporte SET fecha_vencimiento = (now() AT TIME ZONE 'America/La_Paz')::date - 1 WHERE {suya}")
    no_ve = http("GET", f"/grupos/{gid}/retiros/previa", token=tk, etiqueta="LIMITE previa con la cuota vencida en gracia")
    no_sale = http("POST", f"/grupos/{gid}/retiros", token=tk, idem=True, cuerpo={"motivo": "me mudo de ciudad"},
                   etiqueta="INVALIDO CU-65 irse con la cuota vencida en gracia")
    estado, cuota = sql(f"SELECT p.estado, o.estado FROM grupos.participante p JOIN aportes.obligacion_aporte o ON o.participante_id = p.id "
                        f"WHERE p.id = '{participante}' AND o.periodo_id = '{periodo}'")[0]
    sql(f"UPDATE aportes.obligacion_aporte SET fecha_vencimiento = '{fecha}' WHERE {suya}")
    ok = (previa.estado == 200 and previa.get("montoADevolver", {}).get("monto") == "100.00" and previa.get("momento") == "AL_CIERRE"
          and previa.get("desde") and [(r.estado, r.get("codigo")) for r in (no_ve, no_sale)] == [(422, "AP-CU65-06")] * 2
          and (no_sale.get("detalle") or {}).get("monto") == "100.00" and estado == "ACTIVO")
    B.veredicto("P8·nadie sale debiendo", "PASS" if ok else "FAIL",
                f"previa {previa.estado} {previa.get('montoADevolver')} {previa.get('momento')} desde {previa.get('desde')}; con la cuota vencida "
                f"({cuota}) previa {no_ve.estado} {no_ve.get('codigo')} y pedido {no_sale.estado} {no_sale.get('codigo')} {no_sale.get('detalle')}; sigue {estado}")


def paso8_alguien_se_va(prep: dict) -> None:
    """P8 · E11: quien tiene el turno 3 se va sin haber cobrado, con el periodo 2 abierto y SU CUOTA SIN PAGAR. Deja de deberla y no
    pasa a mora; con la de los demas el periodo se completa y el turno 2 se entrega. Despues los otros dos PAGAN el periodo de
    su turno y esa plata no se le entrega a nadie (R2, #1048). Al pasar la fecha cierra sin entrega, el grupo termina y RECIEN
    AHI se anuncia su devolucion."""
    B.linea("\n## P8 · alguien se va a mitad de ciclo")
    gid = CTX["grupo"]
    renovar_sesiones(prep)
    t3, _, cupo3, per3 = CTX["turnos"][2]
    part3, uid3 = sql(f"SELECT p.id, p.usuario_id FROM grupos.cupo c JOIN grupos.participante p ON p.id = c.participante_id WHERE c.id = '{cupo3}'")[0]
    tk3 = next(tk for _, tk, u in CTX["miembros"] if u == uid3)
    # DOBLE del reloj, como en P7: el periodo 2 abre hoy y nacen las tres cuotas.
    per2 = CTX["turnos"][1][3]
    sql(f"""UPDATE grupos.periodo p SET fecha_inicio = p.fecha_inicio - d.dias, fecha_limite_pago = p.fecha_limite_pago - d.dias,
                   fecha_fin_gracia = p.fecha_fin_gracia - d.dias, fecha_entrega_prevista = p.fecha_entrega_prevista - d.dias
              FROM (SELECT fecha_inicio - (now() AT TIME ZONE 'America/La_Paz')::date AS dias
                      FROM grupos.periodo WHERE id = '{per2}') d WHERE p.grupo_id = '{gid}'""")
    esperar(f"SELECT count(*) FROM aportes.obligacion_aporte WHERE periodo_id = '{per2}'", lambda v: v is not None and int(v) >= 3, 150)
    esperar_cuotas_confirmadas(gid)
    nadie_sale_debiendo(gid, tk3, per2, part3)
    ret = http("POST", f"/grupos/{gid}/retiros", token=tk3, idem=True, cuerpo={"motivo": "me mudo de ciudad"}, etiqueta="CU-65 se va sin haber cobrado")
    suya = esperar(f"SELECT estado FROM aportes.obligacion_aporte WHERE periodo_id = '{per2}' AND participante_id = '{part3}'", lambda v: v == "ANULADO", 60, 2)
    mis = http("GET", "/grupos/mis-retiros", token=tk3, etiqueta="CU-65 que pasa con lo que aporte").get("items") or []
    CTX["mientras_espera"] = [(m.get("estado"), m.get("estimado", {}).get("monto"), bool(m.get("desde"))) for m in mis if m.get("grupoId") == gid]
    sol = ret.get("solicitudId")
    al_irse = uno(f"SELECT count(*) FROM grupos.evento_dominio WHERE agregado_id = '{sol}' AND tipo = 'grupos.retiro_liquidado'") if sol else "-"
    CTX["miembros"] = [m for m in CTX["miembros"] if m[2] != uid3]
    # Pagan los otros dos: con eso el periodo 2 esta completo, y su duena cobra.
    part_por_usuario = dict(sql(f"SELECT usuario_id, id FROM grupos.participante WHERE grupo_id = '{gid}'"))
    for nombre, tk, uid in CTX["miembros"]:
        oid = uno(f"SELECT id FROM aportes.obligacion_aporte WHERE periodo_id = '{per2}' AND participante_id = '{part_por_usuario[uid]}'")
        pagar_cuota(nombre, tk, oid)
    t2, _, cupo2, _ = CTX["turnos"][1]
    uid2 = uno(f"SELECT p.usuario_id FROM grupos.cupo c JOIN grupos.participante p ON p.id = c.participante_id WHERE c.id = '{cupo2}'")
    cuenta_de_destino(uid2, next(tk for _, tk, u in CTX["miembros"] if u == uid2))
    ent2 = esperar(f"SELECT estado FROM entregas.entrega_fondo WHERE turno_id = '{t2}'", lambda v: v == "ENTREGADA", 600, 5)
    # DOBLE del reloj: el periodo 3 empieza hoy. Los otros dos pagan su cuota y el periodo queda recaudado.
    sql(f"""UPDATE grupos.periodo p SET fecha_inicio = p.fecha_inicio - d.dias, fecha_limite_pago = p.fecha_limite_pago - d.dias,
                   fecha_fin_gracia = p.fecha_fin_gracia - d.dias, fecha_entrega_prevista = p.fecha_entrega_prevista - d.dias
              FROM (SELECT fecha_inicio - (now() AT TIME ZONE 'America/La_Paz')::date AS dias
                      FROM grupos.periodo WHERE id = '{per3}') d WHERE p.grupo_id = '{gid}'""")
    esperar(f"SELECT estado FROM grupos.periodo WHERE id = '{per3}'", lambda v: v == "ABIERTO", 150)
    esperar(f"SELECT count(*) FROM aportes.obligacion_aporte WHERE periodo_id = '{per3}'", lambda v: v is not None and int(v) >= 2, 90)
    renovar_sesiones(prep)
    for nombre, tk, uid in CTX["miembros"]:
        oid = uno(f"SELECT o.id FROM aportes.obligacion_aporte o JOIN grupos.participante p ON p.id = o.participante_id "
                  f"WHERE o.periodo_id = '{per3}' AND o.tipo = 'APORTE_PERIODICO' AND p.usuario_id = '{uid}'")
        if not pagar_cuota(nombre, tk, oid):
            B.veredicto("P8·cuotas", "FAIL", f"{nombre} no pudo pagar la cuota del periodo 3")
            raise Detener()
    recaudado = esperar(f"SELECT payload->>'motivo' FROM aportes.evento_dominio WHERE tipo = 'aportes.periodo_recaudado' AND payload->>'periodoId' = '{per3}'",
                        tope_s=120, cada=3)
    retenida = esperar(f"SELECT datos->>'retenida' FROM entregas.estado_saga WHERE clave_negocio = '{per3}'", tope_s=120, cada=3)
    # Otra vuelta del barrido: sigue retenida y nadie ordeno nada.
    antes = uno(f"SELECT actualizado_en FROM entregas.estado_saga WHERE clave_negocio = '{per3}'")
    esperar(f"SELECT actualizado_en FROM entregas.estado_saga WHERE clave_negocio = '{per3}'", lambda v: v not in (None, antes), 180, 5)
    pagos3 = sql(f"SELECT (SELECT count(*) FROM entregas.entrega_fondo WHERE turno_id = '{t3}'), "
                 f"(SELECT count(*) FROM entregas.orden_desembolso o JOIN entregas.entrega_fondo e ON e.id = o.entrega_id WHERE e.turno_id = '{t3}')")
    B.linea(f"  periodo 3 recaudado={recaudado}; saga={retenida}; entregas y ordenes del turno 3={pagos3}")
    B.veredicto("P8·nadie cobra el turno sin dueño", "PASS" if recaudado and retenida == "TURNO_SIN_TITULAR" and pagos3 == [["0", "0"]] else "FAIL",
                f"recaudado {recaudado}; {retenida}; entregas y ordenes {pagos3}")
    # DOBLE del reloj: pasa la fecha de entrega del periodo 3.
    sql(f"""UPDATE grupos.periodo p SET fecha_inicio = p.fecha_inicio - d.dias, fecha_limite_pago = p.fecha_limite_pago - d.dias,
                   fecha_fin_gracia = p.fecha_fin_gracia - d.dias, fecha_entrega_prevista = p.fecha_entrega_prevista - d.dias
              FROM (SELECT fecha_entrega_prevista - (now() AT TIME ZONE 'America/La_Paz')::date + 1 AS dias
                      FROM grupos.periodo WHERE id = '{per3}') d WHERE p.grupo_id = '{gid}'""")
    final = esperar(f"SELECT estado FROM grupos.grupo WHERE id = '{gid}'", lambda v: v == "FINALIZADO", 240, 5)
    est3 = sql(f"SELECT p.estado, t.estado FROM grupos.turno t JOIN grupos.periodo p ON p.id = t.periodo_id WHERE t.id = '{t3}'")
    entrega3 = uno(f"SELECT count(*) FROM entregas.entrega_fondo WHERE turno_id = '{t3}'")
    mora = uno(f"SELECT count(*) FROM aportes.evento_dominio e JOIN aportes.obligacion_aporte o ON o.id = e.agregado_id "
               f"WHERE e.tipo = 'aportes.cuota_en_mora' AND o.participante_id = '{part3}'")
    bolsa = uno(f"SELECT monto_bolsa_bruto FROM entregas.entrega_fondo WHERE turno_id = '{t2}'")
    B.linea(f"  cuota de quien se fue: {suya}, avisos de mora={mora}; bolsa del turno 2={bolsa}")
    B.linea(f"  retiro {ret.estado} {ret.get('posicion')}; anunciado al irse={al_irse}; turno 2 {ent2}; periodo y turno 3 {est3}; entregas del 3={entrega3}; grupo {final}")
    ok = ret.estado == 201 and ret.get("posicion") == "ACREEDORA" and al_irse == "0" and suya == "ANULADO" and mora == "0" and ent2 == "ENTREGADA" and bolsa == "200.00" and final == "FINALIZADO" and est3 == [["CERRADO", "ANULADO"]] and entrega3 == "0"
    B.veredicto("P8·alguien se va", "PASS" if ok else "FAIL",
                f"retiro {ret.estado} {ret.get('posicion')}, su cuota {suya} sin mora ({mora}), sin devolucion anunciada al irse ({al_irse}); turno 2 {ent2} con bolsa {bolsa}; periodo y turno {est3}; entregas del turno {entrega3}; grupo {final}")
    reparto_del_cierre(gid, uid2, uid3)


def reparto_del_cierre(gid: str, corto: str, retirado: str) -> None:
    """CU-215: entran 700 y salieron 500. Los 200 que quedan son 100 para quien cobro de menos y 100 para quien se fue."""
    esperar(f"SELECT count(*) FROM nucleo_financiero.reparto_del_cierre WHERE grupo_id = '{gid}' AND estado = 'PAGADO'",
            lambda v: v is not None and int(v) >= 2, 240, 5)
    filas = sql(f"SELECT tipo, usuario_id, monto, estado FROM nucleo_financiero.reparto_del_cierre WHERE grupo_id = '{gid}' ORDER BY orden")
    queda = uno(f"""SELECT coalesce(sum(CASE m.sentido WHEN 'CREDITO' THEN m.monto ELSE -m.monto END), 0)
                      FROM nucleo_financiero.movimiento_billetera m JOIN nucleo_financiero.cuenta_billetera c ON c.id = m.cuenta_billetera_id
                     WHERE c.tipo = 'GRUPO' AND c.grupo_id = '{gid}'""")
    asientos = sql(f"""SELECT a.numero, sum(m.debe), sum(m.haber) FROM nucleo_financiero.reparto_del_cierre r
                         JOIN nucleo_financiero.transaccion_billetera t ON t.id = r.transaccion_id
                         JOIN nucleo_financiero.asiento_contable a ON a.id = t.asiento_contable_id
                         JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id = a.id
                        WHERE r.grupo_id = '{gid}' GROUP BY a.numero ORDER BY a.numero""")
    tk = next(tk for _, tk, u in CTX["miembros"] if u == corto)
    mios = http("GET", "/billetera/repartos", token=tk, etiqueta="CU-215 lo que recibi del grupo").get("items") or []
    ajeno = http("GET", "/contabilidad/repartos", token=tk, etiqueta="INVALIDO una persona pide la lista de Tesoreria")
    B.linea(f"  reparto={[(f[0], f[2], f[3]) for f in filas]}; asientos={asientos}; queda en el grupo={queda}")
    ok = (filas == [["COMPLETA_BOLSA", corto, "100.00", "PAGADO"], ["DEVOLUCION", retirado, "100.00", "PAGADO"]]
          and len(asientos) == 2 and all(d == h == "100.00" for _, d, h in asientos) and queda == "0.00"
          and [m.get("monto", {}).get("monto") for m in mios if m.get("grupoId") == gid] == ["100.00"] and ajeno.estado == 403
          and CTX["mientras_espera"] == [("ESPERA_AL_CIERRE", "100.00", True)])
    B.veredicto("P8·reparto", "PASS" if ok else "FAIL",
                f"{[(f[0], f[2], f[3]) for f in filas]}; {len(asientos)} asientos; queda en el grupo {queda}; lista ajena {ajeno.estado}; mientras esperaba veia {CTX['mientras_espera']}")


# E11 · con --ciclo-completo: hasta P7 y despues los turnos que faltan. Sin la reversa: devolver una cuota ya entregada es otro caso.
PASOS_DEL_CICLO = PASOS[:9] + [("P8", paso8_ciclo_completo)]
PASOS_CON_RETIRO = PASOS[:8] + [("P8", paso8_alguien_se_va)]

# Los veredictos que HOY no son PASS, con el defecto que los explica. El guion sale 0 si todo coincide con esto y != 0 si algo
# cambia (una regresion, o un defecto corregido: en ese caso se actualiza esta lista y el REPORTE).
ESPERADOS = {}  # sin fallos conocidos: B2 (paquete del sorteo sin transaccion) y B5 (traza en nucleo-financiero) ya estan corregidos


def main() -> int:
    global B
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("--hasta", type=int, default=len(PASOS))
    ap.add_argument("--mutar", choices=["transparencia"], help="prueba del guion: apaga ese dependido en el paso que lo usa; debe dar RC != 0")
    ap.add_argument("--evidencia", type=pathlib.Path, default=EVID, help="carpeta donde se escribe recorrido-<marca>.txt")
    ap.add_argument("--ciclo-completo", action="store_true", help="en vez de traza, reversa y rotulo, entrega los turnos 2 y 3 hasta cerrar el grupo")
    ap.add_argument("--con-retiro", action="store_true", help="como --ciclo-completo, pero quien tiene el turno 3 se va a mitad de ciclo")
    a = ap.parse_args()
    pasos = PASOS_CON_RETIRO if a.con_retiro else PASOS_DEL_CICLO if a.ciclo_completo else PASOS
    global MUTAR
    MUTAR = a.mutar
    a.evidencia.mkdir(parents=True, exist_ok=True)
    marca = dt.datetime.now().strftime("%Y%m%d-%H%M%S")
    B = Bitacora(a.evidencia.resolve() / f"recorrido-{marca}.txt")
    B.linea(f"# Recorrido ciclo central · {marca} · {BASE_URL} (NGINX -> gateway -> servicios)")
    B.linea("## preparacion")
    prep = preparar()
    bloqueado = None
    for i, (nombre, fn) in enumerate(pasos[: a.hasta], 1):
        if bloqueado:
            B.veredicto(nombre, "BLOCKED", f"depende de {bloqueado}")
            continue
        try:
            fn(prep)
        except Detener:
            bloqueado = nombre
        except Exception as e:  # noqa: BLE001 - un fallo del guion no es un PASS: se declara y se corta
            B.veredicto(nombre, "FAIL", f"excepcion del recorrido: {type(e).__name__}: {str(e)[:300]}")
            bloqueado = nombre
    B.linea("\n## tabla paso -> veredicto")
    for p, e, d in B.resultados:
        B.linea(f"| {p} | {e} | {d} |")
    B.linea(f"\nevidencia: {B.ruta}")
    desvios = []
    for p, e, _ in B.resultados:
        esp_estado, esp_firma, _bug = ESPERADOS.get(p, ("PASS", None, ""))
        if e != esp_estado:
            desvios.append(f"{p} dio {e} y se esperaba {esp_estado}")
        elif esp_firma is not None and B.firmas.get(p) != esp_firma:
            desvios.append(f"{p} dio {e} pero con OTRA firma: «{B.firmas.get(p)}» (esperada «{esp_firma}»)")
    faltan = [p for p in ESPERADOS if p not in {x for x, _, _ in B.resultados}]
    for d in desvios:
        B.linea(f"DESVIO: {d}")
    for p in faltan:
        B.linea(f"DESVIO: {p} no se ejecuto")
    B.linea("RESULTADO: " + ("coincide con lo esperado (fallos conocidos: " + "; ".join(f"{k}={v[2]}" for k, v in ESPERADOS.items()) + ")"
                             if not desvios and not faltan else "DISTINTO de lo esperado"))
    return 0 if not desvios and not faltan else 1


if __name__ == "__main__":
    sys.exit(main())
