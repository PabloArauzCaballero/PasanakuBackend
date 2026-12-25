#!/usr/bin/env python3
"""Alta COMPLETA de un cliente por el gateway, solo en el banco de ensayo: correo, contratos, cuenta, documento, cinco fotos,
aprobacion de Cumplimiento, rol, billetera e ingreso. Despues, un administrador le da un rol a una persona del personal.

  D3_DIR=<carpeta>/d3 <carpeta>/venv/bin/python alta.py <carpeta>/w-nuevo

El codigo del correo no se lee de ningun lado: se prueba contra su huella con la pimienta sintetica del banco. No se imprime.
"""
import base64, datetime, hashlib, hmac, json, os, secrets, struct, sys, time, urllib.error, urllib.request, uuid, zlib

sys.path.insert(0, os.path.join(sys.argv[1], "despliegue/ensayos/integracion"))
import lib
import ejercicio as e

mal = 0


def ver(nombre, bien, detalle=""):
    global mal
    mal += not bien
    print(f"{'BIEN' if bien else 'MAL '} {nombre} {detalle}")
    return bien


def paso(nombre, r, estados):
    if not ver(nombre, r.estado in estados, f"HTTP {r.estado} {r.codigo or ''}"):
        sys.exit(1)
    return r.cuerpo


def codigo_del_banco(correo, verificacion):
    huella = lib.uno("SELECT hash_token FROM identidad.token_verificacion WHERE id = %s", verificacion)
    base = hmac.new(lib.E["SEGURIDAD_PIMIENTA"].encode(), b"codigo\0" + correo.encode() + b"\0", hashlib.sha256)
    for n in range(1_000_000):
        m = base.copy()
        m.update(b"%06d" % n)
        if m.hexdigest() == huella:
            return f"{n:06d}"
    sys.exit("MAL  el codigo no corresponde a la pimienta del banco")


def png(n):  # imagen sintetica valida
    crudo = b"".join(b"\0" + b"".join(bytes(((x * 4 + n * 37) % 256, y * 4 % 256, n * 53 % 256)) for x in range(64)) for y in range(64))
    t = lambda tipo, d: struct.pack(">I", len(d)) + tipo + d + struct.pack(">I", zlib.crc32(tipo + d))
    return b"\x89PNG\r\n\x1a\n" + t(b"IHDR", struct.pack(">IIBBBBB", 64, 64, 8, 2, 0, 0, 0)) + t(b"IDAT", zlib.compress(crudo)) + t(b"IEND", b"")


def con_token_de_alta(metodo, ruta, token, cara=None, imagen=b""):
    cab, datos = {"Token-De-Alta": token, "Idempotency-Key": lib.clave()}, None
    if cara:
        b = uuid.uuid4().hex
        cab["Content-Type"] = "multipart/form-data; boundary=" + b
        datos = (f'--{b}\r\nContent-Disposition: form-data; name="cara"\r\n\r\n{cara}\r\n--{b}\r\nContent-Disposition: form-data; name="archivo"; '
                 f'filename="{cara.lower()}.png"\r\nContent-Type: image/png\r\n\r\n').encode() + imagen + f"\r\n--{b}--\r\n".encode()
    try:
        r = urllib.request.urlopen(urllib.request.Request(lib.GATEWAY + ruta, data=datos, headers=cab, method=metodo), timeout=30)
    except urllib.error.HTTPError as err:
        r = err
    texto = r.read().decode(errors="replace")
    return lib.Respuesta(r.status, json.loads(texto) if texto else {}, texto, dict(r.headers))


def operador(rol):
    n = secrets.token_hex(2).upper()
    c = lib.Cuenta("D1O" + n, rol, "Operador", f"+5910000{secrets.randbelow(10**4):04d}")
    lib.sembrar_usuarios([c])
    semilla = base64.b32encode(secrets.token_bytes(20)).decode()
    lib.psql("UPDATE identidad.factor_mfa SET secreto_cifrado = %s, version_llave = %s WHERE usuario_id = %s", e.cifrar(semilla), e.VERSION, c.id)
    return c, semilla


