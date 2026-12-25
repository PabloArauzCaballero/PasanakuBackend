#!/usr/bin/env python3
"""Condición 120 · la bandeja de chat de un negocio, contra identidad, publicidad y conversaciones reales y Kafka real.

    python3 recorrido_miembros.py <directorio temporal del stack>

Datos SINTÉTICOS. Lo único escrito a mano: el vínculo «de antes del cambio» y el enlace de la invitación (el correo es simulado).
"""
import hashlib
import hmac
import pathlib
import secrets
import sys
import time
import uuid

RAIZ = pathlib.Path(__file__).resolve().parents[4]
sys.path.insert(0, str(RAIZ / "scripts"))
import ciclo_central_recorrido as c  # noqa: E402

TMP = pathlib.Path(sys.argv[1])
c.PYLIB, c.SECRETOS = TMP / "pylib", TMP / "secretos-e7m"
c.OPERADORES = {"carga": ("SINT-E7-CAR", "+59170009701", "OPERADOR_PUBLICIDAD")}
fallas, total = [], 0


class Mudo:
    def linea(self, t=""):
        pass


c.B = Mudo()


def cierto(que, ok, dato=""):
    global total
    total += 1
    print(f"{'PASS ' if ok else 'FALLA'} {que} {dato}")
    if not ok:
        fallas.append(que)


def ver(que, r, estado):
    codigo = (r.get("codigo") or "") if isinstance(r.cuerpo, dict) else ""
    detalle = "" if r.estado == estado else f" (se esperaba {estado}) {str(c.enmascarar(r.cuerpo))[:200]}"
    cierto(que, r.estado == estado, f"-> {r.estado} {codigo}{detalle}")
    return r


def hasta(pregunta, estado, tope=60.0):
    """Segundos hasta que responde ese estado; None si no llega."""
    inicio = time.time()
    while time.time() - inicio < tope:
        if pregunta().estado == estado:
            return round(time.time() - inicio, 1)
        time.sleep(0.2)
    return None


prep = c.preparar()
t, s = prep["ops"]["carga"]
CARGA = c.ingresar(t, prep["clave"], prep["huella"], s, "carga")[0]
n = uuid.uuid4().int % 10**7

print("### Los que ya existían antes del cambio (semillas)")
vinculos = "SELECT count(*) FROM publicidad.representante_socio_comercial WHERE rol IS NOT NULL"
replica = "SELECT count(*) FROM conversaciones.miembro_socio_chat"
quedaron = c.esperar(f"SELECT (({vinculos}) = ({replica}))::text", lambda v: v == "true", 60)
cierto("todos los vínculos con rol llegaron al chat al arrancar", quedaron == "true" and c.uno(vinculos) != "0", f"{c.uno(replica)} de {c.uno(vinculos)}")

activos = [f[0] for f in c.sql("SELECT s.id FROM publicidad.socio_comercial s JOIN publicidad.paquete_asignado_socio p ON p.socio_comercial_id = s.id AND p.vigente_hasta IS NULL WHERE s.estado = 'ACTIVO' ORDER BY s.creado_en, s.id LIMIT 3")]
cierto("hay tres negocios activos para probar", len(activos) == 3, len(activos))
A, B, C = activos

print("### Alguien nuevo en un negocio")
correo = f"chat{n}@ejemplo.invalid"
u = ver("se la invita a atender", c.http("POST", f"/socios/{A}/usuarios", CARGA, {"correo": correo, "nombre": "Ana Prueba", "telefono": f"+5917{n:07d}", "fechaNacimiento": "1990-01-01", "rol": "ATENCION"}, idem=True), 201)
UID = u["usuarioId"]
token = secrets.token_urlsafe(32)
firma = hmac.new(b"invitaciones-local-no-es-la-de-produccion-0001", f"cuenta-token:{token}".encode(), hashlib.sha256).hexdigest()
c.sql(f"UPDATE identidad.token_verificacion SET hash_token='{firma}' WHERE usuario_id='{UID}' AND proposito='INVITACION_SOCIO' AND estado IN ('EMITIDO','ENVIADO')")
f = c.http("POST", "/cuenta/invitacion/factor", cuerpo={"token": token})
clave = "Clave-Sintetica-" + secrets.token_hex(6)
ver("abre su invitación", c.http("POST", "/cuenta/invitacion/completar", cuerpo={"token": token, "claveNueva": clave, "factorId": f["factorId"], "codigo": c.totp(f["semilla"])}), 200)
paso = int(time.time()) // 30
while int(time.time()) // 30 == paso:
    time.sleep(0.5)  # un código sirve una sola vez
