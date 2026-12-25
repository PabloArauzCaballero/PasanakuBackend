"""Ejercita el stack por el gateway con personas SINTETICAS. Sin argumentos crea cuentas nuevas y opera.

    D3_DIR=<carpeta con entorno.env> python ejercicio.py <carpeta-del-repo> <etiqueta>
Imprime una linea por operacion: nombre, HTTP y codigo. Nunca imprime claves, semillas ni tokens.
"""
import base64, hashlib, hmac, os, secrets, struct, sys, time, uuid

sys.path.insert(0, os.path.join(sys.argv[1], "despliegue/ensayos/integracion"))
from cryptography.hazmat.primitives.ciphers.aead import AESGCM
import lib

E = lib.E
VERSION = int(E["MFA_LLAVE_VIGENTE"])
LLAVE = dict(p.split(":", 1) for p in E["MFA_LLAVES"].split(","))[str(VERSION)]


def cifrar(semilla):  # el formato enc:v1: de CifradorSimetrico (ver arrancar_totp_test.sh)
    iv = secrets.token_bytes(12)
    c = AESGCM(hashlib.sha256(LLAVE.encode()).digest()).encrypt(iv, semilla.encode(), None)
    return "enc:v1:" + base64.urlsafe_b64encode(iv + c).decode().rstrip("=")


def totp(semilla):
    h = hmac.new(base64.b32decode(semilla), struct.pack(">Q", int(time.time()) // 30), hashlib.sha1).digest()
    o = h[-1] & 15
    return f"{(struct.unpack('>I', h[o:o + 4])[0] & 0x7fffffff) % 10**6:06d}"


def sesion(c, semilla):
    base = {"telefonoE164": c.telefono, "credencial": c.clave, "huellaDispositivo": "d1-" + uuid.uuid4().hex[:8], "plataforma": "ANDROID",
            "factor": {"tipo": "OTP", "valor": totp(semilla)}}
    return lib.http("POST", "/sesiones", base)


def main():
    print(f"## {sys.argv[2]}")
    mal = 0
    n = secrets.randbelow(9000) + 1000
    c = lib.Cuenta(f"D1P{n}", "PARTICIPANTE", "Ensayo", f"+5917290{n}")
    lib.sembrar_usuarios([c])
    semilla = base64.b32encode(secrets.token_bytes(20)).decode()
    lib.psql("UPDATE identidad.factor_mfa SET activo = FALSE, es_principal = FALSE WHERE usuario_id = %s", c.id)
    lib.psql("INSERT INTO identidad.factor_mfa (usuario_id, tipo, secreto_cifrado, activo, es_principal, confirmado_en, version_llave) "
             "VALUES (%s, 'TOTP', %s, TRUE, TRUE, now(), %s)", c.id, cifrar(semilla), VERSION)

    def ver(nombre, r, bien):
        nonlocal mal
        ok = r.estado in bien
        mal += not ok
        print(f"{'BIEN' if ok else 'MAL '} {nombre}: HTTP {r.estado} {r.codigo or ''}")
        return r

    r = ver("ingreso con segundo factor", sesion(c, semilla), {200})
    if r.estado != 200:
        return 1
    t = r.cuerpo["tokenAcceso"]
    ver("leer el perfil propio", lib.http("GET", "/usuarios/yo/perfil", token=t), {200})
    ver("leer el perfil sin token", lib.http("GET", "/usuarios/yo/perfil"), {401})
    ver("pedir la bandeja de grupos (403 si el rol no puede)", lib.http("GET", "/grupos/solicitudes", token=t), {200, 403})
    ver("abrir el segundo factor de un retiro", lib.http("POST", "/sesiones/desafios", {"proposito": "RETIRO"}, token=t, clave=lib.clave()), {200, 201})
    ver("enrolar otro autenticador", lib.http("POST", "/sesion/factores/totp", {}, token=t, clave=lib.clave()), {201, 409, 422})
    cta = lib.abrir_billetera(c.id)
    s = ver("ver la billetera propia", lib.http("GET", "/billetera/cuentas/propia", token=t, consulta={"moneda": "BOB"}), {200})
    print(f"mayor: suma global {lib.suma_global_del_libro()}; transacciones descuadradas {len(lib.transacciones_descuadradas())}")
    print(f"operaciones mal: {mal}")
    return mal


if __name__ == "__main__":
    sys.exit(main())