def alta():
    correo = f"d1.{secrets.token_hex(4)}@ejemplo.invalid"
    telefono, clave = f"+591001{secrets.randbelow(10**5):05d}", "Aa1!" + secrets.token_urlsafe(18)
    ids = [c["id"] for c in paso("contratos vigentes, sin sesion", lib.http("GET", "/cumplimiento/contratos/vigentes"), {200})]
    v = paso("pedir el codigo del correo", lib.http("POST", "/usuarios/verificaciones/correo", {"correo": correo}, clave=lib.clave()), {202})["verificacionId"]
    paso("confirmar el correo", lib.http("POST", f"/usuarios/verificaciones/correo/{v}/confirmacion", {"correo": correo, "codigo": codigo_del_banco(correo, v)}), {200})
    vence = (datetime.date.today() + datetime.timedelta(days=1000)).isoformat()
    r = paso("crear la cuenta, con documento", lib.http("POST", "/usuarios", {"telefonoE164": telefono, "nombres": "Ensayo", "apellidos": "Alta", "fechaNacimiento": "1994-05-20",
             "contrasena": clave, "correo": correo, "verificacionCorreoId": v, "canalVerificacion": "CORREO", "aceptaContratos": ids,
             "documento": {"tipo": "CI", "numero": f"9{secrets.randbelow(10**6):06d}", "lugarExpedicion": "SC", "fechaExpiracion": vence}}, clave=lib.clave()), {202})
    uid, t = r["usuarioId"], r.get("tokenDeAlta")
    # el alta responde 202 tambien cuando no crea nada: lo que vale es la base
    ver("la cuenta existe en la base", lib.uno("SELECT count(*) FROM identidad.usuario WHERE id = %s", uid) == "1", r["estado"])
    ver_id = paso("estado de la verificacion", con_token_de_alta("GET", f"/usuarios/{uid}/verificacion", t), {200}).get("verificacionId")
    for i, cara in enumerate(["ANVERSO", "REVERSO", "SELFIE", "PERFIL_IZQUIERDO", "PERFIL_DERECHO"]):
        paso(f"foto {cara}", con_token_de_alta("POST", f"/usuarios/{uid}/documentos", t, cara, png(i + 1)), {200, 201})
    c, semilla = operador("OFICIAL_CUMPLIMIENTO")
    tk = paso("ingreso de Cumplimiento", e.sesion(c, semilla), {200})["tokenAcceso"]
    paso("Cumplimiento aprueba", lib.http("POST", f"/identidad/verificaciones/{ver_id}/decision", {"decision": "APROBAR"}, token=tk, clave=lib.clave()), {200, 201})
    rol = lambda: lib.uno("SELECT string_agg(r.codigo, ',') FROM identidad.asignacion_rol a JOIN identidad.rol r ON r.id = a.rol_id WHERE a.usuario_id = %s AND a.revocada_en IS NULL", uid)
    try:
        lib.esperar(rol, 40, 1, "rol del cliente")
    except Exception:
        pass
    ver("recibio su rol de cliente", rol() == "PARTICIPANTE", str(rol()))
    ver("la cuenta quedo activa", lib.uno("SELECT estado FROM identidad.usuario WHERE id = %s", uid) == "ACTIVO")
    s = paso("ingresar con la clave elegida", lib.http("POST", "/sesiones", {"telefonoE164": telefono, "credencial": clave, "huellaDispositivo": "d1-" + uuid.uuid4().hex[:8], "plataforma": "ANDROID"}), {200})
    def billetera():
        b = lib.http("GET", "/billetera/cuentas/propia", token=s["tokenAcceso"], consulta={"moneda": "BOB"})
        return b if b.estado == 200 else None
    try:
        lib.esperar(billetera, 30, 1, "billetera")
    except Exception:
        pass
    ver("tiene su billetera", billetera() is not None)


def rol_de_personal():
    admin, semilla = operador("ADMIN_PLATAFORMA")
    otro, _ = operador("SOPORTE")
    lib.psql("INSERT INTO identidad.usuario_interno (usuario_id, departamento, cargo) VALUES (%s, 'Ensayo', 'Ensayo')", otro.id)
    tk = paso("ingreso del administrador", e.sesion(admin, semilla), {200})["tokenAcceso"]
    d = paso("abrir la firma del administrador", lib.http("POST", "/sesiones/desafios", {"proposito": "ADMIN", "audiencia": "aportaya-identidad", "acto": "ASIGNAR_ROL", "recurso": otro.id}, token=tk, clave=lib.clave()), {201})
    usado = int(time.time()) // 30  # el codigo del ingreso no vale dos veces: se espera la ventana siguiente
    while int(time.time()) // 30 == usado:
        time.sleep(0.5)
    ev = paso("firmar", lib.http("POST", f"/sesiones/desafios/{d['desafioId']}/verificacion", {"factor": {"tipo": "OTP", "valor": e.totp(semilla)}}, token=tk), {200})
    r = lib.uno("SELECT id FROM identidad.rol WHERE codigo = 'QA_ENGINEER'")
    paso("dar un rol al personal", lib.http("POST", f"/usuarios-internos/{otro.id}/asignaciones", {"rolId": r, "ambito": "GLOBAL", "justificacion": "Ensayo del pase, dato sintetico", "evidenciaMfa": ev["evidencia"]}, token=tk, clave=lib.clave()), {201})


alta()
rol_de_personal()
print("operaciones mal:", mal)
sys.exit(1 if mal else 0)