yo = c.http("POST", "/sesiones", cuerpo={"correo": correo, "credencial": clave, "huellaDispositivo": f"web-{uuid.uuid4()}", "plataforma": "WEB", "factor": {"tipo": "TOTP", "valor": c.totp(f["semilla"])}})["tokenAcceso"]
bandeja = lambda negocio: c.http("GET", f"/conversaciones/socios/{negocio}/bandeja", yo)
ver("ve los chats de su negocio", bandeja(A), 200)
ver("no ve los de otro", bandeja(B), 404)
ver("sin sesión", c.http("GET", f"/conversaciones/socios/{A}/bandeja"), 401)

print("### Un vínculo como los de antes: sin versión y sin avisar")
c.sql(f"SET session_replication_role=replica; INSERT INTO publicidad.representante_socio_comercial (socio_comercial_id, usuario_id, estado, rol, registrado_por, version, version_difundida) VALUES ('{B}', '{UID}', 'ACTIVO', 'ADMIN', '{UID}', NULL, NULL)")
seg = hasta(lambda: bandeja(B), 200)
cierto("la puesta al día le abre la bandeja", seg is not None, f"en {seg} s")
ver("y el tercero sigue cerrado", bandeja(C), 404)

print("### Se le quita el acceso")
rep = c.uno(f"SELECT id FROM publicidad.representante_socio_comercial WHERE socio_comercial_id='{A}' AND usuario_id='{UID}'")
ver("la revocan de su negocio", c.http("POST", f"/socios/{A}/usuarios/{rep}/revocacion", CARGA, {}, idem=True), 200)
seg = hasta(lambda: bandeja(A), 404)
cierto("deja de ver los chats en menos de 5 segundos, con la misma sesión", seg is not None and seg < 5, f"en {seg} s")
ver("en el otro negocio sigue", bandeja(B), 200)

print("### El mismo aviso, otra vez")
foto = f"SELECT string_agg(rol || activo || version_origen || actualizado_en, ',' ORDER BY socio_comercial_id) FROM conversaciones.miembro_socio_chat WHERE usuario_id='{UID}'"
antes = c.uno(foto)
c.sql(f"UPDATE publicidad.evento_dominio SET estado='PENDIENTE', publicado_en=NULL WHERE tipo='publicidad.miembro_de_socio_actualizado' AND payload->>'usuarioId'='{UID}'")
c.esperar(f"SELECT (count(*) = 0)::text FROM publicidad.evento_dominio WHERE estado <> 'PUBLICADO' AND payload->>'usuarioId'='{UID}'", lambda v: v == "true", 40)
time.sleep(3)  # lo que tarda el consumidor; no hay condición que esperar: lo correcto es que nada cambie
cierto("repetidos todos los avisos, la réplica no cambia", antes == c.uno(foto))
ver("y el acceso quitado no vuelve", bandeja(A), 404)
cierto("el aviso no lleva datos personales", c.uno("SELECT bool_and((SELECT count(*) FROM jsonb_object_keys(payload)) = 5)::text FROM publicidad.evento_dominio WHERE tipo='publicidad.miembro_de_socio_actualizado'") == "true")

print(f"\n{total - len(fallas)} de {total} PASS · fallas: {fallas or 'ninguna'}")
sys.exit(1 if fallas else 0)
