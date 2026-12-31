"""Ayudantes de los recorridos finales (pila local desechable, datos sinteticos). La base tiene que ser app.entorno='dev'."""
import base64, hashlib, os, pathlib, secrets, subprocess, sys, time, uuid

RAIZ = pathlib.Path(__file__).resolve().parents[5]
sys.path.insert(0, str(RAIZ / "scripts"))
import ciclo_central_recorrido as c  # noqa: E402

fallas, total = [], [0]


class Bit:
    def linea(self, t=""):
        if "-v" in sys.argv:
            print(t[:700])

    def veredicto(self, *_):
        pass


c.B = Bit()


def cierto(que, ok, dato=""):
    total[0] += 1
    print(f"{'OK    ' if ok else 'FALLA '}{que} {dato}", flush=True)
    if not ok:
        fallas.append(que)
    return ok


def ver(que, r, estado, codigo=None):
    cod = r.get("codigo") if isinstance(r.cuerpo, dict) else None
    ok = r.estado == estado and (codigo is None or cod == codigo)
    cierto(que, ok, f"-> {r.estado} {cod or ''}" + ("" if ok else f" {str(c.enmascarar(r.cuerpo))[:500]}"))
    return r


def fin():
    print(f"{total[0] - len(fallas)}/{total[0]}", "TODO OK" if not fallas else f"FALLAS: {fallas}")
    sys.exit(1 if fallas else 0)


def preparar(operadores):
    c.OPERADORES = operadores
    return c.preparar()


def clave_para(prep, *codigos):
    """Contrasena de desarrollo y dispositivo confiable para cuentas sembradas."""
    from argon2 import PasswordHasher  # noqa: F401
    import clave_dev
    clave_dev.CUENTAS = list(codigos)
    c.sql(clave_dev.sentencias(clave_dev.hashear(prep["clave"], c.PIMIENTA_LOCAL), prep["huella"]))


def _env(k):
    return subprocess.run(["docker", "exec", "aportaya-identidad", "printenv", k], capture_output=True, text=True).stdout.strip()


def factor(codigo, archivo):
    """Enrola un TOTP sintetico conocido para una cuenta sembrada."""
    from cryptography.hazmat.primitives.ciphers.aead import AESGCM
    version = _env("MFA_LLAVE_VIGENTE")
    llave = dict(x.split(":", 1) for x in _env("MFA_LLAVES").split(","))[version]
    semilla = c.leer_o_crear(archivo, lambda: base64.b32encode(secrets.token_bytes(20)).decode().rstrip("="))
    iv = secrets.token_bytes(12)
    cifrado = "enc:v1:" + base64.urlsafe_b64encode(
        iv + AESGCM(hashlib.sha256(llave.encode()).digest()).encrypt(iv, semilla.encode(), None)).decode().rstrip("=")
    c.sql(f"""UPDATE identidad.factor_mfa SET activo=FALSE, es_principal=FALSE
 WHERE usuario_id=(SELECT id FROM identidad.usuario WHERE codigo_publico='{codigo}') AND activo;
INSERT INTO identidad.factor_mfa (usuario_id,tipo,secreto_cifrado,version_llave,activo,es_principal,confirmado_en)
SELECT u.id,'TOTP','{cifrado}',{version},TRUE,TRUE,now() FROM identidad.usuario u WHERE u.codigo_publico='{codigo}';""")
    return semilla


def evidencia(token, semilla, cuerpo):
    d = c.http("POST", "/sesiones/desafios", token, cuerpo, idem=True)
    if d.estado != 201:
        raise RuntimeError(f"desafio: {d.estado} {d.cuerpo}")
    e = c.http("POST", f"/sesiones/desafios/{d['desafioId']}/verificacion", token,
               {"factor": {"tipo": "TOTP", "valor": c.totp_sin_usar(semilla)}}, idem=True)
    if e.estado != 200:
        raise RuntimeError(f"verificacion: {e.estado} {e.cuerpo}")
    return e["evidencia"]


def ingresar(prep, alias):
    tel, sem = prep["ops"][alias]
    return c.ingresar(tel, prep["clave"], prep["huella"], semilla=sem, etiqueta=alias)[0]


def rol(codigo, cargo):
    c.sql(f"""INSERT INTO identidad.asignacion_rol (usuario_id,rol_id,ambito,ambito_id,otorgada_por,otorgada_en)
SELECT u.id,x.id,'GLOBAL',NULL,o.id,now() FROM identidad.usuario u, identidad.rol x, identidad.usuario o
 WHERE u.codigo_publico='{codigo}' AND x.codigo='{cargo}' AND o.codigo_publico='SVCAPROVISIO'
   AND NOT EXISTS (SELECT 1 FROM identidad.asignacion_rol a WHERE a.usuario_id=u.id AND a.rol_id=x.id AND a.revocada_en IS NULL)""")
