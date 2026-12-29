#!/usr/bin/env python3
"""El freno de un negocio llega a quien mueve la plata (gateway y servicios REALES, PostgreSQL y Kafka reales). Datos sinteticos.

Uso: recorrido_freno.py <TMP del stack de despliegue/ensayos/ciclo_central_stack.sh>. Base descartable.

Parte de `recorrido_nuevo.py` de E7 (CU143). Los retiros de socios siguen APAGADOS: la salida frenada no se ejercita aca
(la cubren las pruebas de integracion de nucleo-financiero); aca se mira lo que nucleo-financiero recibe y lo que puede preguntar."""
import json
import pathlib
import subprocess
import sys
import time
import uuid

RAIZ = pathlib.Path(__file__).resolve().parents[4]
sys.path.insert(0, str(RAIZ / "scripts"))
import ciclo_central_recorrido as c  # noqa: E402

TMP = pathlib.Path(sys.argv[1])
c.PYLIB, c.SECRETOS = TMP / "pylib", TMP / "secretos-e7"
c.OPERADORES = {"carga": ("SINT-E7-CAR", "+59170009701", "OPERADOR_PUBLICIDAD"),
                "aprueba": ("SINT-E7-APR", "+59170009702", "OPERADOR_PUBLICIDAD"),
                "cumplimiento": ("SINT-E7-CUM", "+59170009703", "OFICIAL_CUMPLIMIENTO"),
                "cumplimiento2": ("SINT-E7-CU2", "+59170009704", "OFICIAL_CUMPLIMIENTO")}
c.B = type("Bit", (), {"linea": lambda *_: None, "veredicto": lambda *_: None})()
fallas = []


def ver(que, ok, dato=""):
    print(f"{'PASS ' if ok else 'FALLA'} {que} {dato}", flush=True)
    if not ok:
        fallas.append(que)
    return ok


def pide(que, r, estado, codigo=None):
    cod = r.get("codigo") if isinstance(r.cuerpo, dict) else None
    ver(que, r.estado == estado and (codigo is None or cod == codigo), f"-> {r.estado} {cod or ''}")
    return r


def docker(*orden):
    return subprocess.run(["docker", *orden], check=True, capture_output=True, text=True).stdout.strip()


def volver(servicio):
    docker("start", f"aportaya-{servicio}")
    fin = time.time() + 180
    while docker("inspect", "-f", "{{.State.Health.Status}}", f"aportaya-{servicio}") != "healthy" and time.time() < fin:
        time.sleep(2)


prep = c.preparar()
tok = {a: c.ingresar(t, prep["clave"], prep["huella"], s, a)[0] for a, (t, s) in prep["ops"].items()}
CARGA, OFICIAL, OTRO = tok["carga"], tok["cumplimiento"], tok["cumplimiento2"]
cuenta = dict(l.split("=", 1) for l in (TMP / "secretos/nucleo-financiero-cuenta-servicio-test.env").read_text().splitlines() if "=" in l and l[0] != "#")
for _ in range(4):
    r = c.http("POST", "/sesiones", cuerpo={"telefonoE164": cuenta["NUCLEO_FINANCIERO_SERVICIO_TELEFONO"], "credencial": cuenta["NUCLEO_FINANCIERO_SERVICIO_CLAVE"],
               "huellaDispositivo": f"srv-{uuid.uuid4()}", "plataforma": "WEB", "factor": {"tipo": "TOTP", "valor": c.totp(cuenta["NUCLEO_FINANCIERO_SERVICIO_TOTP_SEMILLA"])}})
    if r.estado in (200, 201):
        break
    time.sleep(31)
NUCLEO = r["tokenAcceso"]


