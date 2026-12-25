#!/usr/bin/env python3
"""E7 · condicion 168, parte B: Cumplimiento confirma un control que publicidad no tiene anotado (servicios, PostgreSQL y Kafka REALES).

Uso: recorrido_por_aclarar.py <TMP del stack de despliegue/ensayos/ciclo_central_stack.sh>. Datos sinteticos, base descartable.

Como se arma el caso sin tocar la base: publicidad pide el control a cumplimiento y se cae antes de anotarlo. Aca ese pedido lo hace el
guion, con la cuenta de servicio LOCAL de publicidad; el control existe en cumplimiento y publicidad no lo conoce.

No cubre que el control aparezca despues (CU143CoincidenciaPorAclararTest y CU143AvisoAntesDelControlTest)."""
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
                "cumplimiento": ("SINT-E7-CUM", "+59170009703", "OFICIAL_CUMPLIMIENTO"),
                "cumplimiento2": ("SINT-E7-CU2", "+59170009704", "OFICIAL_CUMPLIMIENTO")}
c.B = type("Bit", (), {"linea": lambda *_: None, "veredicto": lambda *_: None})()
fallas = []


def ver(que, ok, dato=""):
    print(f"{'PASS ' if ok else 'FALLA'} {que} {dato}", flush=True)
    if not ok:
        fallas.append(que)


prep = c.preparar()
tok = {a: c.ingresar(t, prep["clave"], prep["huella"], s, a)[0] for a, (t, s) in prep["ops"].items()}
CARGA, OFICIAL, OTRO = tok["carga"], tok["cumplimiento"], tok["cumplimiento2"]
cuenta = dict(l.split("=", 1) for l in (TMP / "secretos/publicidad-cuenta-servicio-test.env").read_text().splitlines() if "=" in l and l[0] != "#")
# La cuenta es la misma que usa el servicio: un codigo TOTP sirve una vez, asi que si ya lo gasto se espera el siguiente.
for _ in range(4):
    r = c.http("POST", "/sesiones", cuerpo={"telefonoE164": cuenta["PUBLICIDAD_SERVICIO_TELEFONO"], "credencial": cuenta["PUBLICIDAD_SERVICIO_CLAVE"],
               "huellaDispositivo": f"srv-{uuid.uuid4()}", "plataforma": "WEB", "factor": {"tipo": "TOTP", "valor": c.totp(cuenta["PUBLICIDAD_SERVICIO_TOTP_SEMILLA"])}})
    if r.estado in (200, 201):
        break
    time.sleep(31)
SERVICIO = r["tokenAcceso"]


def docker(*orden):
    return subprocess.run(["docker", *orden], check=True, capture_output=True, text=True).stdout.strip()


def esperar_sana():
    fin = time.time() + 180
    while docker("inspect", "-f", "{{.State.Health.Status}}", "aportaya-publicidad") != "healthy" and time.time() < fin:
        time.sleep(2)


