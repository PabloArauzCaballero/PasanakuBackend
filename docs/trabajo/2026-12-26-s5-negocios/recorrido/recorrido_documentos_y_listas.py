#!/usr/bin/env python3
"""Condiciones 116 y 216 contra publicidad y cumplimiento reales: quien abre los documentos y el aviso de listas simuladas.

    python3 recorrido_documentos_y_listas.py <directorio temporal del stack>

Datos SINTÉTICOS.
"""
import pathlib
import sys
import uuid

RAIZ = pathlib.Path(__file__).resolve().parents[4]
sys.path.insert(0, str(RAIZ / "scripts"))
import ciclo_central_recorrido as c  # noqa: E402

TMP = pathlib.Path(sys.argv[1])
c.PYLIB, c.SECRETOS = TMP / "pylib", TMP / "secretos-e7m"
c.OPERADORES = {
    "carga": ("SINT-E7-CAR", "+59170009701", "OPERADOR_PUBLICIDAD"),
    "oficial": ("SINT-S5-OFI", "+59170009702", "OFICIAL_CUMPLIMIENTO"),
}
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


def ver(que, r, estado, codigo=None):
    dado = (r.get("codigo") or "") if isinstance(r.cuerpo, dict) else ""
    ok = r.estado == estado and codigo in (None, dado)
    cierto(que, ok, f"-> {r.estado} {dado}" + ("" if ok else f" (se esperaba {estado} {codigo or ''}) {str(c.enmascarar(r.cuerpo))[:200]}"))
    return r


prep = c.preparar()
CARGA, OFICIAL = (c.ingresar(prep["ops"][k][0], prep["clave"], prep["huella"], prep["ops"][k][1], k)[0] for k in ("carga", "oficial"))


def negocio(razon):
    n = uuid.uuid4().int % 10**9
    r = c.http("POST", "/socios/expedientes", CARGA, {"razonSocial": razon, "nit": str(n + 10**9), "matriculaSeprec": f"SINT-{n}", "domicilioLegal": "Calle Sintetica 1", "emailContacto": f"n{n}@ejemplo.invalid"}, idem=True)
    return ver(f"Publicidad abre el alta de «{razon}»", r, 201)["socioId"]


def con_representante(socio):
    persona = c.uno("SELECT id FROM identidad.usuario WHERE nivel_kyc = 'COMPLETO' AND estado = 'ACTIVO' AND codigo_publico NOT LIKE 'S%' ORDER BY id LIMIT 1")
    ver("designa al representante", c.http("PUT", f"/socios/expedientes/{socio}/representante-legal", CARGA, {"usuarioId": persona}, idem=True), 200)


print("### 116 · los documentos")
S = negocio("Panaderia Sintetica Recorrido SRL")
PDF = b"%PDF-1.4\n1 0 obj<<>>endobj\ntrailer<<>>\n%%EOF\n"
docs = {}
for tipo in ("NIT", "PODER_REPRESENTANTE"):
    r = ver(f"sube {tipo}", c.http("POST", f"/socios/expedientes/{S}/documentos", CARGA, idem=True, multipart=({"tipo": tipo}, ("doc.pdf", PDF, "application/pdf"))), 201)
    docs[tipo] = r["documentoId"]
    cierto(f"{tipo}: reservado", r["reservado"] is (tipo != "NIT"), r["reservado"])
base = f"/socios/expedientes/{S}/documentos"
COMO_NAVEGADOR = {"Accept": "application/json, text/plain, */*"}  # la apertura devuelve el archivo
MOTIVO = {"motivo": "Comparar el poder con la lista, prueba sintetica"}
ver("Publicidad baja el NIT", c.http("GET", f"{base}/{docs['NIT']}/contenido", CARGA), 200)
ver("Publicidad no baja el poder", c.http("GET", f"{base}/{docs['PODER_REPRESENTANTE']}/contenido", CARGA), 403, "AP-CU143-15")
ver("Publicidad tampoco lo abre con motivo", c.http("POST", f"{base}/{docs['PODER_REPRESENTANTE']}/apertura", CARGA, MOTIVO, cabeceras=COMO_NAVEGADOR), 403)
ver("sin sesión, nada", c.http("POST", f"{base}/{docs['PODER_REPRESENTANTE']}/apertura", None, MOTIVO, cabeceras=COMO_NAVEGADOR), 401)
ver("Cumplimiento sin motivo", c.http("POST", f"{base}/{docs['PODER_REPRESENTANTE']}/apertura", OFICIAL, {}, cabeceras=COMO_NAVEGADOR), 400)
ver("Cumplimiento ve la ficha", c.http("GET", f"/socios/expedientes/{S}", OFICIAL), 200)
ver("Cumplimiento abre el poder con motivo", c.http("POST", f"{base}/{docs['PODER_REPRESENTANTE']}/apertura", OFICIAL, MOTIVO, cabeceras=COMO_NAVEGADOR), 200)

huella = c.uno(f"SELECT count(*) FROM comun.registro_acceso_datos WHERE justificacion LIKE 'CU-143 documento {docs['PODER_REPRESENTANTE']}: Comparar%'")
cierto("la apertura quedó registrada con su motivo", huella == "1", huella)

print("### 216 · las listas simuladas")
con_representante(S)
ver("se pide el control", c.http("POST", f"/socios/expedientes/{S}/cribado", CARGA, idem=True), 200)
for quien, sesion in (("Publicidad", CARGA), ("Cumplimiento", OFICIAL)):
    f = c.http("GET", f"/socios/expedientes/{S}", sesion)
    cierto(f"{quien} lee que fue simulado", f.get("listasSimuladas") is True, (f.get("cribado") or {}).get("resultado"))
marcas = c.uno(f"SELECT listas_simuladas::text FROM cumplimiento.cribado_contraparte WHERE referencia_id='{S}'")
cierto("cumplimiento guardó la marca", marcas == "true", marcas)
caida = negocio("Empresa Sintetica Sin Fuente SRL")
con_representante(caida)
ver("con la fuente caída no hay resultado", c.http("POST", f"/socios/expedientes/{caida}/cribado", CARGA, idem=True), 503)

print(f"\n{total - len(fallas)} de {total} PASS · fallas: {fallas or 'ninguna'}")
sys.exit(1 if fallas else 0)