def freno(sid):
    """Lo que hace nucleo-financiero justo antes de una salida: por la red interna, no por el gateway."""
    pedido = (f"exec 3<>/dev/tcp/127.0.0.1/8080; printf 'GET /socios/interno/{sid}/freno HTTP/1.0\\r\\nHost: publicidad\\r\\n"
              f"Authorization: Bearer %s\\r\\n\\r\\n' \"$T\" >&3; cat <&3")
    crudo = subprocess.run(["docker", "exec", "-e", f"T={NUCLEO}", "aportaya-publicidad", "bash", "-c", pedido], capture_output=True, text=True, timeout=30).stdout
    cabeza, _, cuerpo = crudo.partition("\n\n")
    estado = int(cabeza.split()[1])
    return estado, json.loads(cuerpo[cuerpo.find("{"):cuerpo.rfind("}") + 1] or "{}")


# Una persona verificada de verdad por kyc, para representar.
t, s = prep["ops"]["cumplimiento"]
c.CTX["tok_cum"], _ = c.ingresar(t, prep["clave"], prep["huella"], s, "cumplimiento")
persona = c.alta(prep, "representante legal")
c.subir_fotos(persona)
pide("0 cumplimiento aprueba la identidad del representante", c.aprobar(persona), 200)
c.esperar(f"SELECT nivel_kyc FROM identidad.usuario WHERE id='{persona['uid']}'", lambda v: v == "BASICO", 90)

n = uuid.uuid4().int % 10**7
nit = str(8 * 10**8 + n)
e = pide("1 abrir el expediente", c.http("POST", "/socios/expedientes", CARGA, {"razonSocial": f"Negocio Frenado {n}", "nit": nit, "matriculaSeprec": f"FRE-{n}",
          "domicilioLegal": "Calle Ficticia 1", "emailContacto": f"fr{n}@ejemplo.invalid"}, idem=True), 201)
sid = e["socioId"]
ruta = f"/socios/expedientes/{sid}"
ficha = lambda: c.http("GET", ruta, CARGA)
duena = lambda nombre, doc: c.http("PUT", f"{ruta}/beneficiarios", CARGA, {"version": ficha()["version"], "beneficiarios": [
    {"nombre": nombre, "documento": doc, "criterio": "PARTICIPACION", "porcentaje": "100", "expuestoPoliticamente": False}]}, idem=True)
pide("1 representante", c.http("PUT", f"{ruta}/representante-legal", CARGA, {"correo": persona["correo"]}, idem=True), 200)
pide("1 beneficiaria que coincide (lista simulada)", duena("Comercial Ficticia de Prueba SA", "8800001"), 200)
pide("1 cuenta bancaria del negocio", c.http("PUT", f"/billeteras-de-socio/{sid}/cuenta-bancaria", CARGA, {"entidadFinanciera": "Banco Sintetico",
     "numeroCuenta": str(10**9 + n), "titularNombre": f"Negocio Frenado {n}", "titularDocumento": nit}, idem=True), 200)
estado, cuerpo = freno(sid)
ver("2 antes de confirmar, quien mueve la plata lee libre", estado == 200 and cuerpo.get("frenado") is False, f"-> {estado} frenado={cuerpo.get('frenado')}")
r = pide("3 el control encuentra la coincidencia", c.http("POST", f"{ruta}/cribado", CARGA, {}, idem=True), 200)
cid = r["coincidencias"][0]["cribadoId"]
pide("3 el oficial la confirma", c.http("POST", f"/cribados/{cid}/resolucion", OFICIAL, {"decision": "CONFIRMADA", "fundamento": "Es la misma, caso sintetico",
     "evidencia": "Documento sintetico revisado"}, idem=True), 200)


def consumido(tipo):
    """El negocio aun no vendio: no tiene billetera que marcar. Se mira que el aviso llego y se consumio."""
    aviso = c.uno(f"SELECT id FROM publicidad.evento_dominio WHERE agregado_id='{sid}' AND tipo='{tipo}'")
    return c.uno(f"SELECT count(*) FROM nucleo_financiero.evento_consumido WHERE id_evento='{aviso}'")