def caso(que, publicidad_caida=False):
    n = uuid.uuid4().int % 10**7
    datos = {"razonSocial": "Comercial Ficticia de Prueba SA", "nit": str(9 * 10**8 + n), "matriculaSeprec": f"ACL-{n}", "domicilioLegal": "Calle Ficticia 1", "emailContacto": f"ac{n}@ejemplo.invalid"}
    sid = c.http("POST", "/socios/expedientes", CARGA, datos, idem=True)["socioId"]
    uno = lambda q: c.uno(q.replace("$S", sid).replace("$C", cid))
    r = c.http("POST", "/cribados", SERVICIO, {"tipoContraparte": "PERSONA_JURIDICA", "referenciaId": sid, "razonSocial": datos["razonSocial"], "nit": datos["nit"]}, idem=True)
    cid = r["cribadoId"]
    ver(f"{que}: cumplimiento encuentra la coincidencia y publicidad no tiene ese control",
        r["resultado"] == "COINCIDENCIA_POTENCIAL" and uno("SELECT count(*) FROM publicidad.cribado_de_socio WHERE cribado_id='$C'") == "0")
    confirma = lambda: c.http("POST", f"/cribados/{cid}/resolucion", OFICIAL, {"decision": "CONFIRMADA", "fundamento": "Es la misma, caso sintetico", "evidencia": "Documento sintetico revisado"}, idem=True)
    marcas = f"SELECT count(*) FROM publicidad.coincidencia_por_aclarar WHERE cribado_id='{cid}'"
    if publicidad_caida:
        docker("stop", "aportaya-publicidad")
        r = confirma()  # sin publicidad no se sabe si quien decide es ajeno al negocio
        ver(f"{que}: sin publicidad no se puede confirmar, y no cambia nada", (r.estado, r.get("codigo")) == (503, "AP-CU143-08")
            and uno("SELECT resultado FROM cumplimiento.cribado_contraparte WHERE id='$C'") == "COINCIDENCIA_POTENCIAL", f"{r.estado} {r.get('codigo')}")
        docker("start", "aportaya-publicidad")
        esperar_sana()
    r = confirma()
    if publicidad_caida:
        docker("kill", "aportaya-publicidad")
        ver(f"{que}: se cae justo despues de confirmar, antes de recibir el aviso", c.uno(marcas) == "0")
    inicio = time.time()
    ver(f"{que}: el oficial la confirma", r.estado == 200, r.estado)
    if publicidad_caida:
        docker("start", "aportaya-publicidad")
    c.esperar(marcas, lambda v: v == "1", 180)
    ver(f"{que}: queda frenado por aclarar", uno("SELECT count(*) FROM publicidad.coincidencia_por_aclarar WHERE cribado_id='$C' AND estado='ABIERTA'") == "1", f"en {time.time() - inicio:.1f} s")
    ver(f"{que}: sin fabricar un control, y sabe quien la confirmo", uno("SELECT (SELECT count(*) FROM publicidad.cribado_de_socio WHERE cribado_id='$C') || '-' || (confirmada_por IS NOT NULL) FROM publicidad.coincidencia_por_aclarar WHERE cribado_id='$C'") == "0-true")
    if publicidad_caida:
        esperar_sana()
    fila = c.http("GET", f"/socios/coincidencias/{cid}", OTRO)
    ver(f"{que}: Cumplimiento la ve por aclarar", fila.estado == 200 and fila["estado"] == "POR_ACLARAR", fila.estado)
    ver(f"{que}: y entre las que frenan", any(x["cribadoId"] == cid for x in c.http("GET", "/socios/coincidencias?frenan=true&limite=50", OTRO)["items"]))
    ver(f"{que}: el alta no se puede aprobar", "COINCIDENCIA_CONFIRMADA" in c.http("GET", f"/socios/expedientes/{sid}", CARGA)["faltantes"])
    tipos = lambda: uno("SELECT string_agg(tipo || '-' || estado, ',' ORDER BY (payload ->> 'version')::int) FROM publicidad.evento_dominio WHERE agregado_id='$S' AND tipo IN ('publicidad.socio_frenado', 'publicidad.socio_liberado')")
    c.esperar(f"SELECT count(*) FROM publicidad.evento_dominio WHERE agregado_id='{sid}' AND tipo='publicidad.socio_frenado' AND estado='PUBLICADO'", lambda v: v == "1", 40)
    ver(f"{que}: a quien mueve la plata le sale un solo freno", tipos() == "publicidad.socio_frenado-PUBLICADO", tipos())
    libera = lambda t, k: c.http("POST", f"/cribados/{cid}/liberacion", t, {"fundamento": "Resolucion judicial sintetica", "evidencia": "Expediente sintetico 1"}, idem=k)
    r = libera(OFICIAL, True)
    ver(f"{que}: quien la confirmo no la libera", r.estado == 403 and r.get("codigo") == "AP-CU143-15", f"{r.estado} {r.get('codigo')}")
    ver(f"{que}: quien carga el alta tampoco", libera(CARGA, True).estado == 403)
    k = str(uuid.uuid4())
    ver(f"{que}: otro oficial la libera, y repetirlo no hace nada nuevo", [libera(OTRO, k).estado, libera(OTRO, k).estado] == [200, 200])
    c.esperar(f"SELECT count(*) FROM publicidad.evento_dominio WHERE agregado_id='{sid}' AND tipo='publicidad.socio_liberado' AND estado='PUBLICADO'", lambda v: v == "1", 60)
    ver(f"{que}: deja de frenar, con un solo aviso", tipos() == "publicidad.socio_frenado-PUBLICADO,publicidad.socio_liberado-PUBLICADO", tipos())
    ver(f"{que}: la marca queda liberada por esa otra persona", uno("SELECT estado || '-' || (aclarada_por <> confirmada_por) FROM publicidad.coincidencia_por_aclarar WHERE cribado_id='$C'") == "LIBERADA-true")
    ver(f"{que}: y el alta ya no la cuenta", "COINCIDENCIA_CONFIRMADA" not in c.http("GET", f"/socios/expedientes/{sid}", CARGA)["faltantes"])


caso("1 publicidad arriba")
caso("2 publicidad se cae", publicidad_caida=True)
print(json.dumps({"fallas": fallas}, ensure_ascii=False))
sys.exit(1 if fallas else 0)