c.esperar(f"SELECT count(*) FROM publicidad.evento_dominio WHERE agregado_id='{sid}' AND tipo='publicidad.socio_frenado' AND estado='PUBLICADO'", lambda v: v == "1", 60)
time.sleep(3)
ver("4 nucleo-financiero recibio el aviso de freno por Kafka", consumido("publicidad.socio_frenado") == "1")
estado, cuerpo = freno(sid)
ver("4 y al preguntar contesta frenado, sin decir por que", estado == 200 and cuerpo.get("frenado") is True and "motivo" not in cuerpo, f"-> {estado} frenado={cuerpo.get('frenado')} version={cuerpo.get('version')}")
pide("5 declaran a otra duena", duena("Persona Limpia Sintetica", "8800002"), 200)
r = pide("5 y el control nuevo sale limpio", c.http("POST", f"{ruta}/cribado", CARGA, {}, idem=True), 200)
ver("5 sigue frenado: la confirmada no se borra", "COINCIDENCIA_CONFIRMADA" in r["faltantes"])
pide("5 no se aprueba", c.http("POST", f"{ruta}/decision", tok["aprueba"], {"decision": "APROBAR", "version": ficha()["version"]}, idem=True), 409, "AP-CU143-05")
libera = lambda quien, k=True: c.http("POST", f"/cribados/{cid}/liberacion", quien, {"fundamento": "Resolucion judicial sintetica", "evidencia": "Expediente sintetico 1"}, idem=k)
pide("6 quien vende no lo libera", libera(CARGA), 403)
pide("6 quien la confirmo no la libera", libera(OFICIAL), 403, "AP-CU143-18")
env = c.http("GET", f"/billeteras-de-socio/{sid}/retiros/enviados?desde=2026-01-01T00:00:00Z", OFICIAL)
ver("7 Cumplimiento ve que no salio ningun retiro", env.estado == 200 and env["items"] == [], f"-> {env.estado}")
pide("7 quien vende no lee esos retiros", c.http("GET", f"/billeteras-de-socio/{sid}/retiros/enviados?desde=2026-01-01T00:00:00Z", CARGA), 403)

docker("stop", "aportaya-publicidad")
r = libera(OTRO)
ver("8 sin publicidad no se puede liberar", r.estado == 503, f"-> {r.estado} {r.get('codigo')}")
ver("8 y la coincidencia sigue confirmada y sin liberar", c.uno(f"SELECT resultado || '-' || (liberado_en IS NULL) FROM cumplimiento.cribado_contraparte WHERE id='{cid}'") == "CONFIRMADA-true")
volver("publicidad")

k = str(uuid.uuid4())
pide("9 otro oficial lo libera", libera(OTRO, k), 200)
pide("9 repetirlo no hace nada nuevo", libera(OTRO, k), 200)
c.esperar(f"SELECT count(*) FROM publicidad.evento_dominio WHERE agregado_id='{sid}' AND tipo='publicidad.socio_liberado' AND estado='PUBLICADO'", lambda v: v == "1", 60)
time.sleep(3)
ver("9 nucleo-financiero recibio el aviso de liberacion", consumido("publicidad.socio_liberado") == "1")
estado, cuerpo = freno(sid)
ver("9 y al preguntar contesta libre", estado == 200 and cuerpo.get("frenado") is False, f"-> {estado} frenado={cuerpo.get('frenado')} version={cuerpo.get('version')}")
ver("9 salieron un freno y una liberacion, publicados", c.uno(f"SELECT string_agg(tipo || '-' || estado, ',' ORDER BY (payload ->> 'version')::int) FROM publicidad.evento_dominio WHERE agregado_id='{sid}' AND tipo IN ('publicidad.socio_frenado','publicidad.socio_liberado')")
    == "publicidad.socio_frenado-PUBLICADO,publicidad.socio_liberado-PUBLICADO")

docker("stop", "aportaya-cumplimiento")
estado, cuerpo = freno(sid)
ver("10 sin cumplimiento no se sabe: publicidad no contesta libre", estado == 503, f"-> {estado} {cuerpo.get('codigo')}")
volver("cumplimiento")
time.sleep(12)  # el circuito se vuelve a cerrar solo
estado, cuerpo = freno(sid)
ver("10 vuelve cumplimiento y contesta de nuevo", estado == 200 and cuerpo.get("frenado") is False, f"-> {estado}")

print(json.dumps({"fallas": fallas}, ensure_ascii=False))
sys.exit(1 if fallas else 0)
